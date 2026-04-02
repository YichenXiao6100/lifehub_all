"""
AI消息表模型
"""
from sqlalchemy import Column, Integer, String, Text, TIMESTAMP, ForeignKey, JSON
from sqlalchemy.sql import func
from sqlalchemy.orm import relationship

from app.database import Base


class ChatMessage(Base):
    __tablename__ = "chat_message"

    id = Column(Integer, primary_key=True, autoincrement=True, comment="消息ID")
    session_id = Column(Integer, ForeignKey("chat_session.id", ondelete="CASCADE"), nullable=False, comment="会话ID")
    role = Column(String(20), nullable=False, comment="消息角色:user/assistant/system")
    content = Column(Text, nullable=False, comment="消息内容")
    trip_id = Column(Integer, ForeignKey("trip_plan.id", ondelete="SET NULL"), nullable=True, comment="关联行程ID")
    flow_type = Column(String(20), nullable=True, comment="流程类型: agent/legacy")
    trace_json = Column(JSON, nullable=True, comment="执行追踪JSON")
    created_at = Column(TIMESTAMP, server_default=func.now(), comment="创建时间")

    session = relationship("ChatSession", back_populates="messages")
    trip = relationship("TripPlan")

    def __repr__(self):
        return f"<ChatMessage(id={self.id}, session_id={self.session_id}, role={self.role})>"