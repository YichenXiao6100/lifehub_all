"""
营养知识库 RAG 服务（LangChain 风格）。
"""

import json
import logging
import os
from typing import Any, Dict, List, Optional

from app.services.embedding_service import get_embedding_service
from app.services.vector_service import get_vector_service

logger = logging.getLogger(__name__)

NUTRITION_COLLECTION = "nutrition_knowledge"
KNOWLEDGE_DATA_DIR = os.path.join(
    os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__)))),
    "data",
    "nutrition_knowledge",
)
DEFAULT_DATA_FILE = os.path.join(KNOWLEDGE_DATA_DIR, "chinese_food_composition.json")
PERSIST_DIR = os.path.join(os.path.dirname(KNOWLEDGE_DATA_DIR), "chroma_db")


class NutritionRAGService:
    def __init__(self, vector_store=None, embedding_service=None, persist_directory: Optional[str] = None):
        self._embedding_service = embedding_service or get_embedding_service()
        self._persist_directory = persist_directory or PERSIST_DIR
        self._vector_service = get_vector_service(self._persist_directory)
        self._vector_store = vector_store or self._create_store()

    def _create_store(self, force_new: bool = False):
        return self._vector_service.get_store(
            NUTRITION_COLLECTION,
            embedding_service=self._embedding_service,
            persist_directory=self._persist_directory,
            metric_type="cosine",
            force_new=force_new,
        )

    def _is_populated(self) -> bool:
        try:
            return self._vector_store._collection.count() > 0
        except Exception:
            return False

    def load_knowledge_data(self, data_file: Optional[str] = None) -> List[Dict]:
        file_path = data_file or DEFAULT_DATA_FILE
        if not os.path.exists(file_path):
            return []
        with open(file_path, "r", encoding="utf-8") as f:
            return json.load(f)

    def _food_to_text(self, food: Dict) -> str:
        parts = [f"食物名称：{food.get('food_name', '')}"]
        if food.get("aliases"):
            parts.append(f"别名：{'、'.join(food['aliases'])}")
        if food.get("category"):
            parts.append(f"分类：{food['category']}")
        per_100g = food.get("per_100g", {})
        if per_100g:
            items = []
            for key, label, unit in [
                ("calories", "热量", "千卡"),
                ("protein", "蛋白质", "g"),
                ("fat", "脂肪", "g"),
                ("carbs", "碳水化合物", "g"),
                ("fiber", "膳食纤维", "g"),
                ("sodium", "钠", "mg"),
                ("calcium", "钙", "mg"),
                ("iron", "铁", "mg"),
            ]:
                if key in per_100g:
                    items.append(f"{label}{per_100g[key]}{unit}")
            parts.append(f"每100g营养成分：{'，'.join(items)}")
        if food.get("common_serving"):
            parts.append(f"常见份量：{food['common_serving']}")
        if food.get("cooking_notes"):
            parts.append(f"备注：{food['cooking_notes']}")
        return "。".join(parts)

    def _food_to_metadata(self, food: Dict) -> Dict[str, Any]:
        per_100g = food.get("per_100g", {})
        return {
            "food_name": food.get("food_name", ""),
            "category": food.get("category", ""),
            "calories": float(per_100g.get("calories", 0)),
            "protein": float(per_100g.get("protein", 0)),
            "fat": float(per_100g.get("fat", 0)),
            "carbs": float(per_100g.get("carbs", 0)),
            "fiber": float(per_100g.get("fiber", 0)),
            "sodium": float(per_100g.get("sodium", 0)),
            "common_serving": food.get("common_serving", ""),
            "cooking_notes": food.get("cooking_notes", ""),
        }

    def build_knowledge_base(self, data_file: Optional[str] = None, force_rebuild: bool = False) -> int:
        if force_rebuild:
            self._vector_store.delete_collection()
            self._vector_store = self._create_store(force_new=True)
        elif self._is_populated():
            return self._vector_store._collection.count()

        foods = self.load_knowledge_data(data_file)
        if not foods:
            return 0

        texts = [self._food_to_text(food) for food in foods]
        metadatas = [self._food_to_metadata(food) for food in foods]
        self._vector_store.add_texts(texts=texts, metadatas=metadatas)
        return len(texts)

    def ensure_initialized(self, data_file: Optional[str] = None) -> bool:
        return self._is_populated() or self.build_knowledge_base(data_file=data_file) > 0

    def search_nutrition(self, query: str, top_k: int = 3) -> List[Dict[str, Any]]:
        if not query or not query.strip() or not self.ensure_initialized():
            return []
        docs_and_scores = self._vector_store.similarity_search_with_score(query, k=top_k)
        return [
            {
                "id": doc.metadata.get("id", ""),
                "distance": float(score),
                "text": doc.page_content,
                "metadata": doc.metadata,
            }
            for doc, score in docs_and_scores
        ]

    def get_nutrition_context(self, food_name: str, top_k: int = 3, max_distance: float = 0.4) -> str:
        results = [r for r in self.search_nutrition(food_name, top_k=top_k) if r.get("distance", float("inf")) <= max_distance]
        if not results:
            return ""

        parts = ["以下是《中国食物成分表》中的相关参考数据："]
        for i, item in enumerate(results, 1):
            meta = item.get("metadata", {})
            parts.append(
                f"\n参考{i}：{meta.get('food_name', '')}\n  每100g：热量{meta.get('calories', 0)}千卡，"
                f"蛋白质{meta.get('protein', 0)}g，脂肪{meta.get('fat', 0)}g，"
                f"碳水{meta.get('carbs', 0)}g，膳食纤维{meta.get('fiber', 0)}g，钠{meta.get('sodium', 0)}mg"
            )
            if meta.get("common_serving"):
                parts.append(f"  常见份量：{meta['common_serving']}")
            if meta.get("cooking_notes"):
                parts.append(f"  备注：{meta['cooking_notes']}")
        parts.append("\n请参考以上数据给出准确的营养分析。如果查询的菜品与参考数据不完全匹配，请根据参考数据进行合理估算，但不要编造不存在的数据。")
        return "\n".join(parts)

    def get_nutrition_with_citations(
        self,
        food_name: str,
        top_k: int = 3,
        max_distance: float = 0.4,
    ) -> tuple[str, List[Dict[str, Any]]]:
        """返回营养上下文与可直接展示的引用来源。"""
        results = [
            r for r in self.search_nutrition(food_name, top_k=top_k)
            if r.get("distance", float("inf")) <= max_distance
        ]
        if not results:
            return "", []

        parts = ["以下是《中国食物成分表》中的相关参考数据："]
        citations: List[Dict[str, Any]] = []

        for i, item in enumerate(results, 1):
            meta = item.get("metadata", {})
            calories = float(meta.get("calories", 0) or 0)
            protein = float(meta.get("protein", 0) or 0)
            fat = float(meta.get("fat", 0) or 0)
            carbs = float(meta.get("carbs", 0) or 0)
            fiber = float(meta.get("fiber", 0) or 0)
            sodium = float(meta.get("sodium", 0) or 0)

            parts.append(
                f"\n参考{i}：{meta.get('food_name', '')}\n  每100g：热量{calories}千卡，"
                f"蛋白质{protein}g，脂肪{fat}g，碳水{carbs}g，膳食纤维{fiber}g，钠{sodium}mg"
            )
            if meta.get("common_serving"):
                parts.append(f"  常见份量：{meta['common_serving']}")
            if meta.get("cooking_notes"):
                parts.append(f"  备注：{meta['cooking_notes']}")

            citations.append(
                {
                    "source": "中国食物成分表",
                    "entry": meta.get("food_name", ""),
                    "category": meta.get("category", ""),
                    "calories": calories,
                    "protein": protein,
                    "fat": fat,
                    "carbs": carbs,
                    "common_serving": meta.get("common_serving", ""),
                    "cooking_notes": meta.get("cooking_notes", ""),
                    "distance": float(item.get("distance", float("inf"))),
                }
            )

        parts.append(
            "\n请参考以上数据给出准确的营养分析。如果查询的菜品与参考数据不完全匹配，请根据参考数据进行合理估算，但不要编造不存在的数据。"
        )
        return "\n".join(parts), citations

    def get_knowledge_base_stats(self) -> Dict[str, Any]:
        try:
            return {"exists": True, "row_count": self._vector_store._collection.count()}
        except Exception:
            return {"exists": False, "row_count": 0}

    def rebuild_knowledge_base(self, data_file: Optional[str] = None) -> int:
        return self.build_knowledge_base(data_file=data_file, force_rebuild=True)

    def add_food_knowledge(self, food_data: Dict) -> Optional[str]:
        if not self.ensure_initialized():
            return None
        result = self._vector_store.add_texts(
            [self._food_to_text(food_data)],
            metadatas=[self._food_to_metadata(food_data)],
        )
        return result[0] if result else None


_default_instance: Optional[NutritionRAGService] = None


def get_nutrition_rag_service() -> NutritionRAGService:
    global _default_instance
    if _default_instance is None:
        _default_instance = NutritionRAGService()
    return _default_instance
