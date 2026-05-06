"""
阿里 DashScope 嵌入服务（LangChain Embeddings 风格）。
"""

import logging
import os
from typing import List, Optional

import numpy as np
from langchain_core.embeddings import Embeddings
from langchain_community.embeddings import DashScopeEmbeddings

try:
    from app.utils.runtime_env import configure_runtime_environment
    configure_runtime_environment()
except ImportError:
    pass

logger = logging.getLogger(__name__)

DEFAULT_MODEL_NAME = "text-embedding-v4"
EMBEDDING_DIM = 1024


class EmbeddingService(Embeddings):
    """DashScope 嵌入，实现 LangChain Embeddings 协议。"""

    def __init__(self, model_name: str = DEFAULT_MODEL_NAME, device: Optional[str] = None):
        self._model_name = model_name
        self._device = device
        self._model: Optional[DashScopeEmbeddings] = None
        self._dim = EMBEDDING_DIM

    def _load_model(self):
        if self._model is not None:
            return
        if not os.getenv("DASHSCOPE_API_KEY"):
            raise RuntimeError("未设置 DASHSCOPE_API_KEY")
        self._model = DashScopeEmbeddings(model=self._model_name)

    @property
    def dimension(self) -> int:
        return self._dim

    # ---- LangChain Embeddings 协议 ----

    def embed_documents(self, texts: List[str]) -> List[List[float]]:
        self._load_model()
        return self._model.embed_documents(texts)

    def embed_query(self, text: str) -> List[float]:
        self._load_model()
        return self._model.embed_query(text)

    # ---- 扩展方法 ----

    def embed_texts(self, texts: List[str], is_query: bool = False, normalize: bool = True) -> List[List[float]]:
        if not texts:
            return []
        if is_query:
            texts = [f"为这个句子生成表示以用于检索相关文章：{text}" for text in texts]
        embeddings = self.embed_documents(texts)
        if not normalize:
            return embeddings
        normalized = []
        for vector in embeddings:
            arr = np.asarray(vector, dtype=np.float32)
            norm = float(np.linalg.norm(arr))
            normalized.append((arr / norm).tolist() if norm else arr.tolist())
        return normalized

    def embed_text(self, text: str, is_query: bool = False, normalize: bool = True) -> List[float]:
        return self.embed_texts([text], is_query=is_query, normalize=normalize)[0]

    def compute_similarity(self, vec_a: List[float], vec_b: List[float]) -> float:
        a = np.asarray(vec_a, dtype=np.float32)
        b = np.asarray(vec_b, dtype=np.float32)
        norm_a, norm_b = np.linalg.norm(a), np.linalg.norm(b)
        if norm_a == 0 or norm_b == 0:
            return 0.0
        return float(np.dot(a, b) / (norm_a * norm_b))

    def is_model_loaded(self) -> bool:
        return self._model is not None

    def get_model_info(self) -> dict:
        return {
            "model_name": self._model_name,
            "dimension": self._dim,
            "device": self._device or "auto",
            "loaded": self.is_model_loaded(),
        }


_default_instance: Optional[EmbeddingService] = None


def get_embedding_service(model_name: str = DEFAULT_MODEL_NAME, device: Optional[str] = None) -> EmbeddingService:
    global _default_instance
    if _default_instance is None:
        _default_instance = EmbeddingService(model_name=model_name, device=device)
    return _default_instance
