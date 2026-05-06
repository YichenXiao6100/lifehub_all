"""
Phase 38: Nutrition RAG tests.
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
        self.tokens = ["番茄炒蛋", "鸡胸肉", "米饭"]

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


class TestNutritionRAG(unittest.TestCase):
    def setUp(self):
        self.temp_dir = tempfile.mkdtemp(prefix="rag_nutrition_")
        self.data_file = os.path.join(self.temp_dir, "nutrition.json")
        self.persist_dir = os.path.join(self.temp_dir, "store")
        with open(self.data_file, "w", encoding="utf-8") as f:
            json.dump([
                {"food_name": "番茄炒蛋", "category": "家常菜", "per_100g": {"calories": 86, "protein": 5.2, "fat": 5.8, "carbs": 3.8, "fiber": 0.5, "sodium": 280}, "common_serving": "一份约250g", "cooking_notes": "鸡蛋为蛋类过敏原"},
                {"food_name": "鸡胸肉", "category": "肉类", "per_100g": {"calories": 133, "protein": 31.4, "fat": 1.2, "carbs": 0, "fiber": 0, "sodium": 60}, "common_serving": "一块约150g", "cooking_notes": "高蛋白低脂"},
                {"food_name": "米饭", "category": "主食", "per_100g": {"calories": 116, "protein": 2.6, "fat": 0.3, "carbs": 25.9, "fiber": 0.3, "sodium": 1}, "common_serving": "一碗约150g", "cooking_notes": "常见主食"},
            ], f, ensure_ascii=False)

    def tearDown(self):
        shutil.rmtree(self.temp_dir, ignore_errors=True)

    def _service(self):
        from app.services.nutrition_rag_service import NutritionRAGService
        return NutritionRAGService(embedding_service=FakeEmbeddings(), persist_directory=self.persist_dir)

    def test_build_search_and_context(self):
        svc = self._service()
        self.assertEqual(svc.load_knowledge_data(self.data_file)[0]["food_name"], "番茄炒蛋")
        count = svc.build_knowledge_base(data_file=self.data_file, force_rebuild=True)
        self.assertEqual(count, 3)
        results = svc.search_nutrition("番茄炒蛋", top_k=1)
        self.assertEqual(results[0]["metadata"]["food_name"], "番茄炒蛋")
        context = svc.get_nutrition_context("番茄炒蛋", top_k=1)
        self.assertIn("中国食物成分表", context)
        self.assertIn("番茄炒蛋", context)
        self.assertIn("86", context)

    def test_add_and_stats(self):
        svc = self._service()
        svc.build_knowledge_base(data_file=self.data_file, force_rebuild=True)
        before = svc.get_knowledge_base_stats()["row_count"]
        new_id = svc.add_food_knowledge({"food_name": "测试菜", "per_100g": {"calories": 10}})
        after = svc.get_knowledge_base_stats()["row_count"]
        self.assertIsInstance(new_id, str)
        self.assertEqual(after, before + 1)
        self.assertTrue(svc.ensure_initialized())
        self.assertGreaterEqual(svc.rebuild_knowledge_base(data_file=self.data_file), 3)

    def test_empty_query_and_singleton(self):
        svc = self._service()
        self.assertEqual(svc.search_nutrition(""), [])
        self.assertEqual(svc.get_nutrition_context(""), "")

        from app.services import nutrition_rag_service as mod
        mod._default_instance = None
        a = mod.get_nutrition_rag_service()
        b = mod.get_nutrition_rag_service()
        self.assertIs(a, b)
        mod._default_instance = None


if __name__ == "__main__":
    unittest.main()
