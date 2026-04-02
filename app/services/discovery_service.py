"""
发现功能服务：聚合适合老年人的健康推文/资讯
"""
from __future__ import annotations

import hashlib
import logging
import re
import xml.etree.ElementTree as ET
from dataclasses import dataclass
from datetime import datetime, timezone
from email.utils import parsedate_to_datetime
from typing import Any

import requests
from fastapi import HTTPException

from app.models.discovery import DiscoveryArticleDetail
from app.models.discovery import DiscoveryArticleSummary
from app.models.discovery import DiscoveryDetailResponse
from app.models.discovery import DiscoveryListData
from app.models.discovery import DiscoveryListResponse

logger = logging.getLogger(__name__)


@dataclass
class _FeedSource:
    name: str
    url: str
    category: str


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
DEFAULT_TAGS = ["老年健康", "日常保健"]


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


def _parse_feed_xml(xml_text: str, source: _FeedSource) -> list[DiscoveryArticleSummary]:
    root = ET.fromstring(xml_text)
    items = root.findall(".//item")
    results: list[DiscoveryArticleSummary] = []

    for item in items:
        title = (item.findtext("title") or "健康资讯").strip()
        link = (item.findtext("link") or source.url).strip()
        description = _strip_html(item.findtext("description") or "")
        if not description:
            description = "点击查看适合老年人的健康资讯详情。"

        article_id = _build_article_id(source.name, link, title)
        pub_time = _to_iso8601(item.findtext("pubDate"))

        results.append(
            DiscoveryArticleSummary(
                id=article_id,
                title=title,
                summary=description[:160],
                cover_image=_extract_image(item),
                source_name=source.name,
                source_url=source.url,
                article_url=link,
                category=source.category,
                tags=DEFAULT_TAGS,
                publish_time=pub_time,
            )
        )

    return results


def _fetch_source(source: _FeedSource) -> list[DiscoveryArticleSummary]:
    try:
        resp = requests.get(source.url, timeout=8)
        if resp.status_code != 200:
            logger.warning("抓取来源失败: %s, code=%s", source.url, resp.status_code)
            return []
        return _parse_feed_xml(resp.text, source)
    except Exception as e:
        logger.warning("抓取来源异常: %s, error=%s", source.url, str(e))
        return []


def _fallback_articles() -> list[DiscoveryArticleSummary]:
    now = datetime.now(timezone.utc).isoformat()
    return [
        DiscoveryArticleSummary(
            id="demo_heart_01",
            title="老年人春季护心：三餐与散步怎么搭配更稳妥",
            summary="从清淡饮食、规律作息和低强度有氧三个方面，帮助长者降低心血管负担。",
            cover_image=None,
            source_name="银龄智护",
            source_url="https://example.com/discovery",
            article_url="https://example.com/discovery/demo_heart_01",
            category="慢病管理",
            tags=["老年健康", "心血管"],
            publish_time=now,
        ),
        DiscoveryArticleSummary(
            id="demo_sleep_02",
            title="晚上总醒怎么办：适合老年人的睡眠卫生清单",
            summary="围绕卧室光线、晚餐时间和午睡时长给出可执行建议。",
            cover_image=None,
            source_name="银龄智护",
            source_url="https://example.com/discovery",
            article_url="https://example.com/discovery/demo_sleep_02",
            category="睡眠管理",
            tags=["老年健康", "睡眠"],
            publish_time=now,
        ),
    ]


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
    if limit <= 0:
        limit = 10
    if limit > 50:
        limit = 50
    if offset < 0:
        offset = 0

    all_items: list[DiscoveryArticleSummary] = []
    for source in FEED_SOURCES:
        all_items.extend(_fetch_source(source))

    if not all_items:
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
        "这是一篇为老年群体精选的健康资讯。建议重点关注饮食结构、运动频率、"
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
    for source in FEED_SOURCES:
        items = _fetch_source(source)
        source_count += 1
        total += len(items)

    return {
        "source_count": source_count,
        "fetched_count": total,
        "fetched_at": datetime.now(timezone.utc).isoformat(),
    }
