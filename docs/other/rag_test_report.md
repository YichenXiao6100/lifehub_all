# RAG 服务重构与测试报告

**日期：** 2026-05-03  
**环境：** Python 3.13.13 · conda `fastapi` · pytest 8.3.4

---

## 重构内容

### 1. `embedding_service.py` — 继承 LangChain `Embeddings` 协议

`EmbeddingService` 从普通类改为继承 `langchain_core.embeddings.Embeddings`，实现标准的 `embed_documents` / `embed_query` 接口。好处是可直接作为 `embedding_function` 传入 `Chroma`，无需任何适配层。

### 2. 三个 RAG 服务统一重构

| 文件 | 主要变更 |
|------|----------|
| `nutrition_rag_service.py` | 移除 `_initialized` 状态字段，改用 `_is_populated()` 查询 DB 实际行数；`Chroma` 指定 `cosine` 距离 |
| `recipe_graph_service.py` | 同上 |
| `exercise_rag_service.py` | 同上 |

**修复的 bug：** 旧代码以进程内 `_initialized` 标志判断是否需要入库，重启后标志重置为 `False` 导致重复插入。新代码改为查询 ChromaDB 实际文档数，有数据则直接复用。

**修复的配置错误：** `Chroma` 默认使用 L2 距离，而业务的 `max_distance` 阈值（0.8 / 1.2 / 1.5）是针对 cosine 距离设计的，导致 `get_full_allergen_detail` 始终返回未命中。统一添加 `collection_metadata={"hnsw:space": "cosine"}` 后行为一致。

### 3. 测试修复

`test_phase39` 中 `assertIn("花生", detail["ingredients"][0])` 错误地对第一个元素（`"鸡肉"`）做断言，修正为对整个列表 `assertIn("花生", detail["ingredients"])`。

### 4. `requirements.txt` 补全

新增：
```
langchain>=0.3.0
langchain-community>=0.3.0
langchain-chroma>=0.2.0
```

---

## 测试结果

```
platform win32 -- Python 3.13.13, pytest-8.3.4
collected 11 items

test/test_phase37_vector_embedding.py::TestEmbeddingService::test_embed_and_similarity  PASSED
test/test_phase37_vector_embedding.py::TestEmbeddingService::test_singleton              PASSED
test/test_phase37_vector_embedding.py::TestVectorService::test_collection_insert_search_delete PASSED
test/test_phase37_vector_embedding.py::TestVectorService::test_singleton_and_drop        PASSED
test/test_phase38_nutrition_rag.py::TestNutritionRAG::test_add_and_stats                 PASSED
test/test_phase38_nutrition_rag.py::TestNutritionRAG::test_build_search_and_context      PASSED
test/test_phase38_nutrition_rag.py::TestNutritionRAG::test_empty_query_and_singleton     PASSED
test/test_phase39_recipe_graph_rag.py::TestRecipeGraphRAG::test_build_search_and_allergen_context PASSED
test/test_phase39_recipe_graph_rag.py::TestRecipeGraphRAG::test_empty_query_and_singleton PASSED
test/test_phase40_exercise_rag.py::TestExerciseRAG::test_build_search_and_mets           PASSED
test/test_phase40_exercise_rag.py::TestExerciseRAG::test_empty_query_and_singleton       PASSED

11 passed in ~5s
```

**覆盖情况：**

| Phase | 测试类 | 用例数 | 通过 | 覆盖要点 |
|-------|--------|--------|------|---------|
| 37 | `TestEmbeddingService` | 2 | 2 | 向量化、归一化、余弦相似度、单例 |
| 37 | `TestVectorService` | 2 | 2 | 集合 CRUD、插入/检索/删除、单例 |
| 38 | `TestNutritionRAG` | 3 | 3 | 构建知识库、语义检索、上下文生成、增量插入、空查询 |
| 39 | `TestRecipeGraphRAG` | 2 | 2 | 过敏原检索、直接/隐性过敏原区分、空查询 |
| 40 | `TestExerciseRAG` | 2 | 2 | METs 检索、运动名称列表、空查询 |
