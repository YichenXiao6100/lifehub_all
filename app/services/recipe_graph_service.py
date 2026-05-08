"""
菜谱知识图谱 RAG 服务（LangChain 风格）。
"""

import json
import logging
import os
from typing import Any, Dict, List, Optional

from app.services.embedding_service import get_embedding_service
from app.services.vector_service import get_vector_service

logger = logging.getLogger(__name__)

RECIPE_GRAPH_COLLECTION = "recipe_knowledge_graph"
RECIPE_DATA_DIR = os.path.join(
    os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__)))),
    "data",
    "recipe_knowledge",
)
DEFAULT_RECIPE_DATA_FILE = os.path.join(RECIPE_DATA_DIR, "recipe_ingredient_allergen.json")
PERSIST_DIR = os.path.join(os.path.dirname(RECIPE_DATA_DIR), "chroma_db")


class RecipeGraphService:
    def __init__(self, vector_store=None, embedding_service=None, persist_directory: Optional[str] = None):
        self._embedding_service = embedding_service or get_embedding_service()
        self._persist_directory = persist_directory or PERSIST_DIR
        self._vector_service = get_vector_service(self._persist_directory)
        self._vector_store = vector_store or self._create_store()

    def _create_store(self, force_new: bool = False):
        return self._vector_service.get_store(
            RECIPE_GRAPH_COLLECTION,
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

    def load_recipe_data(self, data_file: Optional[str] = None) -> List[Dict]:
        file_path = data_file or DEFAULT_RECIPE_DATA_FILE
        if not os.path.exists(file_path):
            return []
        with open(file_path, "r", encoding="utf-8") as f:
            return json.load(f)

    def _recipe_to_text(self, recipe: Dict) -> str:
        parts = [f"菜品名称：{recipe.get('dish_name', '')}"]
        if recipe.get("aliases"):
            parts.append(f"别名：{'、'.join(recipe['aliases'])}")
        if recipe.get("ingredients"):
            parts.append(f"配料：{'、'.join(recipe['ingredients'])}")
        allergens = recipe.get("allergens", {})
        if allergens:
            allergen_parts = []
            for code, info in allergens.items():
                if isinstance(info, dict):
                    allergen_parts.append(
                        f"{code}({'直接' if info.get('direct', False) else '隐性'}，"
                        f"来源：{info.get('ingredient', '')}，{info.get('note', '')})"
                    )
            if allergen_parts:
                parts.append(f"过敏原：{'；'.join(allergen_parts)}")
        if recipe.get("hidden_allergen_notes"):
            parts.append(f"隐性过敏原说明：{recipe['hidden_allergen_notes']}")
        return "。".join(parts)

    def _recipe_to_metadata(self, recipe: Dict) -> Dict[str, Any]:
        allergens = recipe.get("allergens", {})
        return {
            "dish_name": recipe.get("dish_name", ""),
            "aliases": json.dumps(recipe.get("aliases", []), ensure_ascii=False),
            "ingredients": json.dumps(recipe.get("ingredients", []), ensure_ascii=False),
            "allergen_codes": json.dumps(list(allergens.keys()) if allergens else [], ensure_ascii=False),
            "direct_allergen_codes": json.dumps(
                [c for c, i in allergens.items() if isinstance(i, dict) and i.get("direct", False)],
                ensure_ascii=False,
            ),
            "hidden_allergen_codes": json.dumps(
                [c for c, i in allergens.items() if isinstance(i, dict) and not i.get("direct", False)],
                ensure_ascii=False,
            ),
            "hidden_allergen_notes": recipe.get("hidden_allergen_notes", ""),
            "allergen_count": len(allergens),
        }

    def build_knowledge_base(self, data_file: Optional[str] = None, force_rebuild: bool = False) -> int:
        if force_rebuild:
            self._vector_store.delete_collection()
            self._vector_store = self._create_store(force_new=True)
        elif self._is_populated():
            return self._vector_store._collection.count()

        recipes = self.load_recipe_data(data_file)
        if not recipes:
            return 0

        texts = [self._recipe_to_text(r) for r in recipes]
        metadatas = [self._recipe_to_metadata(r) for r in recipes]
        self._vector_store.add_texts(texts=texts, metadatas=metadatas)
        return len(texts)

    def ensure_initialized(self, data_file: Optional[str] = None) -> bool:
        return self._is_populated() or self.build_knowledge_base(data_file=data_file) > 0

    def search_recipe(self, query: str, top_k: int = 3) -> List[Dict[str, Any]]:
        if not query or not query.strip() or not self.ensure_initialized():
            return []
        results = self._vector_store.similarity_search_with_score(query, k=top_k)
        return [
            {
                "id": doc.metadata.get("id", ""),
                "distance": float(score),
                "text": doc.page_content,
                "metadata": doc.metadata,
            }
            for doc, score in results
        ]

    def get_allergen_context(self, food_name: str, top_k: int = 3, max_distance: float = 1.2) -> Dict[str, Any]:
        results = [r for r in self.search_recipe(food_name, top_k=top_k) if r.get("distance", float("inf")) <= max_distance]
        if not results:
            return self._empty_allergen_context()

        matched_recipes, all_allergen_codes, direct_allergens, hidden_allergens, reasoning_parts = [], set(), {}, {}, []
        for item in results:
            meta = item.get("metadata", {})
            try:
                allergen_codes = json.loads(meta.get("allergen_codes", "[]"))
                direct_codes = json.loads(meta.get("direct_allergen_codes", "[]"))
                hidden_codes = json.loads(meta.get("hidden_allergen_codes", "[]"))
                ingredients = json.loads(meta.get("ingredients", "[]"))
            except (json.JSONDecodeError, TypeError):
                allergen_codes, direct_codes, hidden_codes, ingredients = [], [], [], []

            matched_recipes.append({
                "dish_name": meta.get("dish_name", ""),
                "distance": item.get("distance", float("inf")),
                "allergen_codes": allergen_codes,
                "ingredients": ingredients,
            })
            all_allergen_codes.update(allergen_codes)
            for code in direct_codes:
                direct_allergens.setdefault(code, {"source_dish": meta.get("dish_name", ""), "confidence": "high"})
            for code in hidden_codes:
                hidden_allergens.setdefault(code, {"source_dish": meta.get("dish_name", ""), "confidence": "medium"})
            if meta.get("hidden_allergen_notes"):
                reasoning_parts.append(f"参考菜品[{meta.get('dish_name', '')}]：{meta.get('hidden_allergen_notes')}")

        return {
            "matched_recipes": matched_recipes,
            "all_allergen_codes": list(all_allergen_codes),
            "direct_allergens": direct_allergens,
            "hidden_allergens": hidden_allergens,
            "reasoning_text": "知识图谱过敏原推理：\n" + "\n".join(reasoning_parts) if reasoning_parts else "",
        }

    def get_recipe_with_citations(
        self,
        food_name: str,
        top_k: int = 3,
        max_distance: float = 1.2,
    ) -> tuple[str, List[Dict[str, Any]]]:
        """返回菜谱知识图谱上下文与引用来源。"""
        results = [
            r for r in self.search_recipe(food_name, top_k=top_k)
            if r.get("distance", float("inf")) <= max_distance
        ]
        if not results:
            return "", []

        parts = ["以下是菜谱知识图谱中的相关参考信息："]
        citations: List[Dict[str, Any]] = []
        for i, item in enumerate(results, 1):
            meta = item.get("metadata", {})
            try:
                ingredients = json.loads(meta.get("ingredients", "[]"))
                allergen_codes = json.loads(meta.get("allergen_codes", "[]"))
                direct_codes = json.loads(meta.get("direct_allergen_codes", "[]"))
                hidden_codes = json.loads(meta.get("hidden_allergen_codes", "[]"))
            except (json.JSONDecodeError, TypeError):
                ingredients, allergen_codes, direct_codes, hidden_codes = [], [], [], []

            parts.append(
                f"\n参考{i}：{meta.get('dish_name', '')}\n"
                f"  配料：{'、'.join(ingredients) if ingredients else '未知'}\n"
                f"  过敏原代码：{'、'.join(allergen_codes) if allergen_codes else '未标注'}"
            )
            if meta.get("hidden_allergen_notes"):
                parts.append(f"  隐性过敏原说明：{meta.get('hidden_allergen_notes')}")

            citations.append(
                {
                    "source": "菜谱知识图谱",
                    "entry": meta.get("dish_name", ""),
                    "ingredients": ingredients,
                    "allergen_codes": allergen_codes,
                    "direct_allergen_codes": direct_codes,
                    "hidden_allergen_codes": hidden_codes,
                    "hidden_allergen_notes": meta.get("hidden_allergen_notes", ""),
                    "distance": float(item.get("distance", float("inf"))),
                }
            )

        parts.append("\n请优先根据上述图谱信息判断潜在过敏原与配料风险。")
        return "\n".join(parts), citations

    def get_hidden_allergens_for_dish(self, food_name: str, max_distance: float = 0.8) -> List[Dict[str, Any]]:
        context = self.get_allergen_context(food_name, top_k=2, max_distance=max_distance)
        return [
            {"code": code, "source_dish": info.get("source_dish", ""), "confidence": info.get("confidence", "medium")}
            for code, info in context.get("hidden_allergens", {}).items()
        ]

    def get_full_allergen_detail(self, food_name: str, max_distance: float = 0.8) -> Dict[str, Any]:
        results = self.search_recipe(food_name, top_k=1)
        if not results or results[0].get("distance", float("inf")) > max_distance:
            return self._empty_allergen_detail()
        meta = results[0].get("metadata", {})
        try:
            allergen_codes = json.loads(meta.get("allergen_codes", "[]"))
            direct_codes = json.loads(meta.get("direct_allergen_codes", "[]"))
            hidden_codes = json.loads(meta.get("hidden_allergen_codes", "[]"))
            ingredients = json.loads(meta.get("ingredients", "[]"))
        except (json.JSONDecodeError, TypeError):
            allergen_codes, direct_codes, hidden_codes, ingredients = [], [], [], []
        return {
            "matched": True,
            "dish_name": meta.get("dish_name", ""),
            "distance": results[0].get("distance", float("inf")),
            "ingredients": ingredients,
            "allergen_codes": allergen_codes,
            "direct_allergen_codes": direct_codes,
            "hidden_allergen_codes": hidden_codes,
            "hidden_allergen_notes": meta.get("hidden_allergen_notes", ""),
        }

    def get_knowledge_base_stats(self) -> Dict[str, Any]:
        try:
            return {"exists": True, "row_count": self._vector_store._collection.count()}
        except Exception:
            return {"exists": False, "row_count": 0}

    def rebuild_knowledge_base(self, data_file: Optional[str] = None) -> int:
        return self.build_knowledge_base(data_file=data_file, force_rebuild=True)

    def add_recipe_knowledge(self, recipe_data: Dict) -> Optional[str]:
        if not self.ensure_initialized():
            return None
        result = self._vector_store.add_texts(
            [self._recipe_to_text(recipe_data)],
            metadatas=[self._recipe_to_metadata(recipe_data)],
        )
        return result[0] if result else None

    @staticmethod
    def _empty_allergen_context() -> Dict[str, Any]:
        return {"matched_recipes": [], "all_allergen_codes": [], "direct_allergens": {}, "hidden_allergens": {}, "reasoning_text": ""}

    @staticmethod
    def _empty_allergen_detail() -> Dict[str, Any]:
        return {
            "matched": False,
            "dish_name": "",
            "distance": float("inf"),
            "ingredients": [],
            "allergen_codes": [],
            "direct_allergen_codes": [],
            "hidden_allergen_codes": [],
            "hidden_allergen_notes": "",
        }


_default_instance: Optional[RecipeGraphService] = None


def get_recipe_graph_service() -> RecipeGraphService:
    global _default_instance
    if _default_instance is None:
        _default_instance = RecipeGraphService()
    return _default_instance
