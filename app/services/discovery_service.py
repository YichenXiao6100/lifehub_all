"""
发现功能服务：聚合适合的健康推文/资讯

策略：API总是返回缓存数据（高效），后台异步更新缓存，避免阻塞其他请求。
"""
from __future__ import annotations

import asyncio
import json
import hashlib
import logging
import re
import xml.etree.ElementTree as ET
from dataclasses import dataclass
from datetime import datetime, timezone
from email.utils import parsedate_to_datetime
from pathlib import Path
from typing import Any

import requests
from requests.adapters import HTTPAdapter
from urllib3.util.retry import Retry
from fastapi import HTTPException
from sqlalchemy.orm import Session

from app.models.discovery import DiscoveryArticleDetail
from app.models.discovery import DiscoveryArticleSummary
from app.models.discovery import DiscoveryDetailResponse
from app.models.discovery import FavoriteArticleListData
from app.models.discovery import FavoriteArticleListResponse
from app.models.discovery import FavoriteArticleRequest
from app.models.discovery import FavoriteArticleItem
from app.models.discovery import FavoriteToggleResponse
from app.models.discovery import DiscoveryListData
from app.models.discovery import DiscoveryListResponse
from app.db_models.article_favorite import ArticleFavorite

logger = logging.getLogger(__name__)
CACHE_FILE = Path(__file__).resolve().parents[2] / "cache" / "discovery_articles.json"


@dataclass
class _FeedSource:
    name: str
    url: str
    category: str


class _ArticleLinkParser:
    def __init__(self) -> None:
        from html.parser import HTMLParser

        class _Parser(HTMLParser):
            def __init__(self) -> None:
                super().__init__()
                self.anchors: list[tuple[str, str]] = []
                self._current_href: str | None = None
                self._current_text: list[str] = []

            def handle_starttag(self, tag, attrs):
                if tag.lower() != "a":
                    return
                attrs_map = dict(attrs)
                href = attrs_map.get("href")
                if href:
                    self._current_href = href
                    self._current_text = []

            def handle_data(self, data):
                if self._current_href is not None:
                    text = data.strip()
                    if text:
                        self._current_text.append(text)

            def handle_endtag(self, tag):
                if tag.lower() != "a":
                    return
                if self._current_href is None:
                    return
                text = " ".join(self._current_text).strip()
                if text:
                    self.anchors.append((self._current_href, text))
                self._current_href = None
                self._current_text = []

        self._parser = _Parser()

    def feed(self, html_text: str) -> None:
        self._parser.feed(html_text)

    @property
    def anchors(self) -> list[tuple[str, str]]:
        return self._parser.anchors


FEED_SOURCES: list[_FeedSource] = [
    _FeedSource(
        name="人民网健康",
        url="http://health.people.com.cn/GB",
        category="健康",
    ),
    _FeedSource(
        name="央视网健康",
        url="https://rsshub.app/cctv/news",  # 或其他央视频道
        category="日常保健",
    ),
    # 可加更多源
    _FeedSource(
        name="搜狐健康",
        url="https://rsshub.app/sohu/health",
        category="健康新闻",
    ),
]
DEFAULT_TAGS = ["身体健康", "日常保健"]
DEFAULT_COVER_BY_CATEGORY = {
    "健康": "https://images.unsplash.com/photo-1506126613408-eca07ce68773?auto=format&fit=crop&w=1200&q=80",
    "日常保健": "https://images.unsplash.com/photo-1490645935967-10de6ba17061?auto=format&fit=crop&w=1200&q=80",
    "健康新闻": "https://images.unsplash.com/photo-1460672985063-6764ac8b9c74?auto=format&fit=crop&w=1200&q=80",
    "慢病管理": "https://images.unsplash.com/photo-1576091160399-112ba8d25d1d?auto=format&fit=crop&w=1200&q=80",
    "睡眠管理": "https://images.unsplash.com/photo-1455642305367-68834a7b2cce?auto=format&fit=crop&w=1200&q=80",
}


def _strip_html(value: str) -> str:
    text = re.sub(r"<[^>]+>", "", value or "")
    text = re.sub(r"\s+", " ", text).strip()
    return text


def _to_iso8601(value: str | None) -> str:
    if not value:
        return datetime.now(timezone.utc).isoformat()
    try:
        dt = parsedate_to_datetime(value)
        if dt.tzinfo is None:
            dt = dt.replace(tzinfo=timezone.utc)
        return dt.isoformat()
    except Exception:
        return datetime.now(timezone.utc).isoformat()


def _build_article_id(source_name: str, article_url: str, title: str) -> str:
    raw = f"{source_name}|{article_url}|{title}".encode("utf-8")
    return hashlib.sha1(raw).hexdigest()[:16]


def _extract_image(item: ET.Element) -> str | None:
    enclosure = item.find("enclosure")
    if enclosure is not None:
        url = enclosure.attrib.get("url")
        if url:
            return url

    for child in item:
        tag_lower = child.tag.lower()
        if "thumbnail" in tag_lower or "content" in tag_lower:
            media_url = child.attrib.get("url")
            if media_url:
                return media_url
    return None


def _fallback_cover(category: str) -> str:
    return DEFAULT_COVER_BY_CATEGORY.get(category, DEFAULT_COVER_BY_CATEGORY["健康"])


def _normalize_cover_image(cover: str | None, source_url: str, category: str) -> str:
    if cover and cover.strip():
        return cover.strip()
    return _fallback_cover(category)


def _decode_response_text(resp: requests.Response, source: _FeedSource) -> str:
    content_type = (resp.headers.get("content-type") or "").lower()
    if "charset=" in content_type:
        charset = content_type.split("charset=", 1)[1].split(";", 1)[0].strip()
        try:
            return resp.content.decode(charset, errors="replace")
        except Exception:
            pass

    if "people.com.cn" in source.url:
        for charset in ("utf-8", "gb18030", "gbk"):
            try:
                return resp.content.decode(charset, errors="replace")
            except Exception:
                continue

    if resp.encoding and resp.encoding.lower() not in {"iso-8859-1", "ascii"}:
        try:
            return resp.content.decode(resp.encoding, errors="replace")
        except Exception:
            pass

    apparent = resp.apparent_encoding
    if apparent:
        try:
            return resp.content.decode(apparent, errors="replace")
        except Exception:
            pass

    return resp.content.decode("utf-8", errors="replace")


def _looks_like_mojibake(value: str) -> bool:
    if not value:
        return False
    suspicious = sum(1 for ch in value if ch in "ÃÂçæåèéêëìíîïòóôöùúûüÿÑØø")
    return suspicious >= 2


def _parse_feed_xml(xml_text: str, source: _FeedSource) -> list[DiscoveryArticleSummary]:
    root = ET.fromstring(xml_text)
    items = root.findall(".//item")
    results: list[DiscoveryArticleSummary] = []

    for item in items:
        title = (item.findtext("title") or "健康资讯").strip()
        link = (item.findtext("link") or source.url).strip()
        description = _strip_html(item.findtext("description") or "")
        if not description:
            description = "点击查看健康资讯详情。"

        article_id = _build_article_id(source.name, link, title)
        pub_time = _to_iso8601(item.findtext("pubDate"))

        results.append(
            DiscoveryArticleSummary(
                id=article_id,
                title=title,
                summary=description[:160],
                cover_image=_normalize_cover_image(_extract_image(item), source.url, source.category),
                source_name=source.name,
                source_url=source.url,
                article_url=link,
                category=source.category,
                tags=DEFAULT_TAGS,
                publish_time=pub_time,
            )
        )

    return results


def _parse_html_article_list(html_text: str, source: _FeedSource) -> list[DiscoveryArticleSummary]:
    from urllib.parse import urljoin

    parser = _ArticleLinkParser()
    parser.feed(html_text)

    seen: set[str] = set()
    results: list[DiscoveryArticleSummary] = []
    for href, title in parser.anchors:
        full_url = urljoin(source.url, href)
        if "/n1/" not in full_url:
            continue
        if full_url in seen:
            continue
        seen.add(full_url)

        clean_title = _strip_html(title)
        if len(clean_title) < 4:
            continue

        article_id = _build_article_id(source.name, full_url, clean_title)
        results.append(
            DiscoveryArticleSummary(
                id=article_id,
                title=clean_title,
                summary=clean_title,
                cover_image=_fallback_cover(source.category),
                source_name=source.name,
                source_url=source.url,
                article_url=full_url,
                category=source.category,
                tags=DEFAULT_TAGS,
                publish_time=datetime.now(timezone.utc).isoformat(),
            )
        )

    return results


def _fetch_source(source: _FeedSource) -> list[DiscoveryArticleSummary]:
    try:
        # 使用带重试的session以提高短暂网络波动时的成功率
        session = requests.Session()
        retries = Retry(total=2, backoff_factor=0.5, status_forcelist=(429, 500, 502, 503, 504))
        adapter = HTTPAdapter(max_retries=retries)
        session.mount("https://", adapter)
        session.mount("http://", adapter)

        resp = session.get(
            source.url,
            timeout=6,  # 增加少许超时以容忍慢响应
            headers={
                "User-Agent": "LifeHub/1.0 (+https://example.com)",
                "Accept": "application/rss+xml,application/xml,text/xml,text/html;q=0.9,*/*;q=0.8",
            },
        )
        if resp.status_code != 200:
            logger.warning("抓取来源失败: %s, code=%s", source.url, resp.status_code)
            return []
        page_text = _decode_response_text(resp, source)
        try:
            return _parse_feed_xml(page_text, source)
        except Exception:
            return _parse_html_article_list(page_text, source)
    except requests.Timeout:
        logger.warning("抓取来源超时: %s", source.url)
        return []
    except Exception as e:
        logger.warning("抓取来源异常: %s, error=%s", source.url, str(e))
        return []


def _fallback_articles() -> list[DiscoveryArticleSummary]:
    now = datetime.now(timezone.utc).isoformat()
    return [
        DiscoveryArticleSummary(
            id="demo_heart_01",
            title="春季护心：三餐与散步怎么搭配更稳妥",
            summary="从清淡饮食、规律作息和低强度有氧三个方面，帮助长者降低心血管负担。",
            cover_image=_fallback_cover("慢病管理"),
            source_name="知食慧动",
            source_url="https://example.com/discovery",
            article_url="https://example.com/discovery/demo_heart_01",
            category="慢病管理",
            tags=["健康", "心血管"],
            publish_time=now,
        ),
        DiscoveryArticleSummary(
            id="demo_sleep_02",
            title="晚上总醒怎么办：适合上班族的睡眠卫生清单",
            summary="围绕卧室光线、晚餐时间和午睡时长给出可执行建议。",
            cover_image=_fallback_cover("睡眠管理"),
            source_name="知食慧动",
            source_url="https://example.com/discovery",
            article_url="https://example.com/discovery/demo_sleep_02",
            category="睡眠管理",
            tags=["身体健康", "睡眠"],
            publish_time=now,
        ),
    ]


def _load_cached_articles() -> list[DiscoveryArticleSummary]:
    if not CACHE_FILE.exists():
        return []

    try:
        payload = json.loads(CACHE_FILE.read_text(encoding="utf-8"))
        items = payload.get("items", []) if isinstance(payload, dict) else []
        loaded_items = [DiscoveryArticleSummary.model_validate(item) for item in items]
        if loaded_items and _looks_like_mojibake(loaded_items[0].title):
            logger.warning("发现页缓存疑似乱码，忽略旧缓存")
            return []
        return loaded_items
    except Exception as e:
        logger.warning("读取发现页缓存失败: %s", str(e))
        return []


def _save_cached_articles(items: list[DiscoveryArticleSummary]) -> None:
    try:
        CACHE_FILE.parent.mkdir(parents=True, exist_ok=True)
        payload = {
            "updated_at": datetime.now(timezone.utc).isoformat(),
            "items": [item.model_dump() for item in items],
        }
        CACHE_FILE.write_text(
            json.dumps(payload, ensure_ascii=False, indent=2),
            encoding="utf-8",
        )
    except Exception as e:
        logger.warning("写入发现页缓存失败: %s", str(e))


def _sort_articles(items: list[DiscoveryArticleSummary]) -> list[DiscoveryArticleSummary]:
    return sorted(items, key=lambda x: x.publish_time, reverse=True)


def _estimate_reading_minutes(text: str) -> int:
    length = len(text or "")
    if length <= 500:
        return 1
    return max(1, round(length / 350))


def get_discovery_list(
    limit: int = 10,
    offset: int = 0,
    keyword: str | None = None,
) -> DiscoveryListResponse:
    """
    获取发现页文章列表（从缓存返回，无阻塞）

    策略：
    1. 优先返回本地缓存（快速响应，不阻塞）
    2. 如果没有缓存，返回回退数据（fallback）
    3. 后台异步更新缓存（不在此函数中）
    """
    if limit <= 0:
        limit = 10
    if limit > 50:
        limit = 50
    if offset < 0:
        offset = 0

    # 优先使用缓存（快速路径）
    all_items = _load_cached_articles()

    # 如果没有缓存，使用回退数据
    if not all_items:
        logger.info("发现页无缓存，使用回退数据")
        all_items = _fallback_articles()

    all_items = _sort_articles(all_items)

    if keyword:
        lower_keyword = keyword.lower()
        all_items = [
            item for item in all_items
            if lower_keyword in item.title.lower() or lower_keyword in item.summary.lower()
        ]

    total = len(all_items)
    page_items = all_items[offset: offset + limit]
    has_more = (offset + limit) < total

    return DiscoveryListResponse(
        code=200,
        message="获取成功",
        data=DiscoveryListData(
            items=page_items,
            total=total,
            limit=limit,
            offset=offset,
            has_more=has_more,
        ),
    )


def get_discovery_detail(article_id: str) -> DiscoveryDetailResponse:
    if not article_id:
        raise HTTPException(status_code=400, detail="文章ID不能为空")

    list_resp = get_discovery_list(limit=50, offset=0)
    target = next((item for item in list_resp.data.items if item.id == article_id), None)
    if target is None:
        raise HTTPException(status_code=404, detail="文章不存在或已下线")

    content = (
        f"{target.summary}\n\n"
        "这是一篇精选的健康资讯。建议重点关注饮食结构、运动频率、"
        "睡眠节律和慢病随访四个方面，并结合个人体检结果进行调整。"
    )

    detail = DiscoveryArticleDetail(
        id=target.id,
        title=target.title,
        summary=target.summary,
        content=content,
        source_name=target.source_name,
        source_url=target.source_url,
        article_url=target.article_url,
        cover_image=target.cover_image,
        category=target.category,
        tags=target.tags,
        publish_time=target.publish_time,
        fetched_at=datetime.now(timezone.utc).isoformat(),
        reading_minutes=_estimate_reading_minutes(content),
    )
    return DiscoveryDetailResponse(code=200, message="获取成功", data=detail)


def refresh_discovery_sources() -> dict[str, Any]:
    """主动触发抓取，便于前端下拉刷新时调用。"""
    total = 0
    source_count = 0
    fetched_items: list[DiscoveryArticleSummary] = []
    for source in FEED_SOURCES:
        items = _fetch_source(source)
        source_count += 1
        total += len(items)
        fetched_items.extend(items)

    if fetched_items:
        _save_cached_articles(fetched_items)

    return {
        "source_count": source_count,
        "fetched_count": total,
        "fetched_at": datetime.now(timezone.utc).isoformat(),
    }


def _refresh_discovery_sources_parallel_sync() -> dict[str, Any]:
    """
    同步版并行抓取（在线程池中执行，避免占用 asyncio 事件循环）。

    原实现曾在 async 函数内直接 task.result()，会阻塞整个进程内其它 HTTP 请求。
    """
    import concurrent.futures

    def fetch_with_timeout(source: _FeedSource) -> tuple[_FeedSource, list[DiscoveryArticleSummary]]:
        try:
            items = _fetch_source(source)
            logger.info("异步抓取成功: %s, 数量=%s", source.name, len(items))
            return source, items
        except Exception as e:
            logger.error("异步抓取异常: %s, error=%s", source.name, str(e))
            return source, []

    try:
        with concurrent.futures.ThreadPoolExecutor(max_workers=3) as executor:
            tasks = [executor.submit(fetch_with_timeout, source) for source in FEED_SOURCES]
            results = [
                task.result(timeout=15)
                for task in concurrent.futures.as_completed(tasks, timeout=20)
            ]

        fetched_items: list[DiscoveryArticleSummary] = []
        successful_sources = 0

        for source, items in results:
            if items:
                successful_sources += 1
                fetched_items.extend(items)

        if fetched_items:
            _save_cached_articles(fetched_items)
            logger.info(
                "后台异步抓取完成: 成功源数=%s, 文章总数=%s",
                successful_sources,
                len(fetched_items),
            )
        else:
            logger.warning("后台异步抓取：所有源均失败或无内容")

        return {
            "source_count": len(FEED_SOURCES),
            "successful_sources": successful_sources,
            "fetched_count": len(fetched_items),
            "fetched_at": datetime.now(timezone.utc).isoformat(),
        }
    except Exception as e:
        logger.error("后台异步抓取异常: %s", str(e))
        return {
            "source_count": len(FEED_SOURCES),
            "successful_sources": 0,
            "fetched_count": 0,
            "error": str(e),
            "fetched_at": datetime.now(timezone.utc).isoformat(),
        }


async def refresh_discovery_sources_async() -> dict[str, Any]:
    """
    后台刷新缓存：整段阻塞逻辑放到默认线程池，避免卡住 Uvicorn 事件循环。
    """
    return await asyncio.to_thread(_refresh_discovery_sources_parallel_sync)


def list_favorites(db: Session, user_id: int) -> FavoriteArticleListResponse:
    rows = (
        db.query(ArticleFavorite)
        .filter(ArticleFavorite.user_id == user_id)
        .order_by(ArticleFavorite.created_at.desc())
        .all()
    )

    items = [
        FavoriteArticleItem(
            id=row.article_id,
            title=row.title,
            summary=row.summary,
            cover_image=row.cover_image,
            source_name=row.source_name,
            source_url="",
            article_url=row.article_url,
            category=row.category,
            tags=row.tags or [],
            publish_time=row.publish_time,
            created_at=(row.created_at.isoformat() if row.created_at else datetime.now(timezone.utc).isoformat()),
        )
        for row in rows
    ]
    return FavoriteArticleListResponse(
        code=200,
        message="获取成功",
        data=FavoriteArticleListData(items=items, total=len(items)),
    )


def add_favorite(db: Session, user_id: int, request: FavoriteArticleRequest) -> FavoriteToggleResponse:
    article = request.article
    exists = (
        db.query(ArticleFavorite)
        .filter(ArticleFavorite.user_id == user_id, ArticleFavorite.article_id == article.id)
        .first()
    )
    if exists:
        return FavoriteToggleResponse(
            code=200,
            message="已收藏",
            data={"article_id": article.id, "is_favorite": True},
        )

    row = ArticleFavorite(
        user_id=user_id,
        article_id=article.id,
        title=article.title,
        summary=article.summary,
        cover_image=article.cover_image,
        source_name=article.source_name,
        article_url=article.article_url,
        category=article.category,
        tags=article.tags,
        publish_time=article.publish_time,
    )
    db.add(row)
    db.commit()

    return FavoriteToggleResponse(
        code=200,
        message="收藏成功",
        data={"article_id": article.id, "is_favorite": True},
    )


def remove_favorite(db: Session, user_id: int, article_id: str) -> FavoriteToggleResponse:
    row = (
        db.query(ArticleFavorite)
        .filter(ArticleFavorite.user_id == user_id, ArticleFavorite.article_id == article_id)
        .first()
    )
    if row:
        db.delete(row)
        db.commit()

    return FavoriteToggleResponse(
        code=200,
        message="已取消收藏",
        data={"article_id": article_id, "is_favorite": False},
    )


def check_favorite(db: Session, user_id: int, article_id: str) -> FavoriteToggleResponse:
    exists = (
        db.query(ArticleFavorite.id)
        .filter(ArticleFavorite.user_id == user_id, ArticleFavorite.article_id == article_id)
        .first()
        is not None
    )
    return FavoriteToggleResponse(
        code=200,
        message="获取成功",
        data={"article_id": article_id, "is_favorite": exists},
    )
