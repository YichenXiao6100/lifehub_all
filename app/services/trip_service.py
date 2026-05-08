"""
Trip API application services.
"""
from datetime import datetime, date, time
from collections import Counter
from typing import List, Dict, Any, Tuple, Optional
import os
import math
import logging
import json
from pathlib import Path

from fastapi import HTTPException, status
from fastapi.responses import FileResponse
from sqlalchemy.orm import Session
import requests

from app.crud import (
    diet_record_crud,
    trip_item_crud,
    trip_plan_crud,
    user_crud,
)
from app.db_models.trip_plan import TripPlan
from app.db_models.trip_item import TripItem
from app.models.trip import (
    GenerateTripRequest,
    GenerateTripResponse,
    TripData,
    TripItemData,
    PlaceInfo,
    TripListResponse,
    TripSummary,
    TripDetailResponse,
    GenerateRoutesRequest,
    GenerateRoutesResponse,
    RoutesResponseData,
    ParetoRoute,
    RouteWaypoint,
    NavigationStep,
    PlanBResponse,
    PlanBData,
    PlanBAlternative,
    WeatherAssessment,
    OfflinePackageRequest,
    OfflinePackageResponse,
    OfflinePackageData,
    TileBounds,
)
from app.services.trip_ai_service import get_trip_ai_service
from app.services.chat_service import get_chat_service
from app.services.mets_service import get_mets_service
from app.services.weather_service import get_weather_service
from app.services.poi_service import POIService, POIResult
from app.services.offline_package_service import OfflinePackageService
from app.services.agent_orchestrator.trip_agent_orchestrator import TripAgentOrchestrator

logger = logging.getLogger(__name__)
ROUTE_DEBUG_LOG_PATH = Path(__file__).resolve().parents[2] / "route_debug.log"

ai_service = get_trip_ai_service()
chat_service = get_chat_service()


def _route_debug(message: str, level: str = "info") -> None:
    """同时写标准 logger 和 route_debug.log，避免日志配置导致看不到输出。"""
    log_method = getattr(logger, level, logger.info)
    try:
        log_method(message)
    except Exception:
        pass

    try:
        ROUTE_DEBUG_LOG_PATH.parent.mkdir(parents=True, exist_ok=True)
        timestamp = datetime.now().strftime("%Y-%m-%d %H:%M:%S")
        with ROUTE_DEBUG_LOG_PATH.open("a", encoding="utf-8") as f:
            f.write(f"{timestamp} [{level.upper()}] {message}\n")
    except Exception:
        pass

mets_service = get_mets_service()
weather_service = get_weather_service()
offline_package_service = OfflinePackageService()

AMAP_WALKING_API = "https://restapi.amap.com/v3/direction/walking"
TRIP_AGENT_ENABLED_ENV = "TRIP_AGENT_ENABLED"


def _env_flag_enabled(env_name: str) -> bool:
    value = os.getenv(env_name, "0")
    return value.lower() in {"1", "true", "yes", "on"}


def _tool_get_user_context(db: Session, request: GenerateTripRequest) -> Dict[str, Any]:
    print(f"[Agent工具] 正在执行【读取用户上下文】(userId={request.userId})")
    user = user_crud.get_user_by_id(db, request.userId)
    if not user:
        raise HTTPException(status_code=404, detail=f"用户不存在，userId: {request.userId}")

    if not request.preferences:
        preferences = {
            "healthGoal": user.health_goal,
            "allergens": user.allergens,
        }
    else:
        preferences = {
            "healthGoal": request.preferences.healthGoal,
            "allergens": request.preferences.allergens or [],
        }

    user_weight = user.weight if user.weight else mets_service.DEFAULT_WEIGHT_KG

    user_location = None
    if request.latitude is not None and request.longitude is not None:
        user_location = {"latitude": request.latitude, "longitude": request.longitude}

    result = {
        "preferences": preferences,
        "user_weight": user_weight,
        "user_location": user_location,
    }
    print(f"[Agent工具] 【读取用户上下文】完成 健康目标={preferences.get('healthGoal')} 体重={user_weight}kg")
    return result


def _tool_get_today_intake(db: Session, user_id: int) -> float:
    print(f"[Agent工具] 正在执行【读取今日摄入热量】(userId={user_id})")
    today = date.today()
    today_records = diet_record_crud.get_diet_records_by_user_and_date(db, user_id, today)
    total = float(sum(record.calories for record in today_records))
    print(f"[Agent工具] 【读取今日摄入热量】完成 总摄入={total:.0f}kcal 记录数={len(today_records)}")
    return total


def _tool_generate_trip_data(
    query: str,
    preferences: Dict[str, Any],
    calories_intake: float,
    user_location: Optional[Dict[str, float]],
    user_id: Optional[int] = None,
    user_weight_kg: Optional[float] = None,
) -> Dict[str, Any]:
    w = float(user_weight_kg) if user_weight_kg and user_weight_kg > 0 else mets_service.DEFAULT_WEIGHT_KG
    print(f"[Agent工具] 正在执行【AI生成行程数据】 query='{query}' 已摄入={calories_intake:.0f}kcal 体重={w:.1f}kg")
    result = ai_service.generate_trip(
        query=query,
        preferences=preferences,
        calories_intake=calories_intake,
        user_location=user_location,
        user_id=user_id,
        user_weight_kg=w,
    )
    _enrich_generated_trip_narrative(
        result,
        preferences=preferences,
        calories_intake=calories_intake,
        user_location=user_location,
        user_weight_kg=w,
    )
    items_count = len(result.get("items", []))
    print(f"[Agent工具] 【AI生成行程数据】完成 生成行程项{items_count}个 标题='{result.get('title')}'")
    return result


def _tool_persist_trip(
    db: Session,
    request: GenerateTripRequest,
    trip_data: Dict[str, Any],
    user_weight: float,
    user_location: Optional[Dict[str, float]],
) -> GenerateTripResponse:
    print(f"[Agent工具] 正在执行【落库保存行程】 title='{trip_data.get('title')}' items={len(trip_data.get('items', []))}")
    start_date = datetime.strptime(trip_data["startDate"], "%Y-%m-%d").date()
    end_date = datetime.strptime(trip_data["endDate"], "%Y-%m-%d").date()

    bullets_raw = trip_data.get("aiAdviceBullets") or trip_data.get("ai_advice_bullets")
    bullets_norm: Optional[List[str]] = None
    if isinstance(bullets_raw, list):
        bullets_norm = [str(x).strip() for x in bullets_raw if str(x).strip()]

    trip_plan = TripPlan(
        user_id=request.userId,
        title=trip_data.get("title", "行程计划"),
        destination=trip_data.get("destination"),
        latitude=user_location.get("latitude") if user_location else None,
        longitude=user_location.get("longitude") if user_location else None,
        start_date=start_date,
        end_date=end_date,
        travelers=trip_data.get("travelers", ["本人"]),
        status="planning",
        ai_explanation=trip_data.get("aiExplanation"),
        ai_advice_bullets=bullets_norm or None,
    )

    trip_plan = trip_plan_crud.create_trip_plan(db, trip_plan)

    items = trip_data.get("items", [])
    for index, item_data in enumerate(items):
        start_time_obj = None
        if item_data.get("startTime"):
            try:
                time_parts = item_data["startTime"].split(":")
                start_time_obj = time(int(time_parts[0]), int(time_parts[1]))
            except Exception:
                pass

        exercise_type = item_data.get("placeType") or "walking"
        duration_minutes = item_data.get("duration") or 0

        calories_burned = mets_service.calculate_calories(
            exercise_type=exercise_type,
            weight_kg=user_weight,
            duration_minutes=duration_minutes,
        )

        mets_value = mets_service.get_mets_value(exercise_type)
        original_notes = item_data.get("notes") or ""
        mets_note = f"[METs={mets_value}, 体重={user_weight}kg, 时长={duration_minutes}分钟]"
        enhanced_notes = f"{original_notes} {mets_note}" if original_notes else mets_note

        place_data = item_data.get("place")
        item_lat = None
        item_lng = None
        item_address = None
        item_poi_id = None
        if isinstance(place_data, dict):
            item_lat = place_data.get("latitude")
            item_lng = place_data.get("longitude")
            item_address = place_data.get("address")
            item_poi_id = place_data.get("poi_id") or place_data.get("poiId")

        trip_item = TripItem(
            trip_id=trip_plan.id,
            day_index=item_data.get("dayIndex", 1),
            start_time=start_time_obj,
            place_name=item_data.get("placeName", ""),
            place_type=item_data.get("placeType"),
            duration=item_data.get("duration"),
            cost=calories_burned,
            latitude=item_lat,
            longitude=item_lng,
            place_address=item_address,
            poi_id=item_poi_id,
            notes=enhanced_notes,
            sort_order=index,
        )
        trip_item_crud.create_trip_item(db, trip_item)

    trip_plan = trip_plan_crud.save_trip_plan(db, trip_plan)
    trip_items = trip_item_crud.get_trip_items_by_trip_id_simple(db, trip_plan.id)
    trip_response = _trip_plan_to_data(trip_plan, trip_items, user_weight)
    _save_trip_assistant_message(db, request, trip_plan, trip_response, "legacy")
    print(f"[Agent工具] 【落库保存行程】完成 tripId={trip_plan.id} items={len(trip_items)}")
    return GenerateTripResponse(code=200, message="运动计划生成成功", data=trip_response)


def _save_trip_assistant_message(
    db: Session,
    request: GenerateTripRequest,
    trip_plan: TripPlan,
    trip_response: TripData,
    flow_type: str,
) -> None:
    session_id = getattr(request, "sessionId", None)
    if not session_id:
        return

    trace_json = trip_response.agentTrace if trip_response and trip_response.agentTrace else None
    assistant_content = f"已生成计划：{trip_response.title}，点击下方可查看详情。"
    try:
        chat_service.save_assistant_message(
            db=db,
            session_id=session_id,
            user_id=request.userId,
            content=assistant_content,
            trip_id=trip_plan.id,
            flow_type=flow_type,
            trace_json=trace_json,
        )
    except Exception as e:
        logger.warning("保存AI回复到会话失败 session_id=%s err=%s", session_id, e)


def _generate_trip_legacy(db: Session, request: GenerateTripRequest) -> GenerateTripResponse:
    print("[Legacy流程] 使用legacy方式生成行程")
    context = _tool_get_user_context(db, request)
    total_calories_intake = _tool_get_today_intake(db, request.userId)
    trip_data = _tool_generate_trip_data(
        query=request.query,
        preferences=context["preferences"],
        calories_intake=total_calories_intake,
        user_location=context["user_location"],
        user_id=request.userId,
        user_weight_kg=context.get("user_weight"),
    )
    response = _tool_persist_trip(
        db=db,
        request=request,
        trip_data=trip_data,
        user_weight=context["user_weight"],
        user_location=context["user_location"],
    )
    response.flowType = "legacy"
    print("[Legacy流程] legacy流程完成")
    return response


def generate_trip(db: Session, request: GenerateTripRequest) -> GenerateTripResponse:
    try:
        if not _env_flag_enabled(TRIP_AGENT_ENABLED_ENV):
            response = _generate_trip_legacy(db, request)
            return response

        orchestrator = TripAgentOrchestrator(route_debug=_route_debug)
        response = orchestrator.run(
            db=db,
            request=request,
            tool_get_user_context=_tool_get_user_context,
            tool_get_today_intake=_tool_get_today_intake,
            tool_generate_trip_data=_tool_generate_trip_data,
            tool_persist_trip=_tool_persist_trip,
            legacy_fallback=lambda: _generate_trip_legacy(db, request),
        )
        return response

    except ValueError as e:
        db.rollback()
        raise HTTPException(status_code=400, detail=f"请求参数错误: {str(e)}")
    except Exception as e:
        db.rollback()
        raise HTTPException(status_code=500, detail=f"生成运动计划失败: {str(e)}")


def _trip_plan_to_summary(trip_plan: TripPlan, item_count: int = 0) -> TripSummary:
    return TripSummary(
        tripId=trip_plan.id,
        title=trip_plan.title,
        destination=trip_plan.destination,
        startDate=trip_plan.start_date.strftime("%Y-%m-%d"),
        endDate=trip_plan.end_date.strftime("%Y-%m-%d"),
        status=trip_plan.status,
        itemCount=item_count,
    )


def _trip_plan_to_data(
    trip_plan: TripPlan,
    trip_items: List[TripItem],
    user_weight: float = 70.0,
    today_intake_kcal: Optional[float] = None,
) -> TripData:
    items_data = []
    for item in trip_items:
        start_time_str = item.start_time.strftime("%H:%M") if item.start_time else None

        exercise_type = item.place_type or "walking"
        mets_value = mets_service.get_mets_value(exercise_type)
        duration_hours = (item.duration or 0) / 60.0
        calculation_basis = (
            f"METs={mets_value} × {user_weight}kg × {duration_hours:.2f}h"
        )

        place_info = None
        if item.latitude is not None and item.longitude is not None:
            lat_f = float(item.latitude)
            lng_f = float(item.longitude)
            place_info = PlaceInfo(
                poiId=item.poi_id,
                name=item.place_name,
                address=item.place_address,
                latitude=lat_f,
                longitude=lng_f,
                navigationUri=_gaode_walk_navigation_uri(lat_f, lng_f, item.place_name),
                markerUri=_gaode_marker_uri(lat_f, lng_f, item.place_name),
            )

        items_data.append(
            TripItemData(
                dayIndex=item.day_index,
                startTime=start_time_str,
                placeName=item.place_name,
                placeType=item.place_type,
                duration=item.duration,
                cost=item.cost,
                notes=item.notes,
                metsValue=mets_value,
                calculationBasis=calculation_basis,
                place=place_info,
            )
        )

    advice_bullets: Optional[List[str]] = None
    raw_bullets = trip_plan.ai_advice_bullets
    if isinstance(raw_bullets, list) and raw_bullets:
        advice_bullets = [str(b).strip() for b in raw_bullets if str(b).strip()]
    elif trip_items:
        advice_bullets = _derive_trip_advice_bullets_from_db_items(
            trip_items, trip_plan, user_weight, today_intake_kcal=today_intake_kcal
        )

    raw_expl = trip_plan.ai_explanation or ""
    clean_expl = _strip_duplicate_execution_blocks_from_explanation(raw_expl)

    return TripData(
        tripId=trip_plan.id,
        title=trip_plan.title,
        destination=trip_plan.destination,
        startDate=trip_plan.start_date.strftime("%Y-%m-%d"),
        endDate=trip_plan.end_date.strftime("%Y-%m-%d"),
        items=items_data,
        aiExplanation=clean_expl,
        aiAdviceBullets=advice_bullets,
    )


def get_trip_list(db: Session, user_id: int) -> TripListResponse:
    try:
        trip_plans = trip_plan_crud.get_trip_plans_by_user(db, user_id)

        trip_summaries = []
        for trip_plan in trip_plans:
            item_count = trip_item_crud.count_trip_items_by_trip_id(db, trip_plan.id)
            trip_summaries.append(_trip_plan_to_summary(trip_plan, item_count))

        return TripListResponse(code=200, message="获取成功", data=trip_summaries)

    except Exception as e:
        raise HTTPException(status_code=500, detail=f"获取行程列表失败: {str(e)}")


def get_recent_trips(db: Session, user_id: int, limit: int = 5) -> TripListResponse:
    try:
        trip_plans = trip_plan_crud.get_trip_plans_by_user_limit(db, user_id, limit)

        trip_summaries = []
        for trip_plan in trip_plans:
            item_count = trip_item_crud.count_trip_items_by_trip_id(db, trip_plan.id)
            trip_summaries.append(_trip_plan_to_summary(trip_plan, item_count))

        return TripListResponse(code=200, message="获取成功", data=trip_summaries)

    except Exception as e:
        raise HTTPException(status_code=500, detail=f"获取最近行程失败: {str(e)}")


def get_home_trips(db: Session, user_id: int, limit: int = 3) -> TripListResponse:
    try:
        trip_plans = trip_plan_crud.get_trip_plans_by_user_limit(db, user_id, limit)

        trip_summaries = []
        for trip_plan in trip_plans:
            item_count = trip_item_crud.count_trip_items_by_trip_id(db, trip_plan.id)
            trip_summaries.append(_trip_plan_to_summary(trip_plan, item_count))

        return TripListResponse(code=200, message="获取成功", data=trip_summaries)

    except Exception as e:
        raise HTTPException(status_code=500, detail=f"获取首页行程失败: {str(e)}")

def delete_trip_by_id(db: Session, plan_id: int, user_id: int):
    try:
        trip_plan = trip_plan_crud.get_trip_plan_by_id(db, plan_id)
        if not trip_plan:
            raise HTTPException(
                status_code=status.HTTP_404_NOT_FOUND,
                detail=f"运动计划不存在, plan_id: {plan_id}",
            )

        if trip_plan.user_id != user_id:
            raise HTTPException(
                status_code=status.HTTP_403_FORBIDDEN,
                detail="无权限删除该运动计划",
            )

        deleted_count = trip_plan_crud.delete_trip_plans_by_id(db, plan_id)
        db.commit()
        return {
            "code": 200,
            "message": "删除成功",
            "data": {"deleted": deleted_count},
        }
    except HTTPException:
        raise
    except Exception as e:
        db.rollback()
        raise HTTPException(
            status_code=status.HTTP_500_INTERNAL_SERVER_ERROR,
            detail=f"删除行程失败: {str(e)}",
        )


def _gaode_walk_navigation_uri(latitude: float, longitude: float, place_name: str) -> str:
    """高德 Web 步行导航（GCJ-02）。"""
    from urllib.parse import quote

    nm = quote((place_name or "目的地").strip() or "目的地", safe="")
    return (
        f"https://uri.amap.com/navigation?to={longitude},{latitude},{nm}"
        "&mode=walk&coordinate=gaode&callnative=0"
    )


def _gaode_marker_uri(latitude: float, longitude: float, place_name: str) -> str:
    from urllib.parse import quote

    nm = quote((place_name or "地点").strip() or "地点", safe="")
    return f"https://uri.amap.com/marker?position={longitude},{latitude}&name={nm}"


def _derive_trip_advice_bullets_from_db_items(
    trip_items: List[TripItem],
    trip_plan: TripPlan,
    user_weight: float,
    today_intake_kcal: Optional[float] = None,
) -> List[str]:
    """从已落库节点生成结构化要点（旧数据无 ai_advice_bullets 时兜底）。"""
    if not trip_items:
        return []
    total_min = sum((i.duration or 0) for i in trip_items)
    total_kcal = sum((i.cost or 0.0) for i in trip_items)
    dest = (trip_plan.destination or "当前区域").strip()
    bullets: List[str] = [
        f"本计划共 {len(trip_items)} 个节点，合计约 {total_min} 分钟，目标消耗约 {round(total_kcal, 1)} kcal（按档案体重 {user_weight:.1f} kg 与 METs 估算）。",
        f"运动区域：{dest}。请按节点顺序热身 → 主体运动 → 放松，避免空腹高强度。",
    ]
    if today_intake_kcal is not None and today_intake_kcal > 0:
        bullets.append(
            f"参考您今日已记录摄入约 {today_intake_kcal:.0f} kcal，与本计划目标消耗结合安排活动强度。"
        )
    bullets.extend(
        [
            "若某节点已匹配高德 POI，可在详情中点击「步行导航」跳转地图；无坐标时建议到达区域后手动搜索场馆。",
            "执行中注意补水与心率；雷雨、大风或极端气温请改室内并参考 Plan B。",
        ]
    )
    for idx, it in enumerate(trip_items[:5], start=1):
        pt = (it.place_type or "walking").strip()
        bullets.append(
            f"节点{idx}「{it.place_name}」：{pt}，约 {it.duration or 0} 分钟，"
            f"约 {round(it.cost or 0.0, 1)} kcal。"
        )
    return bullets[:10]


def _strip_duplicate_execution_blocks_from_explanation(text: str) -> str:
    """去掉与独立字段 aiAdviceBullets 重复的章节，避免前端「执行要点」与「详细说明」重复。"""
    if not text or not text.strip():
        return ""
    out = text
    for marker in ("【结构化执行要点】", "【执行要点】"):
        idx = out.find(marker)
        if idx != -1:
            out = out[:idx]
    return out.rstrip()


def _derive_trip_advice_bullets_from_trip_dict(
    trip_data: Dict[str, Any],
    *,
    calories_intake: float = 0.0,
    preferences: Optional[Dict[str, Any]] = None,
    user_location: Optional[Dict[str, float]] = None,
    user_weight_kg: float = 70.0,
) -> List[str]:
    """在 AI 生成后、落库前，用确定性规则补全要点列表。"""
    items = trip_data.get("items") or []
    title = (trip_data.get("title") or "运动计划").strip()
    dest = (trip_data.get("destination") or "当前区域").strip()
    total_min = sum(int(it.get("duration") or 0) for it in items if isinstance(it, dict))
    total_kcal = sum(float(it.get("cost") or 0) for it in items if isinstance(it, dict))
    pref = preferences or {}
    hg = pref.get("healthGoal") or pref.get("health_goal")
    lines: List[str] = [
        f"标题「{title}」覆盖 {dest}，共 {len(items)} 段运动，总时长约 {total_min} 分钟、目标约 {round(total_kcal, 1)} kcal（热量按档案体重 {user_weight_kg:.1f} kg 估算）。",
    ]
    if calories_intake and calories_intake > 0:
        delta = total_kcal - calories_intake
        lines.append(
            f"今日饮食已记录约 {calories_intake:.0f} kcal；本计划目标再消耗约 {round(total_kcal, 1)} kcal，"
            f"有助于平衡当日能量（净差约 {delta:+.0f} kcal，仅为参考）。"
        )
    else:
        lines.append(
            "今日尚无已记录饮食数据；完成本计划可帮助达成目标消耗，建议同步记录饮食以便更精准复盘。"
        )
    if hg:
        lines.append(f"健康目标字段：{hg}，节点强度与类型已朝该方向搭配。")
    if user_location and user_location.get("latitude") is not None:
        lines.append("已使用您提交的大致位置用于 POI 与地图相关能力；执行前请再次确认户外环境安全。")
    lines.append("建议每段开始前 3～5 分钟热身，结束后拉伸；高温高湿请降低强度并补水。")
    lines.append("若实况天气不佳，可在计划详情中使用「Plan B」获取室内替代与高德室内场馆建议。")
    for idx, it in enumerate(items[:6], start=1):
        if not isinstance(it, dict):
            continue
        lines.append(
            f"第{idx}段「{it.get('placeName', '地点')}」：类型 {it.get('placeType', 'walking')}，"
            f"{it.get('duration', 0)} 分钟，约 {round(float(it.get('cost') or 0), 1)} kcal。"
        )
    return lines[:12]


def _append_authoritative_intake_weight_footer(
    expl: str,
    *,
    calories_intake: float,
    user_weight_kg: float,
    plan_total_kcal: float,
) -> str:
    """固定档案体重与摄入说明，减少模型编造其它体重/忽略摄入。"""
    parts: List[str] = []
    if calories_intake and calories_intake > 0:
        parts.append(
            f"关于饮食与运动平衡：系统读取您今日已记录摄入约 {calories_intake:.0f} kcal；"
            f"本计划各段合计目标消耗约 {plan_total_kcal:.1f} kcal。"
            "在控制总热量的前提下，适度增加活动量有助于能量平衡；若摄入已较高，可优先完成较低强度段落并关注体感。"
        )
    else:
        parts.append(
            "关于饮食与运动平衡：当前尚未查询到您今日已记录的饮食热量；建议餐后结合本计划运动，并在 App 内补充饮食记录以便后续复盘与调整强度。"
        )
    parts.append(
        f"【档案依据】热量估算一律以您账号档案体重 {user_weight_kg:.1f} kg 为准；"
        "若上文出现其它体重数值，请忽略并以本条为准，系统未授权模型自行假设体重。"
    )
    sep = "\n\n" if expl.strip() else ""
    return expl.rstrip() + sep + "\n\n".join(parts)


def _enrich_generated_trip_narrative(
    trip_data: Dict[str, Any],
    *,
    preferences: Dict[str, Any],
    calories_intake: float,
    user_location: Optional[Dict[str, float]],
    user_weight_kg: float,
) -> None:
    """补全 aiAdviceBullets；正文不再重复写入「结构化要点」（由前端单独展示 bullets）。"""
    w = float(user_weight_kg) if user_weight_kg and user_weight_kg > 0 else mets_service.DEFAULT_WEIGHT_KG

    raw = trip_data.get("aiAdviceBullets")
    if raw is None and trip_data.get("ai_advice_bullets") is not None:
        raw = trip_data.get("ai_advice_bullets")
    if isinstance(raw, list) and len([x for x in raw if str(x).strip()]) >= 4:
        trip_data["aiAdviceBullets"] = [str(x).strip() for x in raw if str(x).strip()]
    else:
        trip_data["aiAdviceBullets"] = _derive_trip_advice_bullets_from_trip_dict(
            trip_data,
            calories_intake=calories_intake,
            preferences=preferences,
            user_location=user_location,
            user_weight_kg=w,
        )
    trip_data.pop("ai_advice_bullets", None)

    bullets = trip_data.get("aiAdviceBullets") or []
    expl = _strip_duplicate_execution_blocks_from_explanation(
        (trip_data.get("aiExplanation") or "").strip()
    )

    items = trip_data.get("items") or []
    plan_total_kcal = sum(float(it.get("cost") or 0) for it in items if isinstance(it, dict))

    expl = _append_authoritative_intake_weight_footer(
        expl,
        calories_intake=calories_intake,
        user_weight_kg=w,
        plan_total_kcal=plan_total_kcal,
    )

    trip_data["aiExplanation"] = expl


def _dominant_place_type_from_items(items: List[Dict[str, Any]]) -> str:
    types = [(it.get("place_type") or "walking").strip().lower() for it in items if it]
    if not types:
        return "walking"
    return Counter(types).most_common(1)[0][0]


def get_plan_b(db: Session, plan_id: int, force: bool = False) -> PlanBResponse:
    try:
        trip_plan = trip_plan_crud.get_trip_plan_by_id(db, plan_id)
        if not trip_plan:
            raise HTTPException(status_code=404, detail=f"运动计划不存在，plan_id: {plan_id}")

        user = user_crud.get_user_by_id(db, trip_plan.user_id)
        user_weight = (
            user.weight if user and user.weight else mets_service.DEFAULT_WEIGHT_KG
        )

        weather_data = None
        try:
            if trip_plan.latitude is not None and trip_plan.longitude is not None:
                weather_data = weather_service.get_weather_by_coords(
                    trip_plan.latitude,
                    trip_plan.longitude,
                    address_hint=trip_plan.destination,
                )
            elif trip_plan.destination:
                weather_data = weather_service.get_weather_by_address(trip_plan.destination)
        except Exception as weather_err:
            print(f"获取天气失败: {weather_err}")
        weather_eval = weather_service.evaluate_weather(weather_data)

        weather_assessment = WeatherAssessment(
            is_bad_weather=weather_eval["is_bad_weather"],
            severity=weather_eval["severity"],
            description=weather_eval.get("description", ""),
            temperature=weather_data.get("temperature") if weather_data else None,
            humidity=weather_data.get("humidity") if weather_data else None,
            windspeed=weather_data.get("windspeed") if weather_data else None,
            weathercode=weather_data.get("weathercode") if weather_data else None,
            recommendation=weather_eval.get("recommendation", ""),
            warnings=weather_eval.get("warnings"),
        )

        trip_items = trip_item_crud.get_trip_items_by_trip_id_simple(db, plan_id)

        original_items = []
        original_total_calories = 0.0
        original_duration_minutes = 0
        for item in trip_items:
            item_dict = {
                "place_name": item.place_name,
                "place_type": item.place_type,
                "duration": item.duration or 0,
                "cost": item.cost or 0.0,
            }
            original_items.append(item_dict)
            original_total_calories += item.cost or 0.0
            original_duration_minutes += item.duration or 0

        dominant_type = _dominant_place_type_from_items(original_items)

        need_plan_b = weather_eval["is_bad_weather"] or force
        alternatives: List[PlanBAlternative] = []
        plan_b_total_calories = 0.0
        reason = ""
        alternative_locations: List[Dict[str, Any]] = []
        detailed_advice = ""
        advice_bullets: List[str] = []

        if need_plan_b:
            plan_b_result = weather_service.generate_plan_b(
                original_items,
                weight_kg=user_weight,
                weather_eval=weather_eval,
                dominant_place_type=dominant_type,
                total_duration_minutes=original_duration_minutes,
            )
            reason = (
                f"当前天气：{weather_eval.get('description', '不佳')}，"
                f"{weather_eval.get('recommendation', '建议改为室内运动')}"
            )

            if force and not weather_eval["is_bad_weather"]:
                reason = "用户强制请求 Plan B（测试或手动触发），与当前实况天气无关。"

            for alt in plan_b_result.get("alternatives", []):
                alternatives.append(
                    PlanBAlternative(
                        exercise_name=alt["exercise_name"],
                        exercise_type=alt["exercise_type"],
                        duration=alt["duration"],
                        calories=alt["calories"],
                        is_indoor=alt["is_indoor"],
                        description=alt["description"],
                        mets_value=alt.get("mets_value"),
                        rationale=alt.get("rationale") or "",
                    )
                )
            plan_b_total_calories = plan_b_result.get("plan_b_total_calories", 0.0)

            # 结构化建议要点
            advice_bullets.append(
                f"原计划约 {round(original_total_calories, 1)} kcal、总时长约 {original_duration_minutes} 分钟，"
                f"主导场景为「{dominant_type}」；下列室内组合在热量上尽量贴近目标。"
            )
            if weather_eval.get("warnings"):
                for w in weather_eval["warnings"]:
                    advice_bullets.append(w)
            if weather_assessment.humidity is not None and weather_assessment.temperature is not None:
                advice_bullets.append(
                    f"实况湿度约 {weather_assessment.humidity:.0f}%、气温约 {weather_assessment.temperature:.1f}℃，"
                    "室内空调环境下更利于控制强度与补水节奏。"
                )
            advice_bullets.append(
                f"建议按顺序完成 {len(alternatives)} 项室内运动，合计约 {round(plan_b_total_calories, 1)} kcal；"
                "若当日状态一般，可优先完成前两项并酌情缩短时长。"
            )

            detailed_advice = " ".join(advice_bullets)

            # 高德：周边 + 关键词兜底，保证至少返回一条可展示地点
            search_lat: Optional[float] = None
            search_lng: Optional[float] = None
            if trip_plan.latitude is not None and trip_plan.longitude is not None:
                search_lat = float(trip_plan.latitude)
                search_lng = float(trip_plan.longitude)
            elif trip_plan.destination:
                try:
                    geo = weather_service.geocode_address(trip_plan.destination)
                    search_lat = float(geo["latitude"])
                    search_lng = float(geo["longitude"])
                except Exception:
                    pass

            city_hint = (weather_data or {}).get("city") if isinstance(weather_data, dict) else None
            if isinstance(city_hint, str):
                city_hint = city_hint.strip() or None

            try:
                poi_service = POIService()
                seen_ids: set = set()

                def _add_pois(pois: List[POIResult]) -> None:
                    for p in pois:
                        d = p.to_dict()
                        pid = d.get("poi_id") or d.get("name")
                        if pid in seen_ids:
                            continue
                        seen_ids.add(pid)
                        alternative_locations.append(d)

                if poi_service.available and search_lat is not None and search_lng is not None:
                    nearby = poi_service.search_for_exercise(
                        latitude=search_lat,
                        longitude=search_lng,
                        exercise_type="indoor",
                        radius=4000,
                        limit=5,
                    )
                    _add_pois(nearby)

                    if not alternative_locations and city_hint:
                        for kw in ("综合体育馆", "健身中心", "羽毛球馆"):
                            text_hits = poi_service.search_text(
                                kw,
                                city=city_hint,
                                ref_lat=search_lat,
                                ref_lng=search_lng,
                                limit=5,
                            )
                            _add_pois(text_hits)
                            if alternative_locations:
                                break

                    if not alternative_locations:
                        text_hits = poi_service.search_text(
                            "健身房",
                            city=None,
                            ref_lat=search_lat,
                            ref_lng=search_lng,
                            limit=5,
                        )
                        _add_pois(text_hits)

                if not alternative_locations and search_lat is not None and search_lng is not None:
                    alternative_locations.append(
                        {
                            "poi_id": "fallback_local",
                            "name": "使用高德地图继续查找室内场馆",
                            "address": (
                                "当前关键词下未返回具体 POI。请在「高德地图」App 内搜索「健身房」「羽毛球馆」或「游泳馆」，"
                                f"以计划位置为中心查看评价与距离。关联区域：{trip_plan.destination or '当前计划'}"
                            ),
                            "latitude": search_lat,
                            "longitude": search_lng,
                            "city": city_hint or "",
                            "district": "",
                            "type_name": "fallback_hint",
                            "distance": None,
                            "is_fallback": True,
                        }
                    )
                elif not alternative_locations:
                    alternative_locations.append(
                        {
                            "poi_id": "fallback_no_coords",
                            "name": "缺少定位时的高德检索提示",
                            "address": (
                                "计划未保存经纬度且地址解析失败。请在「高德地图」手动搜索室内运动场馆，"
                                "或在 App 内为该计划补充起点坐标后重试。"
                            ),
                            "latitude": 0.0,
                            "longitude": 0.0,
                            "city": city_hint or "",
                            "district": "",
                            "type_name": "fallback_hint",
                            "distance": None,
                            "is_fallback": True,
                        }
                    )

                if alternative_locations and not alternative_locations[0].get("is_fallback"):
                    top = alternative_locations[0]
                    loc_name = top.get("name") or "附近场馆"
                    loc_addr = top.get("address") or top.get("district") or ""
                    dist = top.get("distance")
                    dist_txt = f"直线约 {dist:.0f} 米" if isinstance(dist, (int, float)) else "距离见高德详情"
                    detailed_advice = (
                        f"{detailed_advice} 高德推荐首选替代地点：{loc_name}（{loc_addr}，{dist_txt}）。"
                    )
            except Exception as poi_err:
                print(f"获取Plan B POI失败: {poi_err}")
                detailed_advice = (
                    f"{detailed_advice} 高德场馆接口暂时不可用，仍建议在高德地图中搜索「健身中心」等关键词。"
                )
                if not alternative_locations:
                    if search_lat is not None and search_lng is not None:
                        alternative_locations.append(
                            {
                                "poi_id": "fallback_after_error",
                                "name": "使用高德地图继续查找室内场馆",
                                "address": "检索过程异常，请在地图 App 内手动搜索「健身房」「羽毛球馆」等关键词。",
                                "latitude": search_lat,
                                "longitude": search_lng,
                                "city": city_hint or "",
                                "district": "",
                                "type_name": "fallback_hint",
                                "distance": None,
                                "is_fallback": True,
                            }
                        )
                    else:
                        alternative_locations.append(
                            {
                                "poi_id": "fallback_after_error",
                                "name": "缺少定位时的高德检索提示",
                                "address": "检索异常且无法确定坐标，请在「高德地图」手动搜索室内运动场馆。",
                                "latitude": 0.0,
                                "longitude": 0.0,
                                "city": city_hint or "",
                                "district": "",
                                "type_name": "fallback_hint",
                                "distance": None,
                                "is_fallback": True,
                            }
                        )
        else:
            reason = "当前天气适合户外运动，无需替代方案"

        plan_b_data = PlanBData(
            plan_id=plan_id,
            weather=weather_assessment,
            need_plan_b=need_plan_b,
            original_calories=round(original_total_calories, 1),
            original_duration_minutes=original_duration_minutes,
            alternatives=alternatives,
            plan_b_total_calories=round(plan_b_total_calories, 1),
            reason=reason,
            alternative_locations=alternative_locations,
            detailed_advice=detailed_advice,
            advice_bullets=advice_bullets,
            forced_trigger=bool(force and need_plan_b),
        )

        message = "已生成室内替代方案" if need_plan_b else "天气良好，无需替代方案"
        return PlanBResponse(code=200, message=message, data=plan_b_data)

    except HTTPException:
        raise
    except Exception as e:
        raise HTTPException(status_code=500, detail=f"获取Plan B失败: {str(e)}")


def get_trip_detail(db: Session, trip_id: int) -> TripDetailResponse:
    try:
        trip_plan = trip_plan_crud.get_trip_plan_by_id(db, trip_id)
        if not trip_plan:
            raise HTTPException(status_code=404, detail=f"行程不存在，tripId: {trip_id}")

        user = user_crud.get_user_by_id(db, trip_plan.user_id)
        user_weight = (
            user.weight if user and user.weight else mets_service.DEFAULT_WEIGHT_KG
        )

        trip_items = trip_item_crud.get_trip_items_by_trip_id(db, trip_id)

        today_intake = _tool_get_today_intake(db, trip_plan.user_id)
        trip_data = _trip_plan_to_data(
            trip_plan, trip_items, user_weight, today_intake_kcal=today_intake
        )

        return TripDetailResponse(code=200, message="获取成功", data=trip_data)

    except HTTPException:
        raise
    except Exception as e:
        raise HTTPException(status_code=500, detail=f"获取行程详情失败: {str(e)}")


def _normalize_exercise_type(exercise_type: Optional[str]) -> str:
    normalized = (exercise_type or "walking").strip().lower()
    if normalized in {"running", "jogging", "hiking"}:
        return "walking"
    return normalized or "walking"


def _haversine_distance_meters(
    lat1: float, lng1: float, lat2: float, lng2: float
) -> float:
    radius = 6_371_000
    phi1 = math.radians(lat1)
    phi2 = math.radians(lat2)
    d_phi = math.radians(lat2 - lat1)
    d_lam = math.radians(lng2 - lng1)
    a = math.sin(d_phi / 2) ** 2 + math.cos(phi1) * math.cos(phi2) * math.sin(d_lam / 2) ** 2
    return radius * 2 * math.atan2(math.sqrt(a), math.sqrt(1 - a))


"""
已下线旧版 generate_pareto_routes 复杂候选路线逻辑（多候选环路/POI补点/曲线兜底）。
根据当前需求，改为简单顺序导航：
trip_plan 起点 -> 按 trip_items 顺序逐点步行导航。
"""


def _parse_amap_polyline(polyline: str) -> List[Tuple[float, float]]:
    points: List[Tuple[float, float]] = []
    if not polyline:
        return points
    for raw in polyline.split(";"):
        parts = raw.split(",")
        if len(parts) != 2:
            continue
        try:
            lng = float(parts[0])
            lat = float(parts[1])
            points.append((lat, lng))
        except ValueError:
            continue
    return points


def _first_point_from_polyline(polyline: str) -> Optional[Tuple[float, float]]:
    points = _parse_amap_polyline(polyline)
    if not points:
        return None
    return points[0]


def _query_amap_walking_segment(
    origin: Tuple[float, float],
    destination: Tuple[float, float],
) -> Optional[Dict[str, Any]]:
    amap_key = os.getenv("AMAP_KEY", "")
    if not amap_key:
        logger.warning("AMAP_KEY 未设置，无法调用高德步行导航 API")
        return None

    origin_str = f"{origin[1]},{origin[0]}"
    dest_str = f"{destination[1]},{destination[0]}"

    try:
        resp = requests.get(
            AMAP_WALKING_API,
            params={"key": amap_key, "origin": origin_str, "destination": dest_str},
            timeout=8,
        )
        payload = resp.json()
        success = payload.get("infocode") == "10000" or payload.get("status") == "1"
        if not success:
            logger.warning(
                "高德步行 API 异常: infocode=%s status=%s info=%s origin=%s dest=%s",
                payload.get("infocode"), payload.get("status"), payload.get("info", ""), origin_str, dest_str,
            )
            return None

        route = payload.get("route", {})
        paths = route.get("paths") or []
        if isinstance(paths, dict):
            paths = [paths]
        if not paths:
            logger.warning("高德步行 API 无路径: origin=%s dest=%s", origin_str, dest_str)
            return None

        path = paths[0]
        steps = path.get("steps") or []
        polyline_points: List[Tuple[float, float]] = [origin]
        step_instructions: List[Dict[str, Any]] = []
        for step in steps:
            first_point = _first_point_from_polyline(step.get("polyline", ""))
            if first_point is not None:
                if polyline_points[-1] != first_point:
                    polyline_points.append(first_point)

            step_distance = None
            try:
                if step.get("distance") is not None:
                    step_distance = float(step.get("distance"))
            except (TypeError, ValueError):
                step_distance = None

            step_duration = None
            try:
                if step.get("duration") is not None:
                    step_duration = float(step.get("duration"))
            except (TypeError, ValueError):
                step_duration = None

            step_instructions.append(
                {
                    "instruction": step.get("instruction") or "",
                    "orientation": step.get("orientation"),
                    "road": step.get("road") if isinstance(step.get("road"), str) else None,
                    "distance_meters": step_distance,
                    "duration_seconds": step_duration,
                }
            )

        if not polyline_points:
            polyline_points = [origin, destination]
        elif polyline_points[-1] != destination:
            polyline_points.append(destination)

        distance = float(path.get("distance", 0) or 0)
        duration = float(path.get("duration", 0) or 0)
        if duration <= 0:
            duration = float((path.get("cost") or {}).get("duration", 0) or 0)
        if duration <= 0:
            duration = distance / 1.4 if distance > 0 else 0

        return {
            "distance_meters": distance,
            "duration_seconds": duration,
            "polyline": polyline_points,
            "steps": step_instructions,
        }
    except requests.exceptions.Timeout:
        logger.warning("高德步行 API 超时: origin=%s dest=%s", origin_str, dest_str)
        return None
    except Exception as exc:
        logger.warning("高德步行 API 异常: %s origin=%s dest=%s", exc, origin_str, dest_str)
        return None


def _fallback_walking_segment(
    origin: Tuple[float, float],
    destination: Tuple[float, float],
) -> Dict[str, Any]:
    """高德分段失败时的简易兜底：两点直连+步行速度估算。"""
    speed_mps = 1.4
    distance = _haversine_distance_meters(origin[0], origin[1], destination[0], destination[1])
    duration = distance / speed_mps if speed_mps > 0 else 0
    return {
        "distance_meters": distance,
        "duration_seconds": duration,
        "polyline": [origin, destination],
    }


def _compact_points(points: List[Tuple[float, float]], max_points: int = 200) -> List[Tuple[float, float]]:
    _route_debug(f"[_compact_points] 输入点数: {len(points)}, max_points: {max_points}")
    if points:
        _route_debug(f"[_compact_points] 首尾点: {points[0]} -> {points[-1]}")

    if len(points) <= max_points:
        return points

    step = max(1, len(points) // max_points)
    _route_debug(f"[_compact_points] 采样步长: {step}")
    compacted = points[::step]

    _route_debug(f"[_compact_points] 采样后点数: {len(compacted)}")
    if compacted:
        _route_debug(f"[_compact_points] 采样后首尾点: {compacted[0]} -> {compacted[-1]}")

    if compacted and points and compacted[-1] != points[-1]:
        compacted.append(points[-1])
        _route_debug(f"[_compact_points] 追加末尾点，最终点数: {len(compacted)}")

    return compacted


def _dominant_exercise_type(items: List[TripItem], default: str = "walking") -> str:
    counter: Dict[str, int] = {}
    for item in items:
        et = (item.place_type or "").strip().lower()
        if not et:
            continue
        counter[et] = counter.get(et, 0) + 1
    if not counter:
        return default
    return sorted(counter.items(), key=lambda x: x[1], reverse=True)[0][0]


def _extract_ordered_nodes(trip_items: List[TripItem]) -> Tuple[List[Dict[str, Any]], List[str]]:
    ordered_items = sorted(
        trip_items,
        key=lambda i: (
            i.day_index or 0,
            1 if i.start_time is None else 0,
            i.start_time or time(0, 0),
            i.sort_order or 0,
            i.id or 0,
        ),
    )

    nodes: List[Dict[str, Any]] = []
    unresolved: List[str] = []
    for item in ordered_items:
        if item.latitude is None or item.longitude is None:
            unresolved.append(item.place_name or f"item-{item.id}")
            continue
        nodes.append(
            {
                "item_id": item.id,
                "name": item.place_name,
                "lat": float(item.latitude),
                "lng": float(item.longitude),
                "exercise_type": item.place_type or "walking",
            }
        )
    return nodes, unresolved


def _format_waypoints(polyline: List[Tuple[float, float]]) -> List[RouteWaypoint]:
    if not polyline:
        return []
    waypoints: List[RouteWaypoint] = []
    for idx, p in enumerate(polyline):
        waypoint_type = "waypoint"
        if idx == 0:
            waypoint_type = "start"
        elif idx == len(polyline) - 1:
            waypoint_type = "end"
        waypoints.append(RouteWaypoint(lat=p[0], lng=p[1], order=idx, type=waypoint_type))
    return waypoints


def _dump_model_json(model: Any) -> Dict[str, Any]:
    if hasattr(model, "model_dump"):
        return model.model_dump(mode="json")
    return model.dict()


def _validate_generate_routes_response(payload: Any) -> GenerateRoutesResponse:
    if hasattr(GenerateRoutesResponse, "model_validate"):
        return GenerateRoutesResponse.model_validate(payload)
    return GenerateRoutesResponse.parse_obj(payload)


def _is_degenerate_waypoints(routes: List[ParetoRoute]) -> bool:
    """检测缓存路线是否退化为“多点同坐标”。"""
    for route in routes or []:
        waypoints = route.waypoints or []
        if len(waypoints) <= 1:
            continue
        coords = {(round(wp.lat, 7), round(wp.lng, 7)) for wp in waypoints}
        if len(coords) == 1:
            return True
    return False


def _log_return_waypoint_preview(source: str, routes: List[ParetoRoute]) -> None:
    if not routes:
        _route_debug(f"[Route][Return] {source}: routes为空")
        return

    route = routes[0]
    ordered = sorted(route.waypoints or [], key=lambda wp: wp.order)
    preview = ordered[:3]
    _route_debug(
        f"[Route][Return] {source}: route_id={route.route_id}, waypoints={len(ordered)}"
    )
    for wp in preview:
        _route_debug(
            f"[Route][Return] {source}: order={wp.order}, type={wp.type}, lat={wp.lat:.10f}, lng={wp.lng:.10f}"
        )


def _try_get_cached_routes_response(
    trip_plan: TripPlan, force_regenerate: bool
) -> Optional[GenerateRoutesResponse]:
    if force_regenerate or not trip_plan.route_cache:
        return None

    try:
        cached = _validate_generate_routes_response(trip_plan.route_cache)
        routes = (cached.data.routes if cached.data and cached.data.routes else [])
        if _is_degenerate_waypoints(routes):
            _route_debug(
                f"[Route][Cache] 检测到退化缓存，自动失效并重算，plan_id={trip_plan.id}",
                level="warning",
            )
            return None

        if cached.data:
            cached.data.cache_hit = True
        cached.message = f"{cached.message}（命中缓存）"
        _route_debug(f"[Route][Cache] 命中有效缓存，plan_id={trip_plan.id}")
        _log_return_waypoint_preview("cache", routes)
        return cached
    except Exception as cache_err:
        logger.warning("trip_plan路线缓存解析失败，plan_id=%s err=%s", trip_plan.id, cache_err)
        return None


def _save_routes_response_cache(
    db: Session, trip_plan: TripPlan, response: GenerateRoutesResponse
) -> None:
    payload = _dump_model_json(response)
    data_obj = payload.get("data") if isinstance(payload, dict) else None
    if isinstance(data_obj, dict):
        data_obj["cache_hit"] = False

    trip_plan.route_cache = payload
    trip_plan.route_cache_updated_at = datetime.now()
    db.commit()
    db.refresh(trip_plan)


def _generate_simple_routes_from_trip_plan(
    db: Session, request: GenerateRoutesRequest
) -> GenerateRoutesResponse:
    _route_debug(
        f"[Route] generate_routes 请求: plan_id={request.plan_id}, force_regenerate={request.force_regenerate}"
    )
    if not request.plan_id:
        raise HTTPException(status_code=400, detail="缺少plan_id，无法基于trip_plan生成路线")

    trip_plan = trip_plan_crud.get_trip_plan_by_id(db, request.plan_id)
    if not trip_plan:
        raise HTTPException(status_code=404, detail=f"运动计划不存在，plan_id: {request.plan_id}")

    cached_response = _try_get_cached_routes_response(
        trip_plan, request.force_regenerate
    )
    if cached_response is not None:
        return cached_response

    _route_debug(f"[Route][Cache] 本次未命中缓存，开始实时重算，plan_id={request.plan_id}")

    trip_items = trip_item_crud.get_trip_items_by_trip_id_simple(db, request.plan_id)
    if not trip_items:
        raise HTTPException(status_code=400, detail="该运动计划没有可用于路线规划的节点")

    start_lat = trip_plan.latitude
    start_lng = trip_plan.longitude
    if start_lat is None or start_lng is None:
        raise HTTPException(status_code=400, detail="trip_plan缺少起点坐标，无法按计划顺序导航")

    start_point = (float(start_lat), float(start_lng))

    inferred_exercise_type = _dominant_exercise_type(trip_items, default="walking")
    exercise_type = request.exercise_type or inferred_exercise_type

    user_weight = request.weight_kg
    if user_weight is None:
        user = user_crud.get_user_by_id(db, trip_plan.user_id)
        user_weight = user.weight if user and user.weight else mets_service.DEFAULT_WEIGHT_KG

    max_time_minutes = request.max_time_minutes or max(
        15,
        sum((item.duration or 0) for item in trip_items),
    )
    target_calories = request.target_calories or max(
        50.0,
        sum((item.cost or 0.0) for item in trip_items),
    )

    nodes, unresolved_names = _extract_ordered_nodes(trip_items)
    if not nodes:
        raise HTTPException(status_code=400, detail="trip_items均无坐标，无法顺序导航")

    total_distance = 0.0
    total_duration = 0.0
    polyline: List[Tuple[float, float]] = [start_point]
    navigation_steps: List[NavigationStep] = []
    amap_fail = 0
    cursor = start_point

    _route_debug(f"[Route] 开始生成路线，起点: {start_point}, 节点数: {len(nodes)}")

    for node_idx, node in enumerate(nodes):
        destination = (node["lat"], node["lng"])
        _route_debug(f"[Route] 节点{node_idx}: {node['name']} -> 目标坐标: {destination}")

        seg = _query_amap_walking_segment(cursor, destination)
        if seg is None:
            amap_fail += 1
            seg = _fallback_walking_segment(cursor, destination)
            _route_debug(f"[Route] 高德API失败，使用兜底方案，polyline点数: {len(seg.get('polyline', []))}")
        else:
            _route_debug(f"[Route] 高德API成功，polyline点数: {len(seg.get('polyline', []))}")

        total_distance += float(seg.get("distance_meters", 0.0) or 0.0)
        total_duration += float(seg.get("duration_seconds", 0.0) or 0.0)

        for raw_step in seg.get("steps") or []:
            try:
                navigation_steps.append(
                    NavigationStep(
                        instruction=raw_step.get("instruction") or "",
                        orientation=raw_step.get("orientation"),
                        road=raw_step.get("road"),
                        distance_meters=raw_step.get("distance_meters"),
                        duration_seconds=raw_step.get("duration_seconds"),
                    )
                )
            except Exception:
                continue

        seg_poly = seg.get("polyline") or [cursor, destination]
        _route_debug(f"[Route] seg_poly类型: {type(seg_poly)}, 点数: {len(seg_poly)}")
        if seg_poly:
            _route_debug(f"[Route] seg_poly首尾: {seg_poly[0]} -> {seg_poly[-1]}")

        if polyline and seg_poly and polyline[-1] == seg_poly[0]:
            _route_debug(f"[Route] 首点相同，跳过重复")
            polyline.extend(seg_poly[1:])
        else:
            _route_debug(f"[Route] 首点不同，全部添加")
            polyline.extend(seg_poly)

        cursor = destination
        _route_debug(f"[Route] 累计polyline点数: {len(polyline)}")

    _route_debug(f"[Route] 路线构建完成，原始polyline点数: {len(polyline)}")
    if polyline:
        _route_debug(f"[Route] polyline首尾: {polyline[0]} -> {polyline[-1]}")

    duration_minutes = total_duration / 60.0
    calories_burn = mets_service.calculate_calories(
        exercise_type=exercise_type,
        weight_kg=user_weight,
        duration_minutes=max(1, int(round(duration_minutes))),
    )

    routes_data = [
        ParetoRoute(
            route_id=1,
            route_name="顺序步行导航",
            time_minutes=round(duration_minutes, 1),
            calories_burn=round(calories_burn, 1),
            greenery_score=55.0,
            distance_meters=round(total_distance, 1),
            waypoints=_format_waypoints(_compact_points(polyline)),
            navigation_steps=navigation_steps,
            exercise_type=exercise_type,
            intensity=0.75,
        )
    ]

    message = "运动路线生成成功"
    tips: List[str] = []
    if unresolved_names:
        preview = "、".join(unresolved_names[:3])
        suffix = "等" if len(unresolved_names) > 3 else ""
        tips.append(f"跳过无坐标节点: {preview}{suffix}")
    if amap_fail > 0:
        tips.append(f"{amap_fail}段高德步行导航失败，已使用直线兜底")
    if tips:
        message = f"{message}（{'；'.join(tips)}）"

    response = GenerateRoutesResponse(
        code=200,
        message=message,
        data=RoutesResponseData(
            routes=routes_data,
            start_point=RouteWaypoint(lat=start_point[0], lng=start_point[1], order=0, type="start"),
            target_calories=float(target_calories),
            max_time_minutes=int(max_time_minutes),
            exercise_type=exercise_type,
            weight_kg=float(user_weight),
            n_routes=len(routes_data),
            cache_hit=False,
        ),
    )

    try:
        _save_routes_response_cache(db, trip_plan, response)
    except Exception as cache_save_err:
        logger.warning("路线缓存写入失败，plan_id=%s err=%s", trip_plan.id, cache_save_err)

    _log_return_waypoint_preview("fresh", routes_data)

    return response


def generate_pareto_routes(db: Session, request: GenerateRoutesRequest) -> GenerateRoutesResponse:
    try:
        if not request.plan_id:
            raise HTTPException(
                status_code=400,
                detail="新路线逻辑仅支持 plan_id：起点使用trip_plan坐标，并按trip_items顺序导航",
            )

        return _generate_simple_routes_from_trip_plan(db, request)

    except HTTPException:
        raise
    except ValueError as e:
        raise HTTPException(status_code=400, detail=f"请求参数错误: {str(e)}")
    except Exception as e:
        raise HTTPException(status_code=500, detail=f"生成帕累托路径失败: {str(e)}")


def generate_offline_package(
    db: Session, request: OfflinePackageRequest
) -> OfflinePackageResponse:
    try:
        trip_plan = trip_plan_crud.get_trip_plan_by_id(db, request.plan_id)
        if not trip_plan:
            raise HTTPException(
                status_code=404, detail=f"运动计划不存在，plan_id: {request.plan_id}"
            )

        trip_items = trip_item_crud.get_trip_items_by_trip_id_simple(
            db, request.plan_id
        )

        result = offline_package_service.generate_package(
            trip_plan,
            trip_items,
            route_cache=trip_plan.route_cache,
        )

        trip_plan.is_offline = 1
        trip_plan.offline_size = result["file_size"]
        trip_plan_crud.save_trip_plan(db, trip_plan)

        pkg_info = offline_package_service.get_package_info(result["package_id"])
        tile_bounds_data = None
        if pkg_info and pkg_info.get("tile_bounds"):
            tb = pkg_info["tile_bounds"]
            if tb.get("min_lat") != 0 or tb.get("max_lat") != 0:
                tile_bounds_data = TileBounds(
                    min_lat=tb["min_lat"],
                    max_lat=tb["max_lat"],
                    min_lng=tb["min_lng"],
                    max_lng=tb["max_lng"],
                )

        package_data = OfflinePackageData(
            plan_id=request.plan_id,
            package_id=result["package_id"],
            version=result["version"],
            file_size=result["file_size"],
            created_at=pkg_info["created_at"] if pkg_info else "",
            tile_bounds=tile_bounds_data,
        )

        return OfflinePackageResponse(
            code=200, message="离线包生成成功", data=package_data
        )

    except HTTPException:
        raise
    except Exception as e:
        db.rollback()
        raise HTTPException(status_code=500, detail=f"生成离线包失败: {str(e)}")


def download_offline_package(package_id: str) -> FileResponse:
    try:
        file_path = offline_package_service.get_package_file_path(package_id)
        if not file_path:
            raise HTTPException(
                status_code=404, detail=f"离线包不存在或已过期，package_id: {package_id}"
            )

        return FileResponse(
            path=file_path,
            media_type="application/zip",
            filename=f"{package_id}.zip",
        )

    except HTTPException:
        raise
    except Exception as e:
        raise HTTPException(status_code=500, detail=f"下载离线包失败: {str(e)}")
