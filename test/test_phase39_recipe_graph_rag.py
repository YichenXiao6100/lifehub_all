"""
Phase 39: Recipe graph RAG tests.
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
        self.tokens = ["宫保鸡丁", "沙茶酱牛肉", "花生", "虾"]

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


class TestRecipeGraphRAG(unittest.TestCase):
    def setUp(self):
        self.temp_dir = tempfile.mkdtemp(prefix="rag_recipe_")
        self.data_file = os.path.join(self.temp_dir, "recipe.json")
        self.persist_dir = os.path.join(self.temp_dir, "store")
        with open(self.data_file, "w", encoding="utf-8") as f:
            json.dump([
                {"dish_name": "宫保鸡丁", "aliases": ["宫爆鸡丁"], "ingredients": ["鸡肉", "花生"], "allergens": {"peanut": {"direct": True, "ingredient": "花生", "note": "含花生"}}, "hidden_allergen_notes": "花生酱需注意"},
                {"dish_name": "沙茶酱牛肉", "aliases": [], "ingredients": ["牛肉", "沙茶酱"], "allergens": {"soy": {"direct": False, "ingredient": "沙茶酱", "note": "含大豆"}}, "hidden_allergen_notes": "沙茶酱可能含大豆"},
            ], f, ensure_ascii=False)

    def tearDown(self):
        shutil.rmtree(self.temp_dir, ignore_errors=True)

    def _service(self):
        from app.services.recipe_graph_service import RecipeGraphService
        return RecipeGraphService(embedding_service=FakeEmbeddings(), persist_directory=self.persist_dir)

    def test_build_search_and_allergen_context(self):
        svc = self._service()
        self.assertEqual(svc.build_knowledge_base(data_file=self.data_file, force_rebuild=True), 2)
        results = svc.search_recipe("宫保鸡丁", top_k=1)
        self.assertEqual(results[0]["metadata"]["dish_name"], "宫保鸡丁")
        context = svc.get_allergen_context("宫保鸡丁", top_k=1)
        self.assertIn("peanut", context["all_allergen_codes"])
        self.assertIn("宫保鸡丁", context["reasoning_text"])
        detail = svc.get_full_allergen_detail("宫保鸡丁")
        self.assertTrue(detail["matched"])
        self.assertIn("花生", detail["ingredients"])
        hidden = svc.get_hidden_allergens_for_dish("沙茶酱牛肉")
        self.assertEqual(hidden[0]["code"], "soy")

    def test_empty_query_and_singleton(self):
        svc = self._service()
        self.assertEqual(svc.search_recipe(""), [])
        self.assertEqual(svc.get_allergen_context(""), {"matched_recipes": [], "all_allergen_codes": [], "direct_allergens": {}, "hidden_allergens": {}, "reasoning_text": ""})

        from app.services import recipe_graph_service as mod
        mod._default_instance = None
        a = mod.get_recipe_graph_service()
        b = mod.get_recipe_graph_service()
        self.assertIs(a, b)
        mod._default_instance = None


if __name__ == "__main__":
    unittest.main()
