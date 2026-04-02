"""
AI会话API路由
"""
from fastapi import APIRouter, Depends
from sqlalchemy.orm import Session

from app.database import get_db
from app.dependencies import get_current_user
from app.models.chat import (
    ChatMessageCreateRequest,
    ChatMessageListResponse,
    ChatMessageResponse,
    ChatSessionCreateRequest,
    ChatSessionListResponse,
    ChatSessionResponse,
)
from app.services.chat_service import get_chat_service

router = APIRouter(prefix="/api/chat", tags=["AI会话"])


@router.post("/sessions", response_model=ChatSessionResponse)
async def create_chat_session(
    request: ChatSessionCreateRequest,
    db: Session = Depends(get_db),
    current_user=Depends(get_current_user),
):
    request.user_id = current_user.id
    return get_chat_service().create_session(db, request)


@router.get("/sessions", response_model=ChatSessionListResponse)
async def get_chat_sessions(
    db: Session = Depends(get_db),
    current_user=Depends(get_current_user),
):
    return get_chat_service().get_sessions(db, current_user.id)


@router.get("/sessions/{session_id}/messages", response_model=ChatMessageListResponse)
async def get_chat_session_messages(
    session_id: int,
    db: Session = Depends(get_db),
    current_user=Depends(get_current_user),
):
    return get_chat_service().get_messages(db, session_id, current_user.id)


@router.delete("/sessions/{session_id}")
async def delete_chat_session(
    session_id: int,
    db: Session = Depends(get_db),
    current_user=Depends(get_current_user),
):
    return get_chat_service().delete_session(db, session_id, current_user.id)


@router.post("/sessions/{session_id}/messages", response_model=ChatMessageResponse)
async def create_chat_message(
    session_id: int,
    request: ChatMessageCreateRequest,
    db: Session = Depends(get_db),
    current_user=Depends(get_current_user),
):
    return get_chat_service().save_user_message(db, session_id, current_user.id, request)