"""
发现功能路由：健康资讯聚合
"""
from fastapi import APIRouter, Query

from app.models.discovery import DiscoveryDetailResponse
from app.models.discovery import DiscoveryListResponse
from app.services import discovery_service

router = APIRouter(prefix="/api/discovery", tags=["发现"])


@router.get("/articles", response_model=DiscoveryListResponse)
async def get_discovery_articles(
    limit: int = Query(10, description="返回数量限制", ge=1, le=50),
    offset: int = Query(0, description="偏移量", ge=0),
    keyword: str | None = Query(None, description="关键词检索，可选"),
):
    """
    获取发现页健康资讯列表

    - **limit**: 返回数量限制（默认10，最大50）
    - **offset**: 偏移量（默认0）
    - **keyword**: 按标题和摘要检索（可选）
    """
    return discovery_service.get_discovery_list(limit=limit, offset=offset, keyword=keyword)


@router.get("/articles/{article_id}", response_model=DiscoveryDetailResponse)
async def get_discovery_article_detail(article_id: str):
    """
    获取发现页文章详情

    - **article_id**: 文章ID
    """
    return discovery_service.get_discovery_detail(article_id)


@router.post("/refresh")
async def refresh_discovery_articles():
    """手动触发抓取刷新。"""
    data = discovery_service.refresh_discovery_sources()
    return {"code": 200, "message": "刷新成功", "data": data}
