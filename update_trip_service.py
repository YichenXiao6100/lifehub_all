import re

with open('e:/Study/Competition/计设/backend/app/services/trip_service.py', 'r', encoding='utf-8') as f:
    content = f.read()

# 1. modify get_plan_b signature
content = re.sub(
    r'def get_plan_b\(db: Session, plan_id: int\) -> PlanBResponse:',
    r'def get_plan_b(db: Session, plan_id: int, force: bool = False) -> PlanBResponse:',
    content
)

# 2. modify need_plan_b logic
old_logic = '''        need_plan_b = weather_eval["is_bad_weather"]
        alternatives = []
        plan_b_total_calories = 0.0
        reason = ""

        if need_plan_b:'''

new_logic = '''        need_plan_b = weather_eval["is_bad_weather"] or force
        alternatives = []
        plan_b_total_calories = 0.0
        reason = ""
        alternative_locations = []
        detailed_advice = ""

        if need_plan_b:'''

content = content.replace(old_logic, new_logic)

if 'from app.services.poi_service import POIService' not in content:
    content = content.replace('from app.services.weather_service import get_weather_service', 'from app.services.weather_service import get_weather_service\nfrom app.services.poi_service import POIService')

old_alt_loop = '''            for alt in plan_b_result.get("alternatives", []):
                alternatives.append(
                    PlanBAlternative(
                        exercise_name=alt["exercise_name"],
                        exercise_type=alt["exercise_type"],
                        duration=alt["duration"],
                        calories=alt["calories"],
                        is_indoor=alt.get("is_indoor", True),
                        description=alt.get("description", ""),
                        mets_value=alt.get("mets_value"),
                    )
                )
            plan_b_total_calories = plan_b_result.get("plan_b_total_calories", 0.0)'''

new_alt_loop = old_alt_loop + '''
            if force and not weather_eval["is_bad_weather"]:
                reason = "用户强制请求Plan B（测试或手动触发）"

            # 使用高德地图服务推荐周边室内场馆
            try:
                poi_srv = POIService()
                lat = trip_plan.latitude
                lng = trip_plan.longitude
                city = trip_plan.destination
                if not lat or not lng:
                    locations = poi_srv.search_for_exercise(city, "健身房|体育馆|游泳馆") if city else []
                else:
                    locations = poi_srv.search_nearby(lat, lng, radius=3000, keywords="健身房|体育馆|室内运动", types="080000")

                if locations:
                    alternative_locations = [loc.model_dump() for loc in locations[:3]]
                    detailed_advice = f"已经为您找到 {len(alternative_locations)} 个室内运动场馆替代建议。您可以在这些场馆进行上面推荐的室内运动。"
                else:
                    detailed_advice = "抱歉，暂未在附近找到推荐的室内运动场馆，建议在居家环境下进行简单的室内运动。"
            except Exception as e:
                print(f"获取Plan B POI失败: {e}")
                detailed_advice = "推荐您居家开展室内跳绳、瑜伽等运动。"
'''

content = content.replace(old_alt_loop, new_alt_loop)

old_data = '''        plan_b_data = PlanBData(
            plan_id=trip_plan.id,
            weather=weather_assessment,
            need_plan_b=need_plan_b,
            original_calories=round(original_total_calories, 1),
            alternatives=alternatives,
            plan_b_total_calories=plan_b_total_calories,
            reason=reason,
        )'''

new_data = '''        plan_b_data = PlanBData(
            plan_id=trip_plan.id,
            weather=weather_assessment,
            need_plan_b=need_plan_b,
            original_calories=round(original_total_calories, 1),
            alternatives=alternatives,
            plan_b_total_calories=plan_b_total_calories,
            reason=reason,
            alternative_locations=alternative_locations,
            detailed_advice=detailed_advice,
        )'''

content = content.replace(old_data, new_data)

with open('e:/Study/Competition/计设/backend/app/services/trip_service.py', 'w', encoding='utf-8') as f:
    f.write(content)
