"""
AI会话CRUD
"""
from typing import List, Optional

from sqlalchemy.orm import Session

from app.db_models.chat_message import ChatMessage
from app.db_models.chat_session import ChatSession


def create_chat_session(db: Session, session: ChatSession) -> ChatSession:
    db.add(session)
    db.commit()
    db.refresh(session)
    return session


def get_chat_session_by_id(db: Session, session_id: int) -> Optional[ChatSession]:
    return db.query(ChatSession).filter(ChatSession.id == session_id).first()


def get_chat_sessions_by_user(db: Session, user_id: int) -> List[ChatSession]:
    return (
        db.query(ChatSession)
        .filter(ChatSession.user_id == user_id, ChatSession.is_deleted == False)
        .order_by(ChatSession.updated_at.desc(), ChatSession.created_at.desc())
        .all()
    )


def update_chat_session(db: Session, session: ChatSession) -> ChatSession:
    db.add(session)
    db.commit()
    db.refresh(session)
    return session


def delete_chat_session_messages(db: Session, session_id: int) -> int:
    deleted = (
        db.query(ChatMessage)
        .filter(ChatMessage.session_id == session_id)
        .delete(synchronize_session=False)
    )
    db.commit()
    return deleted


def create_chat_message(db: Session, message: ChatMessage) -> ChatMessage:
    db.add(message)
    db.commit()
    db.refresh(message)
    return message


def get_chat_messages_by_session(db: Session, session_id: int) -> List[ChatMessage]:
    return (
        db.query(ChatMessage)
        .filter(ChatMessage.session_id == session_id)
        .order_by(ChatMessage.created_at.asc(), ChatMessage.id.asc())
        .all()
    )