"""
发现功能 API 数据模型
"""
from pydantic import BaseModel, Field


class DiscoveryArticleSummary(BaseModel):
    """发现页文章摘要"""
    id: str = Field(..., description="文章唯一ID")
    title: str = Field(..., description="文章标题")
    summary: str = Field(..., description="文章摘要")
    cover_image: str | None = Field(None, description="封面图URL")
    source_name: str = Field(..., description="来源名称")
    source_url: str = Field(..., description="来源链接")
    article_url: str = Field(..., description="文章原文链接")
    category: str = Field(..., description="分类")
    tags: list[str] = Field(default_factory=list, description="标签")
    publish_time: str = Field(..., description="发布时间（ISO格式）")


class DiscoveryListData(BaseModel):
    """发现列表数据"""
    items: list[DiscoveryArticleSummary] = Field(default_factory=list, description="列表项")
    total: int = Field(0, description="总数量")
    limit: int = Field(10, description="分页大小")
    offset: int = Field(0, description="分页偏移")
    has_more: bool = Field(False, description="是否还有更多")


class DiscoveryListResponse(BaseModel):
    """发现列表响应"""
    code: int = Field(200, description="状态码")
    message: str = Field("获取成功", description="消息")
    data: DiscoveryListData = Field(..., description="列表数据")


class DiscoveryArticleDetail(BaseModel):
    """发现页文章详情"""
    id: str = Field(..., description="文章唯一ID")
    title: str = Field(..., description="文章标题")
    summary: str = Field(..., description="摘要")
    content: str = Field(..., description="详情正文（纯文本）")
    source_name: str = Field(..., description="来源名称")
    source_url: str = Field(..., description="来源链接")
    article_url: str = Field(..., description="原文链接")
    cover_image: str | None = Field(None, description="封面图URL")
    category: str = Field(..., description="分类")
    tags: list[str] = Field(default_factory=list, description="标签")
    publish_time: str = Field(..., description="发布时间（ISO格式）")
    fetched_at: str = Field(..., description="抓取时间（ISO格式）")
    reading_minutes: int = Field(1, description="预计阅读时长（分钟）")


class DiscoveryDetailResponse(BaseModel):
    """发现详情响应"""
    code: int = Field(200, description="状态码")
    message: str = Field("获取成功", description="消息")
    data: DiscoveryArticleDetail = Field(..., description="详情数据")


class FavoriteArticleRequest(BaseModel):
    """收藏文章请求"""
    article: DiscoveryArticleSummary = Field(..., description="文章信息")


class FavoriteArticleItem(DiscoveryArticleSummary):
    """收藏文章项"""
    created_at: str = Field(..., description="收藏时间")


class FavoriteArticleListData(BaseModel):
    """收藏列表数据"""
    items: list[FavoriteArticleItem] = Field(default_factory=list, description="收藏列表")
    total: int = Field(0, description="总数量")


class FavoriteArticleListResponse(BaseModel):
    """收藏列表响应"""
    code: int = Field(200, description="状态码")
    message: str = Field("获取成功", description="消息")
    data: FavoriteArticleListData = Field(..., description="收藏数据")


class FavoriteToggleResponse(BaseModel):
    """收藏/取消收藏响应"""
    code: int = Field(200, description="状态码")
    message: str = Field("操作成功", description="消息")
    data: dict = Field(default_factory=dict, description="状态数据")
