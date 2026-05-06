"""
运动消耗知识库 RAG 服务（LangChain 风格）。
"""

import json
import logging
import os
from typing import Any, Dict, List, Optional

from langchain_chroma import Chroma

from app.services.embedding_service import get_embedding_service

logger = logging.getLogger(__name__)

EXERCISE_COLLECTION = "exercise_knowledge"
EXERCISE_DATA_DIR = os.path.join(
    os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__)))),
    "data",
    "exercise_knowledge",
)
DEFAULT_EXERCISE_DATA_FILE = os.path.join(EXERCISE_DATA_DIR, "exercise_mets_data.json")
PERSIST_DIR = os.path.join(os.path.dirname(EXERCISE_DATA_DIR), "chroma_db")


class ExerciseRAGService:
    def __init__(self, vector_store: Optional[Chroma] = None, embedding_service=None, persist_directory: Optional[str] = None):
        self._embedding_service = embedding_service or get_embedding_service()
        self._persist_directory = persist_directory or PERSIST_DIR
        self._vector_store = vector_store or Chroma(
            collection_name=EXERCISE_COLLECTION,
            embedding_function=self._embedding_service,
            persist_directory=self._persist_directory,
            collection_metadata={"hnsw:space": "cosine"},
        )

    def _is_populated(self) -> bool:
        try:
            return self._vector_store._collection.count() > 0
        except Exception:
            return False

    def load_exercise_data(self, data_file: Optional[str] = None) -> List[Dict]:
        file_path = data_file or DEFAULT_EXERCISE_DATA_FILE
        if not os.path.exists(file_path):
            return []
        with open(file_path, "r", encoding="utf-8") as f:
            return json.load(f)

    def _exercise_to_text(self, exercise: Dict) -> str:
        intensity_cn = {"light": "低强度", "moderate": "中等强度", "vigorous": "高强度"}.get(
            exercise.get("intensity", ""), exercise.get("intensity", "")
        )
        parts = [f"运动名称：{exercise.get('exercise_name', '')}"]
        if exercise.get("aliases"):
            parts.append(f"别名：{'、'.join(exercise['aliases'])}")
        if exercise.get("category"):
            parts.append(f"分类：{exercise['category']}")
        parts.append(f"METs值：{exercise.get('mets', 0)}")
        parts.append(f"强度：{intensity_cn}")
        if exercise.get("description"):
            parts.append(f"描述：{exercise['description']}")
        if exercise.get("suitable_for"):
            parts.append(f"适合：{'、'.join(exercise['suitable_for'])}")
        return "。".join(parts)

    def _exercise_to_metadata(self, exercise: Dict) -> Dict[str, Any]:
        return {
            "exercise_name": exercise.get("exercise_name", ""),
            "aliases": json.dumps(exercise.get("aliases", []), ensure_ascii=False),
            "category": exercise.get("category", ""),
            "mets": float(exercise.get("mets", 0)),
            "intensity": exercise.get("intensity", ""),
            "description": exercise.get("description", ""),
            "suitable_for": json.dumps(exercise.get("suitable_for", []), ensure_ascii=False),
        }

    def build_knowledge_base(self, data_file: Optional[str] = None, force_rebuild: bool = False) -> int:
        if force_rebuild:
            self._vector_store.delete_collection()
            self._vector_store = Chroma(
                collection_name=EXERCISE_COLLECTION,
                embedding_function=self._embedding_service,
                persist_directory=self._persist_directory,
                collection_metadata={"hnsw:space": "cosine"},
            )
        elif self._is_populated():
            return self._vector_store._collection.count()

        exercises = self.load_exercise_data(data_file)
        if not exercises:
            return 0

        texts = [self._exercise_to_text(ex) for ex in exercises]
        metadatas = [self._exercise_to_metadata(ex) for ex in exercises]
        self._vector_store.add_texts(texts=texts, metadatas=metadatas)
        return len(texts)

    def ensure_initialized(self, data_file: Optional[str] = None) -> bool:
        return self._is_populated() or self.build_knowledge_base(data_file=data_file) > 0

    def search_exercise(self, query: str, top_k: int = 3) -> List[Dict[str, Any]]:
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

    def get_exercise_mets_from_rag(self, exercise_query: str, max_distance: float = 1.5) -> Dict[str, Any]:
        if not exercise_query or not exercise_query.strip():
            return self._empty_result()
        results = self.search_exercise(exercise_query, top_k=1)
        if not results or results[0].get("distance", float("inf")) > max_distance:
            return self._empty_result()
        meta = results[0].get("metadata", {})
        return {
            "found": True,
            "exercise_name": meta.get("exercise_name", ""),
            "mets": float(meta.get("mets", 0)),
            "intensity": meta.get("intensity", ""),
            "category": meta.get("category", ""),
            "description": meta.get("description", ""),
            "distance": results[0]["distance"],
            "source": "rag",
        }

    def get_all_exercise_names(self) -> List[str]:
        return [ex.get("exercise_name", "") for ex in self.load_exercise_data() if ex.get("exercise_name")]

    def get_knowledge_base_stats(self) -> Dict[str, Any]:
        try:
            return {"exists": True, "row_count": self._vector_store._collection.count()}
        except Exception:
            return {"exists": False, "row_count": 0}

    def rebuild_knowledge_base(self, data_file: Optional[str] = None) -> int:
        return self.build_knowledge_base(data_file=data_file, force_rebuild=True)

    @staticmethod
    def _empty_result() -> Dict[str, Any]:
        return {
            "found": False,
            "exercise_name": "",
            "mets": 0.0,
            "intensity": "",
            "category": "",
            "description": "",
            "distance": float("inf"),
            "source": "",
        }


_default_instance: Optional[ExerciseRAGService] = None


def get_exercise_rag_service() -> ExerciseRAGService:
    global _default_instance
    if _default_instance is None:
        _default_instance = ExerciseRAGService()
    return _default_instance
