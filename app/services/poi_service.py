"""
POI检索服务 - 使用高德地图Web API进行真实地点检索

需要环境变量: AMAP_KEY (高德地图Web服务API Key)
申请地址: https://console.amap.com/dev/key/app
"""

import os
import math
import logging
from typing import List, Optional, Dict, Any
import random

import requests

logger = logging.getLogger(__name__)

EXERCISE_TYPE_TO_POI_KEYWORDS: Dict[str, List[str]] = {
    "walking":  ["公园", "步道", "广场", "绿道"],
    "running":  ["跑步道", "体育场", "运动公园", "田径场"],
    "cycling":  ["骑行道", "绿道", "自行车", "环湖路"],
    "park":     ["公园", "森林公园", "湿地公园"],
    "gym":      ["健身房", "健身中心", "体育馆"],
    "indoor":   ["体育馆", "健身房", "羽毛球馆", "游泳馆"],
    "outdoor":  ["公园", "广场", "步道"],
    "jogging":  ["公园", "步道", "体育场"],
    "hiking":   ["登山步道", "森林公园", "风景区"],
    "swimming": ["游泳馆", "游泳池"],
    "yoga":     ["瑜伽馆", "健身中心"],
}

EXERCISE_TYPE_TO_POI_TYPES: Dict[str, str] = {
    "walking":  "110100|110101|110105",
    "running":  "080101|110100|110101|080100",
    "cycling":  "110100|110101",
    "park":     "110100|110101|110105",
    "gym":      "080100|080101|080108|080111|080104",
    "indoor":   "080111|080101|080103|080104|080112",
    "outdoor":  "110100|110101|110105|080108",
    "jogging":  "110100|110101|110105",
    "hiking":   "110101|110200|190203|190206",
    "swimming": "080110",
    "yoga":     "080108|080111",
}


class POIResult:
    """单个POI检索结果"""

    def __init__(
        self,
        poi_id: str,
        name: str,
        address: str,
        latitude: float,
        longitude: float,
        city: str = "",
        district: str = "",
        type_name: str = "",
        distance: Optional[float] = None,
    ):
        self.poi_id = poi_id
        self.name = name
        self.address = address
        self.latitude = latitude
        self.longitude = longitude
        self.city = city
        self.district = district
        self.type_name = type_name
        self.distance = distance

    def to_dict(self) -> Dict[str, Any]:
        return {
            "poi_id": self.poi_id,
            "name": self.name,
            "address": self.address,
            "latitude": self.latitude,
            "longitude": self.longitude,
            "city": self.city,
            "district": self.district,
            "type_name": self.type_name,
            "distance": self.distance,
        }


def _haversine(lat1: float, lon1: float, lat2: float, lon2: float) -> float:
    """计算两点间距离（米）"""
    R = 6_371_000
    phi1 = math.radians(lat1)
    phi2 = math.radians(lat2)
    d_phi = math.radians(lat2 - lat1)
    d_lam = math.radians(lon2 - lon1)
    a = math.sin(d_phi / 2) ** 2 + math.cos(phi1) * math.cos(phi2) * math.sin(d_lam / 2) ** 2
    return R * 2 * math.atan2(math.sqrt(a), math.sqrt(1 - a))


class POIService:
    """高德地图POI检索服务"""

    NEARBY_API = "https://restapi.amap.com/v3/place/around"
    TEXT_API = "https://restapi.amap.com/v3/place/text"

    def __init__(self, api_key: Optional[str] = None):
        self.api_key = api_key or os.getenv("AMAP_KEY", "")
        if not self.api_key:
            logger.warning("AMAP_KEY 未设置，POI检索功能不可用")

    @property
    def available(self) -> bool:
        return bool(self.api_key)

    def search_nearby(
        self,
        latitude: float,
        longitude: float,
        keywords: Optional[str] = None,
        poi_types: Optional[str] = None,
        radius: int = 3000,
        limit: int = 5,
    ) -> List[POIResult]:
        """周边检索"""
        if not self.available:
            return []

        params: Dict[str, Any] = {
            "key": self.api_key,
            "location": f"{longitude},{latitude}",
            "radius": radius,
            "offset": limit,
            "page": 1,
            "extensions": "base",
            "output": "json",
        }
        if keywords:
            params["keywords"] = keywords
        if poi_types:
            params["types"] = poi_types

        try:
            resp = requests.get(self.NEARBY_API, params=params, timeout=5)
            data = resp.json()
            if data.get("status") != "1":
                logger.warning(f"高德POI检索失败: {data.get('info')}")
                return []
            return self._parse_pois(data.get("pois", []), latitude, longitude)
        except Exception as e:
            logger.error(f"POI检索异常: {e}")
            return []

    def search_text(
        self,
        keywords: str,
        city: Optional[str] = None,
        ref_lat: Optional[float] = None,
        ref_lng: Optional[float] = None,
        limit: int = 5,
    ) -> List[POIResult]:
        """关键词检索（高德地点搜索），用于周边无结果时在市内补充室内场馆。"""
        if not self.available or not keywords:
            return []

        params: Dict[str, Any] = {
            "key": self.api_key,
            "keywords": keywords,
            "offset": limit,
            "page": 1,
            "extensions": "base",
            "output": "json",
        }
        if city:
            params["city"] = city
            params["citylimit"] = "true"

        try:
            resp = requests.get(self.TEXT_API, params=params, timeout=8)
            data = resp.json()
            if data.get("status") != "1":
                logger.warning(f"高德关键词检索失败: {data.get('info')}")
                return []
            pois = data.get("pois") or []
            ref_la = ref_lat if ref_lat is not None else 0.0
            ref_lo = ref_lng if ref_lng is not None else 0.0
            if ref_lat is None or ref_lng is None:
                parsed: List[POIResult] = []
                for poi in pois:
                    try:
                        loc = poi.get("location", "")
                        if not loc or "," not in loc:
                            continue
                        lng_str, lat_str = loc.split(",")
                        lat = float(lat_str)
                        lng = float(lng_str)
                        parsed.append(
                            POIResult(
                                poi_id=poi.get("id", ""),
                                name=poi.get("name", ""),
                                address=poi.get("address", "") if isinstance(poi.get("address"), str) else "",
                                latitude=lat,
                                longitude=lng,
                                city=poi.get("cityname", ""),
                                district=poi.get("adname", ""),
                                type_name=poi.get("type", ""),
                                distance=None,
                            )
                        )
                    except (ValueError, TypeError):
                        continue
                return parsed[:limit]
            return self._parse_pois(pois, ref_la, ref_lo)[:limit]
        except Exception as e:
            logger.error(f"关键词POI检索异常: {e}")
            return []

    def search_for_exercise(
        self,
        latitude: float,
        longitude: float,
        exercise_type: str = "walking",
        radius: int = 3000,
        limit: int = 3,
        keywords_override: Optional[List[str]] = None,
        poi_types_override: Optional[str] = None,
    ) -> List[POIResult]:
        """根据运动类型检索附近适合的运动地点"""
        keywords_list = keywords_override or EXERCISE_TYPE_TO_POI_KEYWORDS.get(exercise_type, ["公园", "步道", "广场"])
        poi_types = poi_types_override or EXERCISE_TYPE_TO_POI_TYPES.get(exercise_type)

        all_results: List[POIResult] = []
        seen_ids: set = set()

        for kw in keywords_list:
            results = self.search_nearby(
                latitude=latitude,
                longitude=longitude,
                keywords=kw,
                poi_types=poi_types,
                radius=radius,
                limit=limit,
            )
            for r in results:
                if r.poi_id not in seen_ids:
                    seen_ids.add(r.poi_id)
                    all_results.append(r)

        all_results.sort(key=lambda x: x.distance or float("inf"))
        return all_results[:limit]

    def search_diverse_for_plan(
        self,
        latitude: float,
        longitude: float,
        items: List[Dict[str, Any]],
        radius: int = 5000,
    ) -> List[Dict[str, Any]]:
        """为运动计划的多个节点批量检索POI，保证地点多样性。

        Args:
            latitude, longitude: 用户位置
            items: LLM生成的items列表（含placeName, placeType等）
            radius: 搜索半径（米）

        Returns:
            增强后的items列表，每个item新增place字段
        """
        if not self.available:
            return items

        used_poi_ids: set = set()
        used_keyword_tags: set = set()
        enriched = []

        for item in items:
            exercise_type = (item.get("placeType") or "walking").lower()
            keywords_hint = item.get("poi_keywords") if isinstance(item.get("poi_keywords"), list) else None
            poi_types_hint = item.get("poi_types") if isinstance(item.get("poi_types"), str) else None

            candidates = self.search_for_exercise(
                latitude=latitude,
                longitude=longitude,
                exercise_type=exercise_type,
                radius=radius,
                limit=8,
                keywords_override=keywords_hint,
                poi_types_override=poi_types_hint,
            )

            chosen = self._choose_best_candidate(
                candidates,
                used_poi_ids=used_poi_ids,
                keywords=keywords_hint,
                used_keyword_tags=used_keyword_tags,
            )

            if chosen:
                used_poi_ids.add(chosen.poi_id)
                if keywords_hint:
                    used_keyword_tags.add(keywords_hint[0])
                item["place"] = chosen.to_dict()
                item["placeName"] = chosen.name
            else:
                item["place"] = None

            enriched.append(item)

        return enriched

    def _parse_pois(
        self, pois: list, ref_lat: float, ref_lng: float
    ) -> List[POIResult]:
        results = []
        for poi in pois:
            try:
                loc = poi.get("location", "")
                if not loc or "," not in loc:
                    continue
                lng_str, lat_str = loc.split(",")
                lat = float(lat_str)
                lng = float(lng_str)
                dist = _haversine(ref_lat, ref_lng, lat, lng)
                results.append(
                    POIResult(
                        poi_id=poi.get("id", ""),
                        name=poi.get("name", ""),
                        address=poi.get("address", "") if isinstance(poi.get("address"), str) else "",
                        latitude=lat,
                        longitude=lng,
                        city=poi.get("cityname", ""),
                        district=poi.get("adname", ""),
                        type_name=poi.get("type", ""),
                        distance=round(dist, 1),
                    )
                )
            except (ValueError, TypeError):
                continue
        return results


    def _choose_best_candidate(
        self,
        candidates: List[POIResult],
        used_poi_ids: set,
        keywords: Optional[List[str]] = None,
        used_keyword_tags: Optional[set] = None,
    ) -> Optional[POIResult]:
        if not candidates:
            return None

        filtered = [c for c in candidates if c.poi_id not in used_poi_ids]
        if not filtered:
            filtered = candidates

        scored = []
        for cand in filtered:
            score = 0.0
            name = cand.name or ""
            type_name = cand.type_name or ""

            if keywords:
                keyword_hit = any(k in name or k in type_name for k in keywords)
                if keyword_hit:
                    score += 10.0
                else:
                    score -= 5.0

                if used_keyword_tags and keywords and keywords[0] in used_keyword_tags:
                    score -= 2.0

            if cand.distance is not None:
                score -= min(cand.distance / 1000.0, 10.0)

            # Add simple random noise for diversity across requests
            score += random.uniform(-0.5, 0.5)

            scored.append((score, cand))

        scored.sort(key=lambda x: x[0], reverse=True)

        # Pick randomly from the top contenders if they are close in score
        if scored:
            top_score = scored[0][0]
            top_cands = [c for s, c in scored if s >= top_score - 2.0]
            if len(top_cands) > 0:
                return random.choice(top_cands)
            return scored[0][1]

        return None


_singleton: Optional[POIService] = None


def get_poi_service() -> POIService:
    global _singleton
    if _singleton is None:
        _singleton = POIService()
    return _singleton
