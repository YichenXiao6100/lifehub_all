"""
文章收藏表模型
"""
from sqlalchemy import Column, Integer, String, JSON, TIMESTAMP, UniqueConstraint
from sqlalchemy.sql import func

from app.database import Base


class ArticleFavorite(Base):
    """用户文章收藏"""
    __tablename__ = "article_favorite"

    id = Column(Integer, primary_key=True, autoincrement=True, comment="主键ID")
    user_id = Column(Integer, nullable=False, index=True, comment="用户ID")
    article_id = Column(String(64), nullable=False, comment="文章ID")
    title = Column(String(255), nullable=False, comment="文章标题")
    summary = Column(String(1000), nullable=False, comment="文章摘要")
    cover_image = Column(String(500), comment="封面图URL")
    source_name = Column(String(100), nullable=False, comment="来源名称")
    article_url = Column(String(1000), nullable=False, comment="原文链接")
    category = Column(String(50), nullable=False, comment="分类")
    tags = Column(JSON, comment="标签列表")
    publish_time = Column(String(64), nullable=False, comment="发布时间")
    created_at = Column(TIMESTAMP, server_default=func.now(), comment="收藏时间")

    __table_args__ = (
        UniqueConstraint("user_id", "article_id", name="uk_user_article_favorite"),
    )
