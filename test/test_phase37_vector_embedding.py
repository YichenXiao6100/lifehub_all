"""
Phase 37: Embedding + VectorService smoke tests.
"""

import os
import shutil
import sys
import tempfile
import unittest
from unittest.mock import patch

PROJECT_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
if PROJECT_ROOT not in sys.path:
    sys.path.insert(0, PROJECT_ROOT)


class FakeDashScopeEmbeddings:
    def __init__(self, model=None):
        self.model = model

    def _vec(self, text):
        length = len(text)
        return [float(length % 5), float((length + 1) % 5), float((length + 2) % 5), float((length + 3) % 5)]

    def embed_documents(self, texts):
        return [self._vec(text) for text in texts]

    def embed_query(self, text):
        return self._vec(text)


class TestEmbeddingService(unittest.TestCase):
    def test_embed_and_similarity(self):
        with patch.dict(os.environ, {"DASHSCOPE_API_KEY": "test-key"}), patch(
            "app.services.embedding_service.DashScopeEmbeddings",
            FakeDashScopeEmbeddings,
        ):
            from app.services.embedding_service import EmbeddingService, EMBEDDING_DIM

            svc = EmbeddingService()
            self.assertFalse(svc.is_model_loaded())
            vecs = svc.embed_texts(["番茄炒蛋", "鸡胸肉"])
            self.assertEqual(len(vecs), 2)
            self.assertEqual(len(vecs[0]), 4)
            self.assertEqual(EMBEDDING_DIM, 1024)
            self.assertGreater(svc.compute_similarity(vecs[0], vecs[0]), 0.99)

    def test_singleton(self):
        from app.services import embedding_service as mod

        mod._default_instance = None
        a = mod.get_embedding_service()
        b = mod.get_embedding_service()
        self.assertIs(a, b)
        mod._default_instance = None


class TestVectorService(unittest.TestCase):
    def setUp(self):
        self.temp_dir = tempfile.mkdtemp(prefix="rag_vector_")
        self.db_path = os.path.join(self.temp_dir, "chroma")

    def tearDown(self):
        shutil.rmtree(self.temp_dir, ignore_errors=True)

    def test_collection_insert_search_delete(self):
        from app.services.vector_service import VectorService

        svc = VectorService(db_path=self.db_path)
        self.assertTrue(svc.create_collection("demo", dimension=4))
        ids = svc.insert(
            "demo",
            vectors=[[1.0, 0.0, 0.0, 0.0], [0.0, 1.0, 0.0, 0.0]],
            texts=["alpha", "beta"],
            metadatas=[{"kind": "a"}, {"kind": "b"}],
        )
        self.assertEqual(len(ids), 2)
        results = svc.search("demo", [1.0, 0.0, 0.0, 0.0], top_k=1)
        self.assertEqual(results[0]["text"], "alpha")
        self.assertEqual(results[0]["metadata"]["kind"], "a")
        self.assertEqual(svc.get_collection_stats("demo")["row_count"], 2)
        self.assertTrue(svc.delete_by_ids("demo", [ids[0]]))
        self.assertEqual(svc.get_collection_stats("demo")["row_count"], 1)
        svc.close()

    def test_singleton_and_drop(self):
        from app.services import vector_service as mod

        mod._default_instance = None
        svc1 = mod.get_vector_service(self.db_path)
        svc2 = mod.get_vector_service()
        self.assertIs(svc1, svc2)
        svc1.create_collection("drop_me")
        self.assertTrue(svc1.drop_collection("drop_me"))
        self.assertFalse(svc1.has_collection("drop_me"))
        svc1.close()
        mod._default_instance = None


if __name__ == "__main__":
    unittest.main()
