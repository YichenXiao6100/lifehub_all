"""
Phase 58 tests: verify RAG is wired into real service entry points.
"""

from app.models.food import AllergenCheckRequest
from app.services import food_service, trip_service
from app.services.mets_service import get_mets_service
from app.services.weather_service import WeatherService


def test_food_service_uses_rag_allergen_path(monkeypatch):
    called = {}

    def fail_legacy(*args, **kwargs):
        raise AssertionError("legacy keyword-only allergen path should not be used")

    def fake_rag(food_name, ingredients=None, user_allergens=None):
        called["food_name"] = food_name
        called["ingredients"] = ingredients
        called["user_allergens"] = user_allergens
        return {
            "food_name": food_name,
            "detected_allergens": [
                {
                    "code": "peanut",
                    "name": "花生",
                    "name_en": "Peanut",
                    "matched_keywords": [],
                    "confidence": "high",
                    "source": "rag",
                }
            ],
            "allergen_count": 1,
            "has_allergens": True,
            "warnings": [],
            "has_warnings": False,
            "rag_reasoning": "recipe graph hit",
            "detection_methods": {
                "keyword_count": 0,
                "rag_count": 1,
                "merged_count": 1,
            },
            "ingredients": ["花生"],
        }

    monkeypatch.setattr(food_service.allergen_service, "check_allergens", fail_legacy)
    monkeypatch.setattr(food_service.allergen_service, "check_allergens_with_rag", fake_rag)

    response = food_service.check_allergens(
        AllergenCheckRequest(
            food_name="宫保鸡丁",
            ingredients=["鸡胸肉", "花生"],
            user_allergens=["peanut"],
        )
    )

    assert called == {
        "food_name": "宫保鸡丁",
        "ingredients": ["鸡胸肉", "花生"],
        "user_allergens": ["peanut"],
    }
    assert response.code == 200
    assert response.data["rag_reasoning"] == "recipe graph hit"
    assert response.data["detected_allergens"][0]["source"] == "rag"


def test_trip_service_uses_rag_enabled_mets_singleton():
    singleton = get_mets_service()

    assert trip_service.mets_service is singleton
    assert trip_service.mets_service._exercise_rag_service is not None


def test_weather_service_uses_rag_enabled_mets_singleton():
    singleton = get_mets_service()
    service = WeatherService()

    assert service.mets_service is singleton
    assert service.mets_service._exercise_rag_service is not None
