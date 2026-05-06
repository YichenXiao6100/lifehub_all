"""
向量数据库服务。
"""

import logging
import os
import uuid
from typing import Any, Dict, List, Optional

from app.utils.runtime_env import configure_runtime_environment

logger = logging.getLogger(__name__)

DEFAULT_DB_PATH = os.path.join(
    os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__)))),
    "data",
    "chroma_db",
)
DEFAULT_DIMENSION = 1024
DEFAULT_METRIC_TYPE = "cosine"


class VectorService:
    def __init__(self, db_path: Optional[str] = None):
        self._db_path = db_path or DEFAULT_DB_PATH
        self._client = None
        self._collection_dims: Dict[str, int] = {}

    def _ensure_client(self):
        if self._client is not None:
            return
        configure_runtime_environment()
        import chromadb
        from chromadb.config import Settings

        os.makedirs(self._db_path, exist_ok=True)
        self._client = chromadb.PersistentClient(
            path=self._db_path,
            settings=Settings(anonymized_telemetry=False),
        )

    def create_collection(
        self,
        collection_name: str,
        dimension: int = DEFAULT_DIMENSION,
        metric_type: str = DEFAULT_METRIC_TYPE,
        description: str = "",
    ) -> bool:
        self._ensure_client()
        chroma_metric = metric_type.lower() if metric_type.lower() in ("cosine", "l2", "ip") else "cosine"
        self._client.get_or_create_collection(
            name=collection_name,
            metadata={
                "hnsw:space": chroma_metric,
                "dimension": dimension,
                "description": description or f"LifeHub RAG 集合: {collection_name}",
            },
        )
        self._collection_dims[collection_name] = dimension
        return True

    def drop_collection(self, collection_name: str) -> bool:
        self._ensure_client()
        if not self.has_collection(collection_name):
            return True
        self._client.delete_collection(collection_name)
        self._collection_dims.pop(collection_name, None)
        return True

    def has_collection(self, collection_name: str) -> bool:
        self._ensure_client()
        return collection_name in [c.name for c in self._client.list_collections()]

    def list_collections(self) -> List[str]:
        self._ensure_client()
        return [c.name for c in self._client.list_collections()]

    def insert(
        self,
        collection_name: str,
        vectors: List[List[float]],
        texts: List[str],
        metadatas: Optional[List[Dict[str, Any]]] = None,
    ) -> List[str]:
        if len(vectors) != len(texts):
            raise ValueError(f"向量数量({len(vectors)})与文本数量({len(texts)})不一致")
        if metadatas is not None and len(metadatas) != len(vectors):
            raise ValueError(f"元数据数量({len(metadatas)})与向量数量({len(vectors)})不一致")

        self._ensure_client()
        collection = self._client.get_collection(collection_name)
        ids = [str(uuid.uuid4()) for _ in range(len(vectors))]

        import json

        safe_metadatas = []
        if metadatas is None:
            safe_metadatas = [{"_raw": "{}"} for _ in range(len(vectors))]
        else:
            for meta in metadatas:
                safe_meta = {}
                for k, v in meta.items():
                    safe_meta[k] = v if isinstance(v, (str, int, float, bool)) else json.dumps(v, ensure_ascii=False)
                if not safe_meta:
                    safe_meta["_raw"] = "{}"
                safe_metadatas.append(safe_meta)

        collection.add(ids=ids, embeddings=vectors, documents=texts, metadatas=safe_metadatas)
        return ids

    def insert_single(self, collection_name: str, vector: List[float], text: str, metadata: Optional[Dict[str, Any]] = None) -> str:
        ids = self.insert(collection_name, [vector], [text], [metadata or {}])
        return ids[0] if ids else ""

    def search(
        self,
        collection_name: str,
        query_vector: List[float],
        top_k: int = 5,
        filter_expr: Optional[Dict] = None,
        output_fields: Optional[List[str]] = None,
    ) -> List[Dict[str, Any]]:
        self._ensure_client()
        collection = self._client.get_collection(collection_name)
        kwargs = {
            "query_embeddings": [query_vector],
            "n_results": top_k,
            "include": ["documents", "metadatas", "distances"],
        }
        if filter_expr and isinstance(filter_expr, dict):
            kwargs["where"] = filter_expr
        results = collection.query(**kwargs)

        parsed = []
        if results and results.get("ids"):
            ids_list = results["ids"][0]
            docs = results.get("documents", [[]])[0]
            metas = results.get("metadatas", [[]])[0]
            dists = results.get("distances", [[]])[0]
            for i, doc_id in enumerate(ids_list):
                meta = metas[i] if i < len(metas) else {}
                if meta and meta.get("_raw") == "{}":
                    meta = {}
                parsed.append(
                    {
                        "id": doc_id,
                        "distance": dists[i] if i < len(dists) else None,
                        "text": docs[i] if i < len(docs) else "",
                        "metadata": meta,
                    }
                )
        return parsed

    def delete_by_ids(self, collection_name: str, ids: List[str]) -> bool:
        self._ensure_client()
        self._client.get_collection(collection_name).delete(ids=ids)
        return True

    def delete_by_filter(self, collection_name: str, filter_expr: Dict) -> bool:
        self._ensure_client()
        self._client.get_collection(collection_name).delete(where=filter_expr)
        return True

    def get_collection_stats(self, collection_name: str) -> Dict[str, Any]:
        self._ensure_client()
        if not self.has_collection(collection_name):
            return {"exists": False, "row_count": 0}
        return {"exists": True, "row_count": self._client.get_collection(collection_name).count()}

    def get_service_info(self) -> Dict[str, Any]:
        return {
            "db_path": self._db_path,
            "connected": self._client is not None,
            "backend": "chromadb",
            "collections": self.list_collections() if self._client else [],
        }

    def close(self):
        self._client = None
        self._collection_dims.clear()


_default_instance: Optional[VectorService] = None


def get_vector_service(db_path: Optional[str] = None) -> VectorService:
    global _default_instance
    if _default_instance is None:
        _default_instance = VectorService(db_path=db_path)
    return _default_instance
