"""
AI会话服务
"""
from datetime import datetime
from typing import Any, List, Optional
import json

from fastapi import HTTPException
from sqlalchemy.orm import Session

from app.crud import chat_crud
from app.db_models.chat_message import ChatMessage
from app.db_models.chat_session import ChatSession
from app.models.chat import (
    ChatMessageCreateRequest,
    ChatMessageData,
    ChatMessageListResponse,
    ChatMessageResponse,
    ChatSessionCreateRequest,
    ChatSessionData,
    ChatSessionListResponse,
    ChatSessionResponse,
)


def _dt_to_str(value) -> Optional[str]:
    if value is None:
        return None
    if isinstance(value, str):
        return value
    if hasattr(value, "isoformat"):
        return value.isoformat()
    return str(value)


def _session_to_data(session: ChatSession) -> ChatSessionData:
    return ChatSessionData(
        id=session.id,
        user_id=session.user_id,
        title=session.title,
        assistant_type=session.assistant_type,
        created_at=_dt_to_str(session.created_at),
        updated_at=_dt_to_str(session.updated_at),
        is_deleted=bool(session.is_deleted),
    )


def _message_to_data(message: ChatMessage) -> ChatMessageData:
    trace_json = message.trace_json
    if isinstance(trace_json, str):
        try:
            trace_json = json.loads(trace_json)
        except Exception:
            trace_json = None

    return ChatMessageData(
        id=message.id,
        session_id=message.session_id,
        role=message.role,
        content=message.content,
        trip_id=message.trip_id,
        flow_type=message.flow_type,
        trace_json=trace_json,
        created_at=_dt_to_str(message.created_at),
    )


class ChatService:
    def create_session(self, db: Session, request: ChatSessionCreateRequest) -> ChatSessionResponse:
        title = (request.title or "").strip() or "新对话"
        session = ChatSession(
            user_id=request.user_id,
            title=title,
            assistant_type=request.assistant_type or "exercise",
            is_deleted=False,
        )
        session = chat_crud.create_chat_session(db, session)
        return ChatSessionResponse(code=200, message="会话创建成功", data=_session_to_data(session))

    def get_sessions(self, db: Session, user_id: int) -> ChatSessionListResponse:
        sessions = chat_crud.get_chat_sessions_by_user(db, user_id)
        return ChatSessionListResponse(
            code=200,
            message="获取成功",
            data=[_session_to_data(session) for session in sessions],
        )

    def get_messages(self, db: Session, session_id: int, user_id: int) -> ChatMessageListResponse:
        session = chat_crud.get_chat_session_by_id(db, session_id)
        if not session or session.is_deleted:
            raise HTTPException(status_code=404, detail=f"会话不存在，session_id: {session_id}")
        if session.user_id != user_id:
            raise HTTPException(status_code=403, detail="无权限查看该会话")

        messages = chat_crud.get_chat_messages_by_session(db, session_id)
        return ChatMessageListResponse(
            code=200,
            message="获取成功",
            data=[_message_to_data(message) for message in messages],
        )

    def save_user_message(
        self,
        db: Session,
        session_id: int,
        user_id: int,
        request: ChatMessageCreateRequest,
    ) -> ChatMessageResponse:
        session = chat_crud.get_chat_session_by_id(db, session_id)
        if not session or session.is_deleted:
            raise HTTPException(status_code=404, detail=f"会话不存在，session_id: {session_id}")
        if session.user_id != user_id:
            raise HTTPException(status_code=403, detail="无权限在该会话中发送消息")

        content = request.content.strip()
        if not content:
            raise HTTPException(status_code=400, detail="消息内容不能为空")

        message = ChatMessage(
            session_id=session_id,
            role=request.role or "user",
            content=content,
        )
        message = chat_crud.create_chat_message(db, message)

        if session.title == "新对话":
            session.title = content[:20]
        session.updated_at = datetime.now()
        chat_crud.update_chat_session(db, session)

        return ChatMessageResponse(code=200, message="消息保存成功", data=_message_to_data(message))

    def save_assistant_message(
        self,
        db: Session,
        session_id: int,
        user_id: int,
        content: str,
        trip_id: Optional[int] = None,
        flow_type: Optional[str] = None,
        trace_json: Optional[List[dict[str, Any]]] = None,
    ) -> ChatMessageResponse:
        session = chat_crud.get_chat_session_by_id(db, session_id)
        if not session or session.is_deleted:
            raise HTTPException(status_code=404, detail=f"会话不存在，session_id: {session_id}")
        if session.user_id != user_id:
            raise HTTPException(status_code=403, detail="无权限在该会话中写入消息")

        message = ChatMessage(
            session_id=session_id,
            role="assistant",
            content=content.strip(),
            trip_id=trip_id,
            flow_type=flow_type,
            trace_json=trace_json,
        )
        message = chat_crud.create_chat_message(db, message)
        session.updated_at = datetime.now()
        chat_crud.update_chat_session(db, session)

        return ChatMessageResponse(code=200, message="消息保存成功", data=_message_to_data(message))

    def delete_session(self, db: Session, session_id: int, user_id: int) -> dict:
        session = chat_crud.get_chat_session_by_id(db, session_id)
        if not session or session.is_deleted:
            raise HTTPException(status_code=404, detail=f"会话不存在，session_id: {session_id}")
        if session.user_id != user_id:
            raise HTTPException(status_code=403, detail="无权限删除该会话")

        deleted_messages = chat_crud.delete_chat_session_messages(db, session_id)
        session.is_deleted = True
        session.updated_at = datetime.now()
        chat_crud.update_chat_session(db, session)

        return {
            "code": 200,
            "message": "会话删除成功",
            "data": {
                "session_id": session_id,
                "deleted_messages": deleted_messages,
            },
        }


_chat_service: Optional[ChatService] = None


def get_chat_service() -> ChatService:
    global _chat_service
    if _chat_service is None:
        _chat_service = ChatService()
    return _chat_service