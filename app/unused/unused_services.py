"""
未使用服务归档文件

本文件收录了项目中已不再被任何 router 或主流程调用的服务代码。
这些服务曾在早期版本中使用，后被更简洁的实现取代，但保留以备参考。

归档内容：
1. AIService 中的旧版天气/地理编码方法（已被 weather_service.py 高德版本取代）
   - AIService.geocode_address()  - 使用 geopy/Nominatim
   - AIService.get_weather_by_address() - 使用 Open-Meteo
   - AIService.get_weather_by_coords()  - 使用 Open-Meteo

2. RouteService - OSM路网数据处理服务（Phase 21）
   - 使用 osmnx/networkx 处理 OpenStreetMap 路网
   - 已被 trip_service.py 中基于高德步行API的简单路线逻辑取代

3. NSGA2Service - 多目标遗传算法服务（Phase 20）
   - 使用 pymoo 实现 NSGA-II 算法
   - 已被 trip_service.py 中的顺序导航逻辑取代

4. RouteOptimizationService - 路径优化服务（Phase 22）
   - 整合 RouteService + NSGA2Service 生成帕累托最优路径
   - 已被 trip_service.py 中的 _generate_simple_routes_from_trip_plan 取代
"""

# =============================================================================
# 1. AIService 旧版天气/地理编码方法（原 ai_service.py，已被 weather_service.py 取代）
# =============================================================================
# 以下方法曾属于 AIService 类，使用 geopy/Nominatim + Open-Meteo 实现。
# 现已由 weather_service.py 中基于高德地图API的同名方法完全取代。
# 原方法在 ai_service.py 中仍保留但不再被任何外部代码调用。
#
# class AIService:
#
#     def geocode_address(self, address: str) -> Optional[Dict[str, float]]:
#         """将地址文本转为经纬度坐标（使用 geopy/Nominatim）"""
#         if not address:
#             return None
#         try:
#             if self.geocoder:
#                 loc = self.geocoder.geocode(address, timeout=5, language='zh')
#                 if loc:
#                     return {"latitude": loc.latitude, "longitude": loc.longitude}
#             return None
#         except Exception as e:
#             print(f"地址地理编码失败: {str(e)}")
#             return None
#
#     def get_weather_by_address(self, address: str) -> dict:
#         """根据地址获取当前天气，使用 Open-Meteo（无需API Key）"""
#         if not address:
#             raise ValueError("地址不能为空")
#         coords = self.geocode_address(address)
#         if not coords:
#             raise ValueError("无法解析地址为坐标，请提供更精确的地址")
#         lat = coords["latitude"]
#         lon = coords["longitude"]
#         return self.get_weather_by_coords(lat, lon, address_hint=address)
#
#     def get_weather_by_coords(self, latitude: float, longitude: float, address_hint=None) -> dict:
#         """根据经纬度获取当前天气，使用 Open-Meteo（无需API Key）"""
#         import requests
#         url = (
#             "https://api.open-meteo.com/v1/forecast"
#             f"?latitude={latitude}&longitude={longitude}&current_weather=true&hourly=temperature_2m,precipitation"
#         )
#         resp = requests.get(url, timeout=8)
#         resp.raise_for_status()
#         data = resp.json()
#         current = data.get("current_weather", {})
#         result = {
#             "address": address_hint,
#             "latitude": latitude,
#             "longitude": longitude,
#             "temperature": current.get("temperature"),
#             "windspeed": current.get("windspeed"),
#             "winddirection": current.get("winddirection"),
#             "weathercode": current.get("weathercode"),
#             "time": current.get("time"),
#         }
#         hourly = data.get("hourly", {})
#         result["hourly"] = {
#             "time": hourly.get("time", [])[:6],
#             "temperature_2m": hourly.get("temperature_2m", [])[:6],
#             "precipitation": hourly.get("precipitation", [])[:6],
#         }
#         return result


# =============================================================================
# 2. RouteService - OSM路网数据处理服务（Phase 21，原 route_service.py）
# =============================================================================
# 使用 osmnx + networkx 处理 OpenStreetMap 路网数据。
# 已被 trip_service.py 中直接调用高德步行导航API的逻辑取代。
# 原文件 route_service.py 仍保留，但不再被任何 router 或 trip_service 调用。
#
# 主要类：RouteService
# 主要方法：get_road_network, build_graph, find_nearest_node,
#           find_shortest_path, find_shortest_path_by_coords,
#           get_edge_length, calculate_path_length, estimate_travel_time,
#           get_graph_stats, get_nodes_as_waypoints, clear_cache
# 依赖：osmnx, networkx
# 原文件：app/services/route_service.py


# =============================================================================
# 3. NSGA2Service - 多目标遗传算法服务（Phase 20，原 nsga2_service.py）
# =============================================================================
# 使用 pymoo 库实现 NSGA-II 多目标优化算法。
# 同时优化：最短时间、最大热量消耗、最多绿化评分。
# 已被 trip_service.py 中的顺序步行导航逻辑取代（单一路线，不再多目标优化）。
# 原文件 nsga2_service.py 仍保留，但不再被任何 router 或 trip_service 调用。
#
# 主要类：NSGA2Service
# 主要方法：optimize, evaluate_fitness, encode_individual, decode_individual,
#           get_pareto_front
# 依赖：pymoo, numpy
# 原文件：app/services/nsga2_service.py


# =============================================================================
# 4. RouteOptimizationService - 路径优化服务（Phase 22，原 route_optimization_service.py）
# =============================================================================
# 整合 RouteService（OSM路网）+ NSGA2Service（多目标优化），生成帕累托最优路径。
# 已被 trip_service.py 中的 _generate_simple_routes_from_trip_plan 取代。
# 原文件 route_optimization_service.py 仍保留，但不再被任何 router 调用。
#
# 主要类：RouteOptimizationService
# 主要方法：generate_pareto_routes
# 依赖：route_service, nsga2_service, numpy
# 原文件：app/services/route_optimization_service.py
