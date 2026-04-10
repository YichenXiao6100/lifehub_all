"""
发现功能路由：健康资讯聚合

策略：
- /articles: 快速返回缓存数据，不阻塞
- /refresh: 异步后台更新缓存，立即返回
"""
from fastapi import APIRouter, Query, BackgroundTasks, Depends
from sqlalchemy.orm import Session

from app.models.discovery import DiscoveryDetailResponse
from app.models.discovery import DiscoveryListResponse
from app.models.discovery import FavoriteArticleListResponse
from app.models.discovery import FavoriteArticleRequest
from app.models.discovery import FavoriteToggleResponse
from app.database import get_db
from app.dependencies import get_current_user
from app.db_models.user import User
from app.services import discovery_service

router = APIRouter(prefix="/api/discovery", tags=["发现"])


@router.get("/articles", response_model=DiscoveryListResponse)
async def get_discovery_articles(
    limit: int = Query(10, description="返回数量限制", ge=1, le=50),
    offset: int = Query(0, description="偏移量", ge=0),
    keyword: str | None = Query(None, description="关键词检索，可选"),
    background_tasks: BackgroundTasks = None,
):
    """
    获取发现页健康资讯列表（快速返回，无阻塞）

    - **limit**: 返回数量限制（默认10，最大50）
    - **offset**: 偏移量（默认0）
    - **keyword**: 按标题和摘要检索（可选）

    **策略**:
    - 立即返回缓存的文章（高效）
    - 后台异步更新缓存（不阻塞用户请求）
    """
    # 立即返回缓存数据，不阻塞
    response = discovery_service.get_discovery_list(limit=limit, offset=offset, keyword=keyword)

    # 后台异步更新缓存（仅在有background_tasks时）
    if background_tasks:
        background_tasks.add_task(discovery_service.refresh_discovery_sources_async)

    return response


@router.get("/articles/{article_id}", response_model=DiscoveryDetailResponse)
async def get_discovery_article_detail(article_id: str):
    """
    获取发现页文章详情

    - **article_id**: 文章ID
    """
    return discovery_service.get_discovery_detail(article_id)


@router.post("/refresh")
async def refresh_discovery_articles(background_tasks: BackgroundTasks):
    """
    触发发现页缓存刷新（异步后台执行）

    - **返回值**: 立即返回，不等待抓取完成
    - **后台**: 异步并行抓取多个源，自动更新缓存

    **优势**:
    - 响应立即返回（秒级）
    - 后台并行抓取（加快速度）
    - 单个源超时不影响整体（10秒超时）
    """
    # 立即返回，后台异步更新
    background_tasks.add_task(discovery_service.refresh_discovery_sources_async)

    return {
        "code": 200,
        "message": "刷新任务已提交，将在后台异步执行",
        "hint": "前端可继续访问 /articles 端点获取当前缓存，新数据会自动更新",
    }


@router.get("/favorites", response_model=FavoriteArticleListResponse)
async def get_favorite_articles(
    db: Session = Depends(get_db),
    current_user: User = Depends(get_current_user),
):
    """获取我的收藏文章列表"""
    return discovery_service.list_favorites(db, current_user.id)


@router.post("/favorites", response_model=FavoriteToggleResponse)
async def add_favorite_article(
    request: FavoriteArticleRequest,
    db: Session = Depends(get_db),
    current_user: User = Depends(get_current_user),
):
    """收藏文章"""
    return discovery_service.add_favorite(db, current_user.id, request)


@router.delete("/favorites/{article_id}", response_model=FavoriteToggleResponse)
async def remove_favorite_article(
    article_id: str,
    db: Session = Depends(get_db),
    current_user: User = Depends(get_current_user),
):
    """取消收藏文章"""
    return discovery_service.remove_favorite(db, current_user.id, article_id)


@router.get("/favorites/{article_id}/check", response_model=FavoriteToggleResponse)
async def check_favorite_article(
    article_id: str,
    db: Session = Depends(get_db),
    current_user: User = Depends(get_current_user),
):
    """检查文章是否已收藏"""
    return discovery_service.check_favorite(db, current_user.id, article_id)
