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

<<<<<<< HEAD
# 尝试导入地理编码库（可选）
try:
    from geopy.geocoders import Nominatim
    from geopy.exc import GeocoderTimedOut, GeocoderServiceError
    GEOCODING_AVAILABLE = True
except ImportError:
    GEOCODING_AVAILABLE = False
    print("警告: 未安装geopy，地理编码功能将不可用，将使用经纬度坐标")

# 尝试导入火山引擎SDK（可选）
try:
    from volcenginesdkarkruntime import Ark
    ARK_AVAILABLE = True
except ImportError:
    try:
        # 尝试备用导入方式
        from volcengine.ark import Ark
        ARK_AVAILABLE = True
    except ImportError:
        ARK_AVAILABLE = False
        print("警告: 未安装volcengine-python-sdk[ark]，菜单识别功能将不可用")


class AIService:
    """AI服务类，封装AI API调用"""
    
    def __init__(self):
        """初始化AI服务"""
        # 初始化通义千问（用于行程生成等）
        dashscope_api_key = os.getenv("DASHSCOPE_API_KEY")
        #if not dashscope_api_key:
        #    raise ValueError("未设置DASHSCOPE_API_KEY环境变量")
        dashscope.api_key = dashscope_api_key
        
        # 初始化火山引擎豆包AI（用于菜单识别和菜品分析）
        self.ark_client = None
        if ARK_AVAILABLE:
            ark_api_key = os.getenv("ARK_API_KEY")
            if ark_api_key:
                try:
                    self.ark_client = Ark(
                        base_url='https://ark.cn-beijing.volces.com/api/v3',
                        api_key=ark_api_key,
                    )
                    print("✓ 火山引擎豆包AI初始化成功")
                except Exception as e:
                    print(f"警告: 火山引擎豆包AI初始化失败: {e}")
                    print("菜品识别和分析功能将不可用")
            else:
                print("警告: 未设置ARK_API_KEY，菜单识别功能将不可用")
        
        # 初始化地理编码器（用于将经纬度转换为地理位置）
        self.geocoder = None
        if GEOCODING_AVAILABLE:
            try:
                # 使用Nominatim服务（免费，无需API key）
                self.geocoder = Nominatim(user_agent="lifehub_app")
                print("✓ 地理编码服务初始化成功")
            except Exception as e:
                print(f"警告: 地理编码服务初始化失败: {e}")
                print("将使用经纬度坐标，不进行地理编码")

    def _log_ai_call(
        self,
=======
def _log_ai_call(
>>>>>>> 254cf38ca2a42692604d7bd5729cf368924648f6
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
