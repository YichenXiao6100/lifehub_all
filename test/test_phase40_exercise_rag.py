"""
Phase 40: Exercise RAG tests.
"""

import json
import os
import shutil
import sys
import tempfile
import unittest

PROJECT_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
if PROJECT_ROOT not in sys.path:
    sys.path.insert(0, PROJECT_ROOT)


class FakeEmbeddings:
    def __init__(self):
        self.tokens = ["跑步", "拳击", "骑行"]

    def _vec(self, text):
        return [1.0 if token in text else 0.0 for token in self.tokens]

    def embed_documents(self, texts):
        return [self._vec(text) for text in texts]

    def embed_query(self, text):
        return self._vec(text)

    def embed_texts(self, texts, **kwargs):
        return self.embed_documents(texts)

    def embed_text(self, text, **kwargs):
        return self.embed_query(text)


class TestExerciseRAG(unittest.TestCase):
    def setUp(self):
        self.temp_dir = tempfile.mkdtemp(prefix="rag_exercise_")
        self.data_file = os.path.join(self.temp_dir, "exercise.json")
        self.persist_dir = os.path.join(self.temp_dir, "store")
        with open(self.data_file, "w", encoding="utf-8") as f:
            json.dump([
                {"exercise_name": "跑步", "aliases": ["慢跑"], "category": "有氧", "mets": 7.0, "intensity": "moderate", "description": "室外跑步", "suitable_for": ["减脂"]},
                {"exercise_name": "拳击", "aliases": [], "category": "搏击", "mets": 8.0, "intensity": "vigorous", "description": "沙袋训练", "suitable_for": ["增肌"]},
            ], f, ensure_ascii=False)

    def tearDown(self):
        shutil.rmtree(self.temp_dir, ignore_errors=True)

    def _service(self):
        from app.services.exercise_rag_service import ExerciseRAGService
        return ExerciseRAGService(embedding_service=FakeEmbeddings(), persist_directory=self.persist_dir)

    def test_build_search_and_mets(self):
        svc = self._service()
        self.assertEqual(svc.build_knowledge_base(data_file=self.data_file, force_rebuild=True), 2)
        results = svc.search_exercise("拳击", top_k=1)
        self.assertEqual(results[0]["metadata"]["exercise_name"], "拳击")
        detail = svc.get_exercise_mets_from_rag("拳击")
        self.assertTrue(detail["found"])
        self.assertEqual(detail["mets"], 8.0)
        self.assertIn("拳击", svc.get_all_exercise_names())

    def test_empty_query_and_singleton(self):
        svc = self._service()
        self.assertEqual(svc.search_exercise(""), [])
        self.assertEqual(svc.get_exercise_mets_from_rag(""), {"found": False, "exercise_name": "", "mets": 0.0, "intensity": "", "category": "", "description": "", "distance": float("inf"), "source": ""})

        from app.services import exercise_rag_service as mod
        mod._default_instance = None
        a = mod.get_exercise_rag_service()
        b = mod.get_exercise_rag_service()
        self.assertIs(a, b)
        mod._default_instance = None


if __name__ == "__main__":
    unittest.main()
