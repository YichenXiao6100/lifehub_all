"""
AI会话相关Pydantic模型
"""
from typing import Any, List, Optional

from pydantic import BaseModel, Field


class ChatSessionCreateRequest(BaseModel):
    user_id: Optional[int] = Field(None, description="用户ID")
    title: Optional[str] = Field(None, description="会话标题")
    assistant_type: str = Field("exercise", description="助手类型")


class ChatSessionData(BaseModel):
    id: int = Field(..., description="会话ID")
    user_id: int = Field(..., description="用户ID")
    title: str = Field(..., description="会话标题")
    assistant_type: str = Field(..., description="助手类型")
    created_at: Optional[str] = Field(None, description="创建时间")
    updated_at: Optional[str] = Field(None, description="更新时间")
    is_deleted: bool = Field(False, description="是否删除")


class ChatSessionListResponse(BaseModel):
    code: int = Field(200, description="状态码")
    message: str = Field("获取成功", description="消息")
    data: List[ChatSessionData] = Field(default_factory=list, description="会话列表")


class ChatSessionResponse(BaseModel):
    code: int = Field(200, description="状态码")
    message: str = Field("操作成功", description="消息")
    data: Optional[ChatSessionData] = Field(None, description="会话数据")


class ChatMessageCreateRequest(BaseModel):
    content: str = Field(..., description="消息内容", min_length=1, max_length=4000)
    role: str = Field("user", description="消息角色")


class ChatMessageData(BaseModel):
    id: int = Field(..., description="消息ID")
    session_id: int = Field(..., description="会话ID")
    role: str = Field(..., description="消息角色")
    content: str = Field(..., description="消息内容")
    trip_id: Optional[int] = Field(None, description="关联行程ID")
    flow_type: Optional[str] = Field(None, description="流程类型")
    trace_json: Optional[List[dict[str, Any]]] = Field(None, description="执行追踪JSON")
    created_at: Optional[str] = Field(None, description="创建时间")


class ChatMessageListResponse(BaseModel):
    code: int = Field(200, description="状态码")
    message: str = Field("获取成功", description="消息")
    data: List[ChatMessageData] = Field(default_factory=list, description="消息列表")


class ChatMessageResponse(BaseModel):
    code: int = Field(200, description="状态码")
    message: str = Field("操作成功", description="消息")
    data: Optional[ChatMessageData] = Field(None, description="消息数据")