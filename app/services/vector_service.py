"""
向量数据库服务（LangChain Chroma）。
"""

import logging
import os
from typing import Any, Dict, List, Optional, Tuple

from langchain_chroma import Chroma

from app.services.embedding_service import get_embedding_service
from app.utils.runtime_env import configure_runtime_environment

logger = logging.getLogger(__name__)

DEFAULT_DB_PATH = os.path.join(
    os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__)))),
    "data",
    "chroma_db",
)
DEFAULT_METRIC_TYPE = "cosine"


class VectorService:
    def __init__(self, db_path: Optional[str] = None, embedding_service=None):
        self._db_path = db_path or DEFAULT_DB_PATH
        self._embedding_service = embedding_service or get_embedding_service()
        self._client = None
        self._stores: Dict[Tuple[str, str], Chroma] = {}

    def _ensure_client(self):
        if self._client is not None:
            return
        configure_runtime_environment()
        import chromadb

        os.makedirs(self._db_path, exist_ok=True)
        self._client = chromadb.PersistentClient(path=self._db_path)

    def _store_key(self, collection_name: str, persist_directory: str) -> Tuple[str, str]:
        return (collection_name, persist_directory)

    def get_store(
        self,
        collection_name: str,
        embedding_service=None,
        persist_directory: Optional[str] = None,
        metric_type: str = DEFAULT_METRIC_TYPE,
        description: str = "",
        force_new: bool = False,
    ) -> Chroma:
        persist_directory = persist_directory or self._db_path
        key = self._store_key(collection_name, persist_directory)
        if not force_new and key in self._stores:
            return self._stores[key]

        if force_new and key in self._stores:
            self._stores.pop(key, None)

        chroma_metric = metric_type.lower() if metric_type.lower() in ("cosine", "l2", "ip") else "cosine"
        store = Chroma(
            collection_name=collection_name,
            embedding_function=embedding_service or self._embedding_service,
            persist_directory=persist_directory,
            collection_metadata={
                "hnsw:space": chroma_metric,
                "description": description or f"LifeHub RAG 集合: {collection_name}",
            },
        )
        if force_new:
            store.reset_collection()
        self._stores[key] = store
        return store

    def create_collection(
        self,
        collection_name: str,
        metric_type: str = DEFAULT_METRIC_TYPE,
        description: str = "",
    ) -> bool:
        self.get_store(collection_name, metric_type=metric_type, description=description)
        return True

    def drop_collection(self, collection_name: str) -> bool:
        self._ensure_client()
        if not self.has_collection(collection_name):
            return True
        self._client.delete_collection(collection_name)
        for key in list(self._stores.keys()):
            if key[0] == collection_name:
                self._stores.pop(key, None)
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
        texts: List[str],
        metadatas: Optional[List[Dict[str, Any]]] = None,
        embedding_service=None,
        persist_directory: Optional[str] = None,
    ) -> List[str]:
        store = self.get_store(
            collection_name,
            embedding_service=embedding_service,
            persist_directory=persist_directory,
        )
        return store.add_texts(texts=texts, metadatas=metadatas)

    def insert_single(
        self,
        collection_name: str,
        text: str,
        metadata: Optional[Dict[str, Any]] = None,
        embedding_service=None,
        persist_directory: Optional[str] = None,
    ) -> str:
        ids = self.insert(
            collection_name,
            texts=[text],
            metadatas=[metadata or {}],
            embedding_service=embedding_service,
            persist_directory=persist_directory,
        )
        return ids[0] if ids else ""

    def search(
        self,
        collection_name: str,
        query_text: str,
        top_k: int = 5,
        persist_directory: Optional[str] = None,
        embedding_service=None,
    ) -> List[Dict[str, Any]]:
        store = self.get_store(
            collection_name,
            embedding_service=embedding_service,
            persist_directory=persist_directory,
        )
        results = store.similarity_search_with_score(query_text, k=top_k)
        parsed = []
        for doc, score in results:
            parsed.append(
                {
                    "id": doc.metadata.get("id", ""),
                    "distance": float(score),
                    "text": doc.page_content,
                    "metadata": doc.metadata,
                }
            )
        return parsed

    def delete_by_ids(self, collection_name: str, ids: List[str], persist_directory: Optional[str] = None) -> bool:
        store = self.get_store(collection_name, persist_directory=persist_directory)
        store._collection.delete(ids=ids)
        return True

    def delete_by_filter(self, collection_name: str, filter_expr: Dict, persist_directory: Optional[str] = None) -> bool:
        store = self.get_store(collection_name, persist_directory=persist_directory)
        store._collection.delete(where=filter_expr)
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
            "backend": "langchain_chroma",
            "collections": self.list_collections() if self._client else [],
        }

    def close(self):
        self._client = None
        self._stores.clear()


_default_instance: Optional[VectorService] = None


def get_vector_service(db_path: Optional[str] = None) -> VectorService:
    global _default_instance
    if _default_instance is None:
        _default_instance = VectorService(db_path=db_path)
    return _default_instance
