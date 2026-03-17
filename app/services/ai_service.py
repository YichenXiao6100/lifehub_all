"""
AI服务 - 调用通义千问API（行程生成）和火山引擎豆包AI（菜品识别和分析）
"""
import os
import json
import re
import base64
import time
import tempfile
import logging
from typing import List, Optional, Tuple, Dict
from concurrent.futures import ThreadPoolExecutor, as_completed
import dashscope
from dashscope import Generation

logger = logging.getLogger(__name__)

# Phase 57: Few-shot Prompt模板服务（延迟导入，避免循环依赖）
_prompt_template_service = None
def _get_prompt_tpl_service():
    """延迟获取Prompt模板服务单例"""
    global _prompt_template_service
    if _prompt_template_service is None:
        try:
            from app.services.prompt_template_service import get_prompt_template_service
            _prompt_template_service = get_prompt_template_service()
        except Exception as e:
            logger.warning(f"Prompt模板服务初始化失败，将使用硬编码Prompt: {e}")
    return _prompt_template_service

def _log_ai_call(
        call_type: str,
        model_name: str,
        input_summary: str,
        success: bool,
        latency_ms: int,
        user_id: Optional[int] = None,
        output_summary: Optional[str] = None,
        error_message: Optional[str] = None,
        token_usage: Optional[int] = None,
    ) -> None:
        """Phase 56: 记录AI调用日志（使用独立DB会话，不影响主流程）"""
        try:
            from app.database import SessionLocal
            from app.services.ai_log_service import get_ai_log_service
            db = SessionLocal()
            try:
                ai_log_service = get_ai_log_service()
                ai_log_service.log_ai_call(
                    db=db,
                    call_type=call_type,
                    model_name=model_name,
                    input_summary=input_summary,
                    success=success,
                    latency_ms=latency_ms,
                    user_id=user_id,
                    output_summary=output_summary,
                    error_message=error_message,
                    token_usage=token_usage,
                )
            finally:
                db.close()
        except Exception as e:
            logger.warning(f"AI调用日志记录失败: {e}")
