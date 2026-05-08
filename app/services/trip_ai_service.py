"""
行程生成 AI 服务 - 从 ai_service.py 拆分

职责：仅负责行程生成（通义千问），不初始化豆包AI
调用方：trip_service.py
"""
import os
import logging
import dashscope
from dashscope import Generation

from app.services.ai_service import _get_prompt_tpl_service,_log_ai_call
logger = logging.getLogger(__name__)
import json
import re
import base64
import time
import tempfile
from typing import List, Optional, Tuple, Dict, Any
from concurrent.futures import ThreadPoolExecutor, as_completed


# 尝试导入地理编码库（可选）
try:
    from geopy.geocoders import Nominatim
    from geopy.exc import GeocoderTimedOut, GeocoderServiceError
    GEOCODING_AVAILABLE = True
except ImportError:
    GEOCODING_AVAILABLE = False



class TripAIService():
    """
    行程生成专用 AI 服务

    只初始化通义千问（dashscope）和地理编码器，不初始化豆包AI（ark_client）。
    继承 AIService 的所有行程生成方法：generate_trip 及其所有私有辅助方法。
    """

    def __init__(self):
        dashscope_api_key = os.getenv("DASHSCOPE_API_KEY")
        if not dashscope_api_key:
            raise ValueError("未设置DASHSCOPE_API_KEY环境变量")
        dashscope.api_key = dashscope_api_key

        # 不初始化豆包AI
        self.ark_client = None

        # 初始化地理编码器
        self.geocoder = None
        if GEOCODING_AVAILABLE:
            try:
                self.geocoder = Nominatim(user_agent="lifehub_app")
                print("✓ 地理编码服务初始化成功")
            except Exception as e:
                logger.warning(f"地理编码服务初始化失败: {e}")



    def generate_trip(
        self,
        query: str,
        preferences: dict = None,
        calories_intake: float = 0.0,
        user_location: dict = None,
        user_id: int = None,
        user_weight_kg: Optional[float] = None,
    ) -> dict:
        """
        生成运动计划（餐后运动规划）

        Args:
            query: 用户查询文本（如"规划餐后运动，消耗300卡路里"）
            preferences: 用户偏好（健康目标、过敏原等）
            calories_intake: 今日已摄入卡路里
            user_location: 用户位置信息 {"latitude": float, "longitude": float}
            user_id: 用户ID（用于AI调用日志）

        Returns:
            包含运动计划数据的字典
        """
        from app.services.mets_service import get_mets_service

        w = float(user_weight_kg) if user_weight_kg and user_weight_kg > 0 else get_mets_service().DEFAULT_WEIGHT_KG
        # 第一步：提取运动意图（传入体重用于纠正「目标消耗=全天摄入」等错误）
        intent = self._extract_exercise_intent(
            query, preferences, calories_intake, user_location, user_id, user_weight_kg=w
        )
        # 第二步：生成运动计划
        trip_data = self._generate_exercise_plan(
            intent, preferences, calories_intake, user_location, query, user_id, user_weight_kg=w
        )

        # 第三步：POI增强 - 用真实地点替换LLM虚构地点
        trip_data = self._enrich_plan_with_poi(trip_data, user_location)

        return trip_data

    def _reverse_geocode(self, latitude: float, longitude: float) -> Optional[Dict[str, str]]:
        """逆地理编码：优先高德，失败后回退 Nominatim。"""
        amap_key = os.getenv("AMAP_KEY", "")

        # 1) 优先高德逆地理编码（与POI来源一致，稳定性更高）
        if amap_key:
            try:
                import requests
                url = "https://restapi.amap.com/v3/geocode/regeo"
                params = {
                    "key": amap_key,
                    "location": f"{longitude},{latitude}",
                    "extensions": "base",
                    "output": "json",
                }
                resp = requests.get(url, params=params, timeout=8)
                data = resp.json()
                if data.get("status") == "1":
                    regeocode = data.get("regeocode", {}) or {}
                    addr = regeocode.get("addressComponent", {}) or {}
                    city_value = addr.get("city")
                    if isinstance(city_value, list):
                        city_value = city_value[0] if city_value else ""
                    city = city_value or addr.get("province") or ""
                    district = addr.get("district") or ""
                    province = addr.get("province") or ""
                    full_address = regeocode.get("formatted_address") or ""
                    return {
                        "city": city,
                        "district": district,
                        "province": province,
                        "country": "中国",
                        "full_address": full_address,
                    }
                logger.warning(f"高德逆地理编码失败: {data.get('info')}")
            except Exception as e:
                logger.warning(f"高德逆地理编码异常: {e}")

        # 2) 回退到Nominatim
        if not self.geocoder:
            return None

        try:
            location = self.geocoder.reverse((latitude, longitude), timeout=8, language="zh")
            if location:
                raw = getattr(location, "raw", {}) or {}
                address = raw.get("address", {}) if isinstance(raw.get("address", {}), dict) else {}
                city = address.get("city") or address.get("town") or address.get("village") or address.get("municipality") or ""
                district = address.get("suburb") or address.get("district") or address.get("county") or ""
                province = address.get("state") or address.get("province") or address.get("region") or ""
                country = address.get("country") or ""
                full_address = location.address or (raw.get("display_name") or "")
                return {
                    "city": city,
                    "district": district,
                    "province": province,
                    "country": country,
                    "full_address": full_address,
                }
        except (GeocoderTimedOut, GeocoderServiceError, Exception) as e:
            logger.warning(f"Nominatim逆地理编码失败: {e}")
            return None

        return None

    def _build_exercise_location_hint(self, user_location: Optional[dict]) -> Tuple[str, Optional[Dict[str, str]]]:
        """构建运动意图提取阶段的位置信息提示，并返回geo_info。"""
        if not user_location:
            return "", None

        lat = user_location.get("latitude")
        lon = user_location.get("longitude")
        if lat is None or lon is None:
            return "", None

        geo_info = self._reverse_geocode(lat, lon)
        if geo_info:
            location_parts = [
                geo_info.get("city"),
                geo_info.get("district"),
                geo_info.get("province"),
            ]
            location_desc = "、".join([part for part in location_parts if part]) or geo_info.get("full_address", "")
            hint = f"""
用户GPS位置：纬度 {lat:.6f}, 经度 {lon:.6f}
逆地理编码结果：{location_desc}
"""
            return hint, geo_info

        hint = f"""
用户GPS位置：纬度 {lat:.6f}, 经度 {lon:.6f}
逆地理编码结果不可用，请根据经纬度推断运动区域。
"""
        return hint, None

    def _destination_from_geo_info(self, geo_info: Optional[Dict[str, str]]) -> Optional[str]:
        """根据geo_info生成稳定的destination（不依赖LLM）。"""
        if not geo_info:
            return None
        city = (geo_info.get("city") or "").strip()
        district = (geo_info.get("district") or "").strip()
        province = (geo_info.get("province") or "").strip()
        full_address = (geo_info.get("full_address") or "").strip()
        if city and district:
            return f"{city}{district}"
        if city:
            return city
        if district:
            return district
        if province:
            return province
        return full_address or None

    def _build_default_exercise_intent(
        self,
        calories_intake: float,
        user_location: Optional[dict],
        user_weight_kg: Optional[float] = None,
    ) -> dict:
        """构建意图提取失败时的默认值。"""
        from datetime import datetime

        today = datetime.now().date()
        calories_target = self._resolve_reasonable_calories_target(
            None, calories_intake, user_weight_kg
        )
        default_destination = "当前位置附近" if user_location else "附近"
        return {
            "destination": default_destination,
            "startDate": today.strftime("%Y-%m-%d"),
            "endDate": today.strftime("%Y-%m-%d"),
            "days": 1,
            "calories_target": calories_target,
            "exercise_type": None,
            "duration_minutes": None,
            "intensity": None,
        }

    @staticmethod
    def _parse_total_duration_from_query(query: str) -> Optional[int]:
        """从 query 中解析所有时长并求和。

        支持格式：X分钟 / Xmin / X小时 / X个小时 / Xh
        """
        if not query:
            return None
        total = 0
        for m in re.finditer(r"(\d+)\s*(?:分钟|min(?:ute)?s?)", query, re.IGNORECASE):
            total += int(m.group(1))
        for m in re.finditer(r"(\d+(?:\.\d+)?)\s*(?:小时|个小时|h(?:our)?s?)", query, re.IGNORECASE):
            total += int(float(m.group(1)) * 60)
        return total if total > 0 else None

    @staticmethod
    def _clamp_user_weight_kg(w: Optional[float]) -> float:
        from app.services.mets_service import get_mets_service

        default = get_mets_service().DEFAULT_WEIGHT_KG
        try:
            x = float(w) if w is not None and float(w) > 0 else default
        except (TypeError, ValueError):
            x = default
        return max(40.0, min(130.0, x))

    @staticmethod
    def _coerce_calories_target_value(value: Any) -> Optional[int]:
        if value is None:
            return None
        try:
            if isinstance(value, str):
                m = re.search(r"(\d+)", value.strip())
                return int(m.group(1)) if m else None
            v = int(float(value))
            return v if v > 0 else None
        except (TypeError, ValueError):
            return None

    @staticmethod
    def _resolve_reasonable_calories_target(
        raw_target: Optional[int],
        calories_intake: float,
        user_weight_kg: Optional[float],
    ) -> int:
        """
        calories_target 表示「本次运动计划希望累计消耗」，绝不能等于用户全天饮食摄入。
        模型常错误地把今日摄入照抄为目标消耗，这里用规则纠正。
        """
        w = TripAIService._clamp_user_weight_kg(user_weight_kg)
        intake = max(0.0, float(calories_intake or 0.0))

        def default_session_target() -> int:
            if intake > 0.0:
                v = int(0.15 * intake + 2.2 * w)
                return max(220, min(680, v))
            v2 = int(4.0 * w)
            return max(200, min(520, v2))

        raw = raw_target
        if raw is None or raw <= 0:
            return default_session_target()

        ct = max(1, int(raw))
        # 单次锻炼经验上限（kcal），与体重相关
        session_ceiling = min(1000, max(560, int(12.5 * w)))

        if intake >= 250.0:
            if ct >= intake * 0.72:
                return default_session_target()
            near = max(30.0, 0.02 * intake)
            if abs(float(ct) - intake) <= near:
                return default_session_target()

        ct = min(ct, session_ceiling)
        return max(120, ct)

    def _normalize_exercise_intent(
        self,
        intent: dict,
        calories_intake: float,
        query: str,
        user_location: Optional[dict],
        user_weight_kg: Optional[float] = None,
    ) -> dict:
        """对模型返回的运动意图进行规则化，提升稳定性。"""
        intent = self._fix_date_and_days(intent)

        raw_ct = self._coerce_calories_target_value(intent.get("calories_target"))
        intent["calories_target"] = self._resolve_reasonable_calories_target(
            raw_ct, calories_intake, user_weight_kg
        )

        if not intent.get("destination"):
            intent["destination"] = None

        duration = intent.get("duration_minutes")
        if isinstance(duration, str):
            m = re.search(r"(\d+)", duration)
            duration = int(m.group(1)) if m else None
        if not isinstance(duration, int) or duration <= 0:
            duration = self._parse_total_duration_from_query(query)
        intent["duration_minutes"] = duration

        intensity = intent.get("intensity")
        if intensity not in {"低", "中", "高"}:
            et = (intent.get("exercise_type") or "").lower()
            if et in {"walking", "tai_chi"}:
                intensity = "低"
            elif et in {"jogging", "cycling", "yoga"}:
                intensity = "中"
            elif et in {"running", "swimming", "hiit"}:
                intensity = "高"
            else:
                intensity = None
        intent["intensity"] = intensity

        return intent

    def _extract_exercise_intent(
        self,
        query: str,
        preferences: dict = None,
        calories_intake: float = 0.0,
        user_location: dict = None,
        user_id: int = None,
        user_weight_kg: Optional[float] = None,
    ) -> dict:
        """提取运动意图（简化版：经纬度优先 + 规则校验兜底）。"""
        calories_info = f"\n用户今日已摄入卡路里：{calories_intake:.1f} kcal"
        from datetime import datetime
        today_str = datetime.now().date().strftime("%Y-%m-%d")

        # 仅依赖GPS上下文，并将geo_info传递给下一阶段，避免LLM生成destination造成幻觉
        location_hint, geo_info = self._build_exercise_location_hint(user_location)
        stable_destination = self._destination_from_geo_info(geo_info)

        prompt = f"""请从以下用户查询中提取餐后运动规划的关键信息，并以JSON格式返回。

用户查询："{query}"
{calories_info}
{location_hint}

系统当前日期：{today_str}

要求提取的信息：
1. startDate: 运动开始日期（YYYY-MM-DD格式）
2. endDate: 运动结束日期（YYYY-MM-DD格式）
3. days: 运动天数（整数）
4. calories_target: **本次运动计划**希望累计消耗的卡路里（整数，kcal）。这是单次/本轮锻炼的能量目标，**绝不是**用户「今日饮食已摄入」的总热量；二者含义不同，禁止把上方提示里的摄入数字抄成本字段。用户未明确说要消耗多少时，填入 null 或不填（由后端规则推算合理单次目标，通常约在数百 kcal）。
5. exercise_type: 运动类型偏好（如"散步"、"跑步"、"骑行"、"游泳"等，如果未指定则为null）
6. duration_minutes: 期望运动时长（整数，分钟，如"30分钟"→30，未指定则为null）
7. intensity: 运动强度（"低"/"中"/"高"，根据运动类型和用户描述推断，未指定则为null）

强度推断规则：
- 散步/太极 → 低强度
- 慢跑/骑行/瑜伽 → 中强度
- 跑步/游泳/HIIT → 高强度
- 用户明确说"中等强度"、"高强度"等，直接使用

仅返回JSON对象，不要其他解释或Markdown。

严格禁止抄写任何示例值（尤其是日期）。startDate/endDate 必须根据用户查询或当前系统日期 {today_str} 计算。
"""

        # Phase 57: 尝试使用模板服务构建意图提取prompt
        tpl_svc = _get_prompt_tpl_service()
        if tpl_svc is not None:
            try:
                rendered = tpl_svc.render_prompt("exercise_intent", variables={
                    "query": query,
                    "calories_info": calories_info,
                    "explicit_place_hint": "",
                    "location_hint": location_hint,
                    "today_date": today_str,
                })
                # 将few-shot示例内联到prompt文本中（qwen-turbo使用单prompt模式）
                parts = [rendered["system_prompt"], ""]
                for i in range(0, len(rendered["few_shot_messages"]), 2):
                    user_msg = rendered["few_shot_messages"][i]["content"]
                    asst_msg = rendered["few_shot_messages"][i + 1]["content"] if i + 1 < len(rendered["few_shot_messages"]) else ""
                    parts.append(f"示例输入：{user_msg}")
                    parts.append(f"示例输出：{asst_msg}")
                    parts.append("")
                parts.append(rendered["user_prompt"])
                prompt = "\n".join(parts)
            except Exception as e:
                logger.warning(f"模板服务渲染exercise_intent失败，回退硬编码: {e}")

        _intent_start = time.time()
        try:
            response = Generation.call(
                model="qwen-turbo",
                prompt=prompt,
                result_format='message'
            )

            if response.status_code == 200:
                content = response.output.choices[0].message.content
                # 提取JSON
                json_start = content.find('{')
                json_end = content.rfind('}') + 1

                if json_start != -1 and json_end > json_start:
                    json_str = content[json_start:json_end]
                    intent = json.loads(json_str)
                    intent = self._normalize_exercise_intent(
                        intent, calories_intake, query, user_location, user_weight_kg=user_weight_kg
                    )
                    intent["geo_info"] = geo_info
                    intent["destination"] = stable_destination

                    # Phase 56: 记录成功的AI调用
                    _intent_latency = int((time.time() - _intent_start) * 1000)
                    _log_ai_call(
                        call_type="exercise_intent",
                        model_name="qwen-turbo",
                        input_summary=query,
                        success=True,
                        latency_ms=_intent_latency,
                        user_id=user_id,
                        output_summary=f"destination={intent.get('destination')}, calories_target={intent.get('calories_target')}",
                    )
                    return intent
                else:
                    raise ValueError("未找到JSON数据")
            else:
                raise Exception(f"API调用失败: {response.message}")

        except Exception as e:
            # Phase 56: 记录失败的AI调用
            _intent_latency = int((time.time() - _intent_start) * 1000)
            _log_ai_call(
                call_type="exercise_intent",
                model_name="qwen-turbo",
                input_summary=query,
                success=False,
                latency_ms=_intent_latency,
                user_id=user_id,
                error_message=str(e),
            )
            print(f"提取运动意图失败: {str(e)}")
            fallback_intent = self._build_default_exercise_intent(
                calories_intake, user_location, user_weight_kg=user_weight_kg
            )
            fallback_intent["geo_info"] = geo_info
            fallback_intent["destination"] = stable_destination
            return fallback_intent

    def _generate_exercise_plan(
        self,
        intent: dict,
        preferences: dict = None,
        calories_intake: float = 0.0,
        user_location: dict = None,
        query: str = "",
        user_id: int = None,
        user_weight_kg: float = 70.0,
    ) -> dict:
        """生成运动计划"""
        geo_info = intent.get("geo_info") if isinstance(intent.get("geo_info"), dict) else None
        destination = intent.get("destination") or self._destination_from_geo_info(geo_info) or "运动场所"

        days = intent.get("days", 1)
        calories_target = intent.get("calories_target", 200)
        exercise_type = intent.get("exercise_type")

        # 构建Prompt
        preference_text = ""
        if preferences:
            health_goal = preferences.get("healthGoal")
            if health_goal:
                health_goal_map = {
                    "reduce_fat": "减脂",
                    "gain_muscle": "增肌",
                    "control_sugar": "控糖",
                    "balanced": "均衡"
                }
                preference_text += f"健康目标：{health_goal_map.get(health_goal, health_goal)}。"

        w_kg = float(user_weight_kg) if user_weight_kg and user_weight_kg > 0 else 70.0
        weight_context = (
            f"\n【系统档案】用户体重（用于 METs 与热量估算的唯一依据）：{w_kg:.1f} kg。"
            "aiExplanation 中若需提及体重，仅可使用该数值，禁止假设或编造其它体重（如「例如70kg」「假设体重」等）。"
        )
        calories_context = ""
        if calories_intake > 0:
            calories_context = (
                f"\n【今日摄入】用户今日已记录饮食摄入约 {calories_intake:.0f} kcal。"
                f"请在 aiExplanation 中明确说明：该摄入水平与本计划目标消耗（约 {calories_target} kcal）"
                "如何共同影响当日能量平衡（例如餐后活动、控制强度、避免过度节食等），不得忽略摄入数据。"
            )
        else:
            calories_context = (
                "\n【今日摄入】当前尚无今日饮食记录或摄入为 0；aiExplanation 中可建议用户记录饮食，并说明本计划对达成消耗目标的作用。"
            )

        # 仅使用上游传入的geo_info，避免重复逆地理编码
        final_city = (geo_info or {}).get("city")
        location_context = ""
        if geo_info:
            location_parts = [
                geo_info.get("city"),
                geo_info.get("district"),
                geo_info.get("province"),
            ]
            location_desc = "、".join([part for part in location_parts if part]) or geo_info.get("full_address", "")
            location_context = f"""
用户地理定位信息：{location_desc}
重要提示：
1. placeName 仅填占位名称（如"运动场所"），不要编造具体地点
2. placeType 必须准确表达运动类型（walking/running/cycling/gym/swimming等）
3. 多个节点可有不同 placeType，表达多样化运动
"""
        elif user_location and user_location.get("latitude") is not None and user_location.get("longitude") is not None:
            lat = user_location["latitude"]
            lon = user_location["longitude"]
            location_context = f"""
用户GPS位置：纬度 {lat:.6f}, 经度 {lon:.6f}
重要提示：
1. placeName 仅填占位名称（如"运动场所"），不要编造具体地点
2. placeType 必须准确表达运动类型（walking/running/cycling/gym/swimming等）
"""

        # 如果没有提供日期，使用今天的日期
        from datetime import datetime, timedelta
        today = datetime.now().date()
        if "startDate" not in intent or not intent.get("startDate"):
            start_date = today.strftime("%Y-%m-%d")
        else:
            start_date = intent.get("startDate")

        if "endDate" not in intent or not intent.get("endDate"):
            start_date_obj = datetime.strptime(start_date, "%Y-%m-%d").date()
            end_date = (start_date_obj + timedelta(days=days - 1)).strftime("%Y-%m-%d")
        else:
            end_date = intent.get("endDate")

        exercise_type_text = f"运动类型：{exercise_type}。" if exercise_type else ""

        # 生成个性化标题提示
        title_hint = f"""
重要：title字段必须根据用户查询内容生成个性化、有意义的标题，不要总是使用"餐后运动计划"。
标题应该：
示例：如果用户查询"周末慢跑"，标题可以是"周末慢跑健身计划"；如果查询"餐后散步30分钟"，标题可以是"餐后散步计划"
"""

        duration_minutes = intent.get("duration_minutes")
        duration_hint = f"用户期望总运动时长：{duration_minutes} 分钟。" if isinstance(duration_minutes, int) and duration_minutes > 0 else ""

        prompt = f"""请为以下餐后运动需求生成详细的运动计划，并以JSON格式返回。

用户原始需求："{query}"

运动区域：{destination}
运动日期：{start_date} 至 {end_date}（共{days}天）
目标消耗卡路里：{calories_target} kcal
{weight_context}
{duration_hint}
{exercise_type_text}
{preference_text}
{title_hint}
{location_context}
{calories_context}

核心规则：
1. **严格按照用户需求中提到的每一项运动分别生成独立节点**。
   例如用户说"先散步15分钟，再慢跑20分钟，最后骑行1小时"，则必须生成3个节点：散步(15min) + 慢跑(20min) + 骑行(60min)。
2. 每个节点的duration必须严格遵循用户指定的时长，不要自行更改。
3. 如果用户没指定具体运动，根据目标卡路里自行合理拆分多个节点。
4. 如果days>1，每天至少1个节点，dayIndex从1递增。
5. 每个节点包含：
   - dayIndex: 第几天（从1开始）
   - startTime: 开始时间（HH:mm格式）
    - placeName: 占位名称（如"运动场所"或"待匹配地点"）
   - placeType: walking/running/cycling/jogging/park/gym/indoor/outdoor
   - duration: 运动时长（分钟，必须与用户指定一致）
   - cost: 预计消耗卡路里（kcal）
   - notes: 运动建议
6. title个性化，反映运动内容。
7. 不同节点允许使用相同占位名称。
8. 运动类型有walking/running/cycling/jogging/park/gym/indoor/outdoor/swiming/hiking等，如果用户明确指定运动地点和类型则听用户的，否则运动类型尽量从这里面选择。
9. 生成 aiExplanation：不少于约 280 字的多段中文说明，必须分段落或换行，依次写清：①如何理解用户需求与约束；②总卡路里/总时长/天数如何拆到各节点；③结合上文【今日摄入】说明对运动强度与安排的影响；④各运动类型与强度递进理由；⑤补水、热身拉伸、天气与安全的注意点。禁止占位符与空话套话；禁止出现与【系统档案】不一致的体重数字。
10. 生成 aiAdviceBullets：字符串数组，6～10 条，每条一句独立要点（执行顺序、强度、时长分配、与摄入/目标关系、可替代调整等），风格参考运动教练手记，便于 App 分条展示。

仅返回JSON，不要其他解释。

返回格式：
{{
    "title": "个性化标题",
    "destination": "{destination}",
    "startDate": "{start_date}",
    "endDate": "{end_date}",
    "aiExplanation": "（多段长文，含具体数字与理由）",
    "aiAdviceBullets": [
        "要点1：……",
        "要点2：……"
    ],
    "items": [
        {{
            "dayIndex": 1,
            "startTime": "19:00",
            "placeName": "运动场所",
            "placeType": "walking",
            "duration": 15,
            "cost": 50,
            "notes": "运动建议"
        }}
    ]
}}"""

        # Phase 57: 尝试使用模板服务构建运动计划prompt
        tpl_svc = _get_prompt_tpl_service()
        if tpl_svc is not None:
            try:
                rendered = tpl_svc.render_prompt("trip_generation", variables={
                    "query": query,
                    "destination": destination,
                    "start_date": start_date,
                    "end_date": end_date,
                    "days": str(days),
                    "calories_target": str(calories_target),
                    "weight_context": weight_context,
                    "duration_hint": duration_hint,
                    "exercise_type_text": exercise_type_text,
                    "preference_text": preference_text,
                    "title_hint": title_hint,
                    "calories_context": calories_context,
                    "location_context": location_context,
                })
                # 将few-shot示例内联到prompt文本中（qwen-turbo使用单prompt模式）
                parts = [rendered["system_prompt"], ""]
                for i in range(0, len(rendered["few_shot_messages"]), 2):
                    user_msg = rendered["few_shot_messages"][i]["content"]
                    asst_msg = rendered["few_shot_messages"][i + 1]["content"] if i + 1 < len(rendered["few_shot_messages"]) else ""
                    parts.append(f"示例输入：{user_msg}")
                    parts.append(f"示例输出：{asst_msg}")
                    parts.append("")
                parts.append(rendered["user_prompt"])
                prompt = "\n".join(parts)
            except Exception as e:
                logger.warning(f"模板服务渲染trip_generation失败，回退硬编码: {e}")

        _plan_start = time.time()
        try:
            response = Generation.call(
                model="qwen-turbo",
                prompt=prompt,
                result_format='message'
            )

            if response.status_code == 200:
                content = response.output.choices[0].message.content
                # 提取JSON
                json_start = content.find('{')
                json_end = content.rfind('}') + 1

                if json_start != -1 and json_end > json_start:
                    json_str = content[json_start:json_end]
                    trip_data = json.loads(json_str)
                    logger.info(
                        f"[PlanGen] LLM原始返回 items={len(trip_data.get('items', []))}, "
                        f"durations={[it.get('duration') for it in trip_data.get('items', [])]}, "
                        f"types={[it.get('placeType') for it in trip_data.get('items', [])]}"
                    )
                    trip_data["destination"] = destination
                    # 确保有travelers字段（兼容性）
                    if "travelers" not in trip_data:
                        trip_data["travelers"] = ["本人"]

                    trip_data = self._apply_placeholders(trip_data)
                    trip_data = self._apply_poi_hints(trip_data, query)
                    trip_data = self._adjust_plan_durations(trip_data, intent, query)
                    logger.info(f"[PlanGen] after _adjust_plan_durations: items={len(trip_data.get('items', []))}, durations={[it.get('duration') for it in trip_data.get('items', [])]}")
                    trip_data = self._adjust_plan_times(trip_data, intent, query)
                    logger.info(f"[PlanGen] after _adjust_plan_times: items={len(trip_data.get('items', []))}")

                    # Phase 56: 记录成功的AI调用
                    _plan_latency = int((time.time() - _plan_start) * 1000)
                    _log_ai_call(
                        call_type="trip_generation",
                        model_name="qwen-turbo",
                        input_summary=query[:200] if query else destination,
                        success=True,
                        latency_ms=_plan_latency,
                        user_id=user_id,
                        output_summary=f"title={trip_data.get('title')}, items={len(trip_data.get('items', []))}",
                    )

                    return trip_data
                else:
                    raise ValueError("未找到JSON数据")
            else:
                raise Exception(f"API调用失败: {response.message}")

        except Exception as e:
            # Phase 56: 记录失败的AI调用
            _plan_latency = int((time.time() - _plan_start) * 1000)
            _log_ai_call(
                call_type="trip_generation",
                model_name="qwen-turbo",
                input_summary=query[:200] if query else destination,
                success=False,
                latency_ms=_plan_latency,
                user_id=user_id,
                error_message=str(e),
            )
            print(f"生成运动计划失败: {str(e)}")
            # 返回默认运动计划
            return self._get_default_exercise_plan(
                intent,
                calories_target,
                user_weight_kg=w_kg,
                calories_intake=calories_intake,
            )

    def _fix_date_and_days(self, intent: dict) -> dict:
        """修复日期和天数，处理周末、多天等情况"""
        from datetime import datetime, timedelta

        today = datetime.now().date()
        start_date_str = intent.get("startDate")
        end_date_str = intent.get("endDate")
        days = intent.get("days", 1)

        # 如果模型抄了固定示例日期（如 2026-01-27），或缺失，则用今天纠正
        try:
            if (not start_date_str) or (start_date_str.strip() in {"2026-01-27", "1970-01-01"}):
                intent["startDate"] = today.strftime("%Y-%m-%d")
                start_date_str = intent["startDate"]
                if not end_date_str:
                    intent["endDate"] = start_date_str
                    end_date_str = start_date_str
        except Exception:
            intent["startDate"] = today.strftime("%Y-%m-%d")
            start_date_str = intent["startDate"]
            if not end_date_str:
                intent["endDate"] = start_date_str
                end_date_str = start_date_str

        # 如果startDate和endDate都存在，计算实际天数
        if start_date_str and end_date_str:
            try:
                start_date = datetime.strptime(start_date_str, "%Y-%m-%d").date()
                end_date = datetime.strptime(end_date_str, "%Y-%m-%d").date()
                actual_days = (end_date - start_date).days + 1
                if actual_days > 0:
                    intent["days"] = actual_days
            except:
                pass

        # 如果只有startDate，根据days计算endDate
        if start_date_str and not end_date_str:
            try:
                start_date = datetime.strptime(start_date_str, "%Y-%m-%d").date()
                end_date = start_date + timedelta(days=days - 1)
                intent["endDate"] = end_date.strftime("%Y-%m-%d")
            except:
                if not end_date_str:
                    intent["endDate"] = start_date_str

        # 如果只有days，计算endDate
        if start_date_str and days > 1:
            try:
                start_date = datetime.strptime(start_date_str, "%Y-%m-%d").date()
                end_date = start_date + timedelta(days=days - 1)
                intent["endDate"] = end_date.strftime("%Y-%m-%d")
            except:
                pass

        return intent

    def _ensure_location_diversity(self, trip_data: dict) -> dict:
        """确保多个运动节点使用不同的地点，增加地点多样性"""
        if "items" not in trip_data or len(trip_data["items"]) <= 1:
            return trip_data

        items = trip_data["items"]
        used_places = set()
        place_variations = [
            "中央公园", "世纪公园", "奥林匹克公园", "滨江健身步道", "社区健身广场",
            "体育中心", "健身步道", "森林公园", "文化公园", "运动公园",
            "健身中心", "体育场", "运动场", "健身广场", "健康步道"
        ]

        for i, item in enumerate(items):
            place_name = item.get("placeName", "")
            place_type = item.get("placeType", "walking")

            # 清洗不合理/虚构名称
            place_name = self._sanitize_place_name(place_name)
            item["placeName"] = place_name

            # 如果地点名称已使用，生成一个新的
            if place_name in used_places:
                # 根据运动类型选择合适的地点
                if place_type == "walking":
                    new_places = ["健身步道", "公园", "社区广场", "健康步道"]
                elif place_type == "running":
                    new_places = ["跑步道", "健身步道", "运动场", "体育场"]
                elif place_type == "cycling":
                    new_places = ["骑行道", "自行车道", "绿道", "健身步道"]
                elif place_type == "park":
                    new_places = ["公园", "森林公园", "文化公园", "运动公园"]
                elif place_type == "gym":
                    new_places = ["健身房", "健身中心", "体育中心", "运动中心"]
                else:
                    new_places = place_variations

                # 选择一个未使用的地点
                for new_place in new_places:
                    if new_place not in used_places:
                        # 如果有城市前缀，保留城市前缀
                        if place_name and any(city in place_name for city in ["北京", "上海", "广州", "深圳", "杭州", "成都"]):
                            city_prefix = ""
                            for city in ["北京", "上海", "广州", "深圳", "杭州", "成都"]:
                                if city in place_name:
                                    city_prefix = city
                                    break
                            cleaned_new = self._sanitize_place_name(f"{city_prefix}{new_place}") if city_prefix else self._sanitize_place_name(new_place)
                            item["placeName"] = cleaned_new
                        else:
                            item["placeName"] = self._sanitize_place_name(new_place)
                        used_places.add(item["placeName"])
                        break
            else:
                used_places.add(place_name)

        return trip_data

    def _adjust_plan_durations(self, trip_data: dict, intent: dict, query: str) -> dict:
        """根据query/intent动态修正节点时长。

        规则：
        1) 优先使用 intent.duration_minutes（由query提取而来）
        2) 若query明确出现“XX分钟”，作为兜底
        3) 多节点按权重分配总时长，保证每个节点>=10分钟
        """
        items = trip_data.get("items") or []
        if not items:
            return trip_data

        if self._query_has_per_activity_durations(query):
            for item in items:
                d = item.get("duration")
                if not isinstance(d, int) or d <= 0:
                    item["duration"] = 20
            return trip_data

        total_minutes = intent.get("duration_minutes")
        if not isinstance(total_minutes, int) or total_minutes <= 0:
            total_minutes = self._parse_total_duration_from_query(query)

        if not isinstance(total_minutes, int) or total_minutes <= 0:
            for item in items:
                d = item.get("duration")
                if not isinstance(d, int) or d <= 0:
                    item["duration"] = 20
            return trip_data

        n = len(items)
        if n == 1:
            items[0]["duration"] = max(10, total_minutes)
            return trip_data

        raw_durations = []
        for item in items:
            d = item.get("duration")
            raw_durations.append(d if isinstance(d, int) and d > 0 else 0)

        sum_raw = sum(raw_durations)
        if sum_raw <= 0:
            # 均分并保证最后一个吸收余数
            base = max(10, total_minutes // n)
            assigned = [base] * n
            diff = total_minutes - sum(assigned)
            assigned[-1] = max(10, assigned[-1] + diff)
        else:
            assigned = []
            allocated = 0
            for i, d in enumerate(raw_durations):
                if i == n - 1:
                    val = max(10, total_minutes - allocated)
                else:
                    ratio_val = round(total_minutes * (d / sum_raw))
                    val = max(10, int(ratio_val))
                    allocated += val
                assigned.append(val)
            # 若因最小值约束超出总时长，做一次压缩（不低于10）
            over = sum(assigned) - total_minutes
            i = n - 1
            while over > 0 and i >= 0:
                reducible = max(0, assigned[i] - 10)
                dec = min(reducible, over)
                assigned[i] -= dec
                over -= dec
                i -= 1

        for item, d in zip(items, assigned):
            item["duration"] = d
        return trip_data

    @staticmethod
    def _query_has_per_activity_durations(query: str) -> bool:
        """判断 query 是否为每个活动分别指定了时长（>=2 段独立时长描述）。"""
        if not query:
            return False
        pattern = r"\d+(?:\.\d+)?\s*(?:分钟|min(?:ute)?s?|小时|个小时|h(?:our)?s?)"
        matches = re.findall(pattern, query, re.IGNORECASE)
        return len(matches) >= 2

    def _adjust_plan_times(self, trip_data: dict, intent: dict, query: str) -> dict:
        """根据提示词、日期与节点时长动态排程startTime，避免多个节点同一时间。"""
        try:
            from datetime import datetime, timedelta, time
        except Exception:
            return trip_data

        # 简单解析提示词
        q = (query or "").strip()
        def _hint_from_query(q: str) -> str | None:
            if not q:
                return None
            if any(k in q for k in ["早餐", "早饭", "早上", "上午"]):
                return "breakfast"
            if any(k in q for k in ["午餐", "午饭", "中午"]):
                return "lunch"
            if any(k in q for k in ["晚餐", "晚饭", "傍晚", "晚上", "夜间"]):
                return "dinner"
            if "下午" in q:
                return "afternoon"
            return None

        hint = _hint_from_query(q)
        start_date_str = trip_data.get("startDate") or intent.get("startDate")
        today = datetime.now().date()
        try:
            start_date = datetime.strptime(start_date_str, "%Y-%m-%d").date() if start_date_str else today
        except Exception:
            start_date = today

        def _day_base_time(day_index: int) -> time:
            if hint == "breakfast":
                return time(8, 0)
            if hint == "lunch":
                return time(12, 30)
            if hint == "dinner":
                return time(19, 0)
            if hint == "afternoon":
                return time(16, 0)
            # 默认：首日今天则从当前+30分钟开始，否则 19:00
            if day_index == 1 and start_date == today:
                now_plus = datetime.now() + timedelta(minutes=30)
                return time(now_plus.hour, now_plus.minute)
            return time(19, 0)

        items = trip_data.get("items") or []
        if not items:
            return trip_data

        # 按day分组，组内按原顺序排程
        day_buckets: Dict[int, List[dict]] = {}
        for item in items:
            di = item.get("dayIndex")
            if isinstance(di, int):
                day_index = di
            elif isinstance(di, str) and di.isdigit():
                day_index = int(di)
            else:
                day_index = 1
            day_buckets.setdefault(day_index, []).append(item)

        min_dt = datetime.combine(today, time(6, 30))
        max_dt = datetime.combine(today, time(22, 30))

        for day_index, day_items in day_buckets.items():
            cursor = datetime.combine(today, _day_base_time(day_index))
            if cursor < min_dt:
                cursor = min_dt
            if cursor > max_dt:
                cursor = max_dt

            for idx, item in enumerate(day_items):
                item["startTime"] = f"{cursor.hour:02d}:{cursor.minute:02d}"
                duration = item.get("duration")
                if not isinstance(duration, int) or duration <= 0:
                    duration = 20
                # 节点间留10分钟换场缓冲，防止同一时间
                cursor = cursor + timedelta(minutes=duration + 10 + (idx % 2) * 5)
                if cursor > max_dt:
                    cursor = max_dt

        return trip_data

    def _ensure_specific_locations(self, trip_data: dict, user_location: dict = None, city_prefix: Optional[str] = None) -> dict:
        """确保destination和placeName都是具体的地点名称，而不是模糊描述"""
        # 模糊描述的常见模式
        vague_patterns = ["附近", "当前位置附近", "附近公园", "附近步道", "附近健身房", "小区周边"]

        destination = trip_data.get("destination", "")
        # 如果destination包含"附近"等模糊词汇，移除它们
        if "附近" in destination:
            destination = destination.replace("附近", "").strip()
            if not destination:
                destination = "运动场所"
            trip_data["destination"] = destination
        elif destination in vague_patterns or not destination:
            if user_location:
                trip_data["destination"] = "运动场所"
            else:
                trip_data["destination"] = "运动场所"

        # 城市前缀规范
        if city_prefix:
            trip_data["destination"] = self._sanitize_place_name(trip_data["destination"], city_prefix=city_prefix)

        # 处理items中的placeName
        if "items" in trip_data:
            for item in trip_data["items"]:
                place_name = item.get("placeName", "")
                # 如果placeName包含"附近"等模糊词汇，移除它们
                if "附近" in place_name:
                    place_name = place_name.replace("附近", "").strip()
                    if not place_name:
                        # 根据placeType生成一个具体名称
                        place_type = item.get("placeType", "walking")
                        type_name_map = {
                            "walking": "健身步道",
                            "running": "跑步道",
                            "cycling": "骑行道",
                            "park": "中央公园",
                            "gym": "健身房",
                            "indoor": "室内运动场",
                            "outdoor": "户外运动场"
                        }
                        place_name = type_name_map.get(place_type, "运动场所")
                    item["placeName"] = self._sanitize_place_name(place_name, city_prefix=city_prefix)
                elif place_name in vague_patterns or not place_name:
                    if destination and destination not in vague_patterns and "附近" not in destination:
                        item["placeName"] = self._sanitize_place_name(destination, city_prefix=city_prefix)
                    else:
                        # 根据placeType生成一个具体名称
                        place_type = item.get("placeType", "walking")
                        type_name_map = {
                            "walking": "健身步道",
                            "running": "跑步道",
                            "cycling": "骑行道",
                            "park": "中央公园",
                            "gym": "健身房",
                            "indoor": "室内运动场",
                            "outdoor": "户外运动场"
                        }
                        item["placeName"] = self._sanitize_place_name(type_name_map.get(place_type, "运动场所"), city_prefix=city_prefix)
                else:
                    item["placeName"] = self._sanitize_place_name(place_name, city_prefix=city_prefix)

        return trip_data

    def _sanitize_place_name(self, name: str, city_prefix: Optional[str] = None) -> str:
        """清洗地点名称，避免模糊/虚构词，规范城市前缀"""
        if not name:
            return "运动场所"
        name = name.strip()
        # 过滤常见虚构/模糊词
        forbidden_tokens = ["附近", "示例", "测试", "随机", "XX", "虚构", "虚空", "unknown", "N/A", "位置"]
        for tok in forbidden_tokens:
            name = name.replace(tok, "").strip()
        if not name:
            name = "运动场所"

        # 如果提供城市前缀且名称未包含城市，添加前缀
        if city_prefix and city_prefix not in name:
            name = f"{city_prefix}{name}"

        # 限制长度，避免过长
        if len(name) > 30:
            name = name[:30]
        return name

    def _extract_explicit_place_from_query(self, query: str) -> Optional[Dict[str, str]]:
        """从查询文本中提取显式地点/地址（简单启发式）"""
        if not query:
            return None
        query = query.strip()
        # 识别常见城市后缀/行政区关键词
        admin_keywords = ["省", "市", "区", "县", "镇", "街道"]
        place_keywords = [
            "公园", "步道", "健身房", "体育中心", "运动中心", "健身广场",
            "跑步道", "骑行道", "自行车道", "绿道", "体育场", "运动场", "健身步道"
        ]
        detected_city = None
        # 尝试匹配显式城市（如 北京市/上海市/杭州）
        for kw in ["北京", "上海", "广州", "深圳", "杭州", "成都", "武汉", "西安", "南京", "重庆", "天津", "苏州", "长沙", "郑州", "东莞", "青岛", "沈阳", "宁波", "昆明", "大连"]:
            if kw in query:
                detected_city = kw
                break
        # 查找包含地点后缀的片段
        best = None
        for pk in place_keywords:
            idx = query.find(pk)
            if idx != -1:
                # 取前后窗口作为地点名称（避免过长）
                start = max(0, idx - 8)
                end = min(len(query), idx + len(pk))
                candidate = query[start:end].strip()
                # 清理语气词
                candidate = candidate.replace("去", "").replace("在", "").replace("到", "").replace("吧", "").strip()
                if candidate:
                    best = candidate
                    break
        if best or detected_city:
            return {"city": detected_city, "placeName": best or ""}
        return None

    def _normalize_plan_locations(self, trip_data: dict, city_prefix: Optional[str] = None) -> dict:
        """规范与去重 items 中的地点名称，避免重复与不合理名称"""
        if "items" not in trip_data:
            return trip_data
        seen = set()
        for item in trip_data["items"]:
            name = item.get("placeName", "")
            cleaned = self._sanitize_place_name(name, city_prefix=city_prefix)
            # 保证唯一性：如重复，尝试添加类型后缀
            if cleaned in seen:
                place_type = item.get("placeType", "")
                alt = self._sanitize_place_name(f"{cleaned}-{place_type}" if place_type else f"{cleaned}-A", city_prefix=None)
                cleaned = alt if alt not in seen else f"{cleaned}-B"
            item["placeName"] = cleaned
            seen.add(cleaned)
        return trip_data

    def _apply_placeholders(self, trip_data: dict) -> dict:
        """用占位名称替换LLM生成的地点，避免幻觉影响POI匹配。"""
        items = trip_data.get("items") or []
        for item in items:
            place_type = (item.get("placeType") or "walking").lower()
            item["placeName"] = self._placeholder_place_name(place_type)
        return trip_data

    def _placeholder_place_name(self, place_type: str) -> str:
        mapping = {
            "walking": "健身步道",
            "running": "跑步道",
            "cycling": "骑行道",
            "jogging": "慢跑道",
            "park": "公园",
            "gym": "健身房",
            "indoor": "室内运动场",
            "outdoor": "户外运动场",
            "swimming": "游泳馆",
            "hiking": "登山步道",
            "yoga": "瑜伽馆",
        }
        return mapping.get(place_type, "运动场所")

    def _apply_poi_hints(self, trip_data: dict, query: str) -> dict:
        """为每个节点补充POI检索提示，提升匹配准确度与多样性。"""
        items = trip_data.get("items") or []
        for item in items:
            place_type = (item.get("placeType") or "walking").lower()
            hints = self._poi_hints_for_type(place_type, query)
            item["poi_keywords"] = hints["keywords"]
            item["poi_types"] = hints["poi_types"]
        return trip_data

    def _poi_hints_for_type(self, place_type: str, query: str) -> Dict[str, Any]:
        keyword_map = {
            "walking": ["公园", "步道", "广场", "绿道"],
            "running": ["跑步道", "体育场", "田径场"],
            "cycling": ["骑行道", "绿道", "自行车"],
            "jogging": ["跑步道", "公园", "体育场"],
            "park": ["公园", "森林公园"],
            "gym": ["健身房", "健身中心", "体育馆"],
            "indoor": ["体育馆", "健身房", "羽毛球馆", "游泳馆"],
            "outdoor": ["公园", "广场", "步道"],
            "swimming": ["游泳馆", "游泳池"],
            "hiking": ["登山", "步道", "森林公园"],
            "yoga": ["瑜伽", "健身中心"],
        }
        poi_type_map = {
            "walking": "110100|110101|110105",
            "running": "080101|110100|110101|080100",
            "cycling": "110100|110101",
            "park": "110100|110101|110105",
            "gym": "080100|080101|080108|080111|080104",
            "indoor": "080111|080101|080103|080104|080112",
            "outdoor": "110100|110101|110105|080108",
            "jogging": "110100|110101|110105",
            "hiking": "110101|110200|190203|190206",
            "swimming": "080110",
            "yoga": "080108|080111",
        }
        return {
            "keywords": keyword_map.get(place_type, ["公园", "步道", "广场"]),
            "poi_types": poi_type_map.get(place_type),
        }

    def _enrich_plan_with_poi(self, trip_data: dict, user_location: Optional[dict]) -> dict:
        """用高德POI真实地点替换LLM生成的placeName，确保地点真实可标注。"""
        if not user_location:
            return trip_data
        lat = user_location.get("latitude")
        lng = user_location.get("longitude")
        if lat is None or lng is None:
            return trip_data

        try:
            from app.services.poi_service import get_poi_service
            poi_svc = get_poi_service()
            if not poi_svc.available:
                logger.info("POI服务不可用（AMAP_KEY未设置），跳过地点增强")
                return trip_data

            items = trip_data.get("items", [])
            if not items:
                return trip_data

            print(f"[PlanGen] before POI enrich: items={len(items)}")
            enriched_items = poi_svc.search_diverse_for_plan(lat, lng, items, radius=5000)
            print(f"[PlanGen] after POI enrich: items={len(enriched_items)}")
            trip_data["items"] = enriched_items
        except Exception as e:
            logger.warning(f"POI地点增强失败，保留原始数据: {e}")

        return trip_data

    def _get_default_exercise_plan(
        self,
        intent: dict,
        calories_target: int = 200,
        user_weight_kg: float = 70.0,
        calories_intake: float = 0.0,
    ) -> dict:
        """返回默认运动计划（当AI调用失败时）"""
        destination = intent.get("destination", "附近")
        start_date = intent.get("startDate")
        end_date = intent.get("endDate")
        from datetime import datetime
        if not start_date:
            start_date = datetime.now().date().strftime("%Y-%m-%d")
        if not end_date:
            end_date = start_date

        # 根据目标卡路里生成运动计划
        # 散步：约5 kcal/分钟，慢跑：约10 kcal/分钟
        items = []
        remaining_calories = calories_target

        if remaining_calories >= 150:
            # 慢跑20分钟，消耗约200卡路里
            items.append({
                "dayIndex": 1,
                "startTime": "19:30",
                "placeName": "健身步道",
                "placeType": "running",
                "duration": 20,
                "cost": min(remaining_calories, 200),
                "notes": "餐后慢跑，注意控制强度"
            })
            remaining_calories -= 200

        if remaining_calories > 0:
            # 散步补充剩余卡路里
            walk_duration = max(10, int(remaining_calories / 5))
            items.append({
                "dayIndex": 1,
                "startTime": "20:00",
                "placeName": "社区公园",
                "placeType": "walking",
                "duration": walk_duration,
                "cost": remaining_calories,
                "notes": "餐后散步"
            })

        final_items = items if items else [
            {
                "dayIndex": 1,
                "startTime": "19:00",
                "placeName": "附近公园",
                "placeType": "walking",
                "duration": 30,
                "cost": calories_target,
                "notes": "餐后散步",
            }
        ]
        total_min = sum(int(x.get("duration") or 0) for x in final_items)
        w = float(user_weight_kg) if user_weight_kg and user_weight_kg > 0 else 70.0
        intake_line = (
            f"今日已记录摄入约 {calories_intake:.0f} kcal；"
            if calories_intake and calories_intake > 0
            else "今日尚无已记录摄入数据；"
        )
        expl = (
            f"当前 AI 服务暂不可用，已为您生成一份保守的默认运动方案（热量估算按档案体重 {w:.1f} kg）。"
            f"{intake_line}本方案目标约再消耗 {calories_target} kcal，"
            f"区域为「{destination}」，日期 {start_date} 至 {end_date}。\n\n"
            f"方案共 {len(final_items)} 段、合计约 {total_min} 分钟，以低冲击有氧为主，避免餐后立刻高强度。\n\n"
            "执行建议：每段前轻松步行 3～5 分钟热身，结束后做下肢与腰背拉伸；注意补水与路面安全。"
            "若您有慢性病或关节不适，请遵医嘱降低强度或改室内低冲击项目。"
        )
        bullets = [
            f"默认方案总目标约 {calories_target} kcal、约 {total_min} 分钟，适合作为后备计划。",
            "优先完成列表中较低强度段落，再视体力决定是否加量。",
            "详情页可为已匹配坐标的节点打开高德步行导航；无坐标时请到达区域后自行选择安全路线。",
            "天气恶劣时请在同页使用 Plan B 获取室内替代与场馆建议。",
        ]
        for i, it in enumerate(final_items[:5], start=1):
            bullets.append(
                f"节点{i}：{it.get('placeName')}（{it.get('placeType')}）约 {it.get('duration')} 分钟。"
            )
        return {
            "title": f"餐后运动计划（消耗{calories_target}卡路里）",
            "destination": destination,
            "startDate": start_date,
            "endDate": end_date,
            "travelers": ["本人"],
            "aiExplanation": expl,
            "aiAdviceBullets": bullets[:10],
            "items": final_items,
        }


_trip_ai_service_instance = None


def get_trip_ai_service() -> TripAIService:
    global _trip_ai_service_instance
    if _trip_ai_service_instance is None:
        _trip_ai_service_instance = TripAIService()
    return _trip_ai_service_instance
