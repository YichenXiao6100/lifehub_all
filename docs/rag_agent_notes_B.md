# RAG 基座与调用链路说明（B 负责）

本说明聚焦两类内容：
1) RAG 基座（Embedding + 向量库）如何被三套 RAG 服务调用。
2) 三套 RAG 服务在业务中的实际调用链路与输入输出。

目标是让答辩时能说清“数据从哪来、怎么检索、怎么回到业务”。

## 1. RAG 基座：Embedding + 向量库

### 1.1 Embedding 基座

文件：[app/services/embedding_service.py](app/services/embedding_service.py)

**职责**
- 统一封装 DashScope 的向量嵌入能力，提供 LangChain Embeddings 风格接口。
- 所有 RAG 服务依赖它生成向量。

**关键点**
- `EmbeddingService` 以 `DashScopeEmbeddings` 为底层实现。
- 模型名默认 `text-embedding-v4`，维度固定为 1024。
- `embed_documents()` 用于文档入库向量；`embed_query()` 用于检索向量。
- `embed_texts()` 支持 query 端提示词前缀和向量归一化。

**调用关系**
- `ExerciseRAGService` / `NutritionRAGService` / `RecipeGraphService` 均通过 `get_embedding_service()` 获取嵌入器实例。
- 嵌入器被传入 LangChain 的 `Chroma`，由 Chroma 内部执行向量生成。

### 1.2 向量库基座

文件：[app/services/vector_service.py](app/services/vector_service.py)

**职责**
- 统一封装 LangChain 的 `Chroma`，负责集合管理、文本入库与相似度检索。
- 三套 RAG 服务通过这个基座拿到 `Chroma` 实例。

**关键点**
- `DEFAULT_DB_PATH` 固定到 `data/chroma_db/`。
- `create_collection()` 基于 `langchain_chroma.Chroma` 建库。
- `insert()` 以文本入库，向量由 embedding 自动生成。
- `search()` 以文本查询，返回统一的 `id / distance / text / metadata` 结构。

**答辩讲法**
- “Embedding 负责把文本变成向量，VectorService 负责让向量可检索。”
- “业务层 RAG 是 LangChain 的封装，底层能力仍是 Chroma 的向量库。”

## 2. 三套 RAG 服务如何调用基座

三套 RAG 服务都遵循相同模式：
1) 读取 JSON 知识数据
2) 文本拼接 `_to_text()`
3) 元数据封装 `_to_metadata()`
4) `Chroma.add_texts()` 写入向量库
5) `similarity_search_with_score()` 做向量检索

### 2.1 运动 RAG（Exercise）

文件：[app/services/exercise_rag_service.py](app/services/exercise_rag_service.py)

**入库链路**
- `load_exercise_data()` 读取 `data/exercise_knowledge/exercise_mets_data.json`
- `_exercise_to_text()` 拼成可检索文本
- `_exercise_to_metadata()` 提取结构化信息
- `build_knowledge_base()` 使用 `Chroma.add_texts()` 写入向量库

**检索链路**
- `search_exercise(query, top_k)` 调用 `similarity_search_with_score()`
- `get_exercise_mets_from_rag(exercise_query)` 做 top-1 命中 + 距离阈值判断

**输入输出**
- 输入：`exercise_query: str`
- 输出：
  - 成功：`{found, exercise_name, mets, intensity, category, description, distance, source}`
  - 失败：返回 `_empty_result()`

**业务使用**
- `TripAIService` 在生成行程前，会根据用户需求或动作类型查询 METs。
- 输出的 `mets` 用于 `METsService.calculate_calories()`，并进入行程节点的 `cost`。

### 2.2 营养 RAG（Nutrition）

文件：[app/services/nutrition_rag_service.py](app/services/nutrition_rag_service.py)

**入库链路**
- `load_knowledge_data()` 读取 `data/nutrition_knowledge/chinese_food_composition.json`
- `_food_to_text()` 拼成可检索文本
- `_food_to_metadata()` 提取结构化信息
- `build_knowledge_base()` 使用 `Chroma.add_texts()` 写入向量库

**检索链路**
- `search_nutrition(query, top_k)` 调用 `similarity_search_with_score()`
- `get_nutrition_context(food_name)` 返回拼好的上下文文本（供 LLM 使用）

**输入输出**
- 输入：`food_name: str`
- 输出：`context: str`（拼接后的参考段落）

**业务使用**
- `food_ai_service` 在营养分析时注入 `context`，约束 LLM 输出，避免臆造。

### 2.3 菜谱图谱 RAG（Recipe Graph）

文件：[app/services/recipe_graph_service.py](app/services/recipe_graph_service.py)

**入库链路**
- `load_recipe_data()` 读取 `data/recipe_knowledge/recipe_ingredient_allergen.json`
- `_recipe_to_text()` 拼成可检索文本
- `_recipe_to_metadata()` 记录配料、过敏原、别名等
- `build_knowledge_base()` 使用 `Chroma.add_texts()` 写入向量库

**检索链路**
- `search_recipe(query, top_k)` 调用 `similarity_search_with_score()`
- `get_allergen_context(food_name)` 返回过敏原推理上下文
- `get_hidden_allergens_for_dish(food_name)` 输出隐性过敏原列表

**输入输出**
- 输入：`food_name: str`
- 输出：
  - `matched_recipes[]`
  - `all_allergen_codes[]`
  - `direct_allergens{}` / `hidden_allergens{}`
  - `reasoning_text`

**业务使用**
- `allergen_service` 调用 `get_allergen_context()` 生成过敏原提示和推理文本。

## 3. 业务调用链路（从用户请求到 RAG 结果落地）

### 3.1 运动规划链路（含 Exercise RAG）

1) 客户端请求 `/api/trip/generate`
2) [app/services/trip_service.py](app/services/trip_service.py) 判断是否启用 Agent
3) `TripAIService.generate_trip()` 生成行程
4) 过程中使用 `exercise_rag_service.get_exercise_mets_from_rag()` 获取 METs
5) `METsService.calculate_calories()` 计算每段消耗
6) 生成的 `TripData.items[].cost` 返回给前端

**可讲清的价值**
- “行程不是随便生成，消耗值来自运动 RAG + METs 公式。”

### 3.2 营养识别链路（含 Nutrition RAG）

1) 客户端请求菜品识别/营养分析接口
2) `food_ai_service` 先调用 `nutrition_rag_service.get_nutrition_context()`
3) 将 context 注入 LLM prompt
4) 生成的营养分析更稳定、更可追溯

### 3.3 过敏原链路（含 Recipe Graph RAG）

1) 菜品识别后进入过敏原推理
2) `allergen_service` 调用 `recipe_graph_service.get_allergen_context()`
3) 返回隐性过敏原和 reasoning_text
4) 前端可展示“推理链条”

## 4. 运行依赖与数据位置

- 环境变量：
  - `DASHSCOPE_API_KEY`：Embedding 与 LLM 使用
  - `AMAP_KEY`：POI 与路线、天气服务使用
  - `TRIP_AGENT_ENABLED`：Agent 编排开关
- 数据文件：
  - `data/exercise_knowledge/exercise_mets_data.json`
  - `data/nutrition_knowledge/chinese_food_composition.json`
  - `data/recipe_knowledge/recipe_ingredient_allergen.json`
- 向量库目录：
  - `data/chroma_db/`

## 5. 答辩时的关键说法（精简版）

- “三套 RAG 共享同一个 embedding 基座和 Chroma 向量库。”
- “营养、过敏原、运动三条链路都有结构化证据来源，不是 LLM 纯文本生成。”
- “运动规划的热量来自 Exercise RAG + METs 公式，结果可追溯。”
