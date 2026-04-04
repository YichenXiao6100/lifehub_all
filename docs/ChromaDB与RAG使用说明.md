# ChromaDB 与 RAG 使用说明

本文档说明 LifeHub 后端里 ChromaDB 的落点、RAG 在业务里的接线方式，以及如何用脚本查看、初始化、重建和检索知识库。

## 1. 当前 RAG 已接入的真实业务路径

当前后端有三套 RAG 知识库，分别服务于不同业务：

| 业务场景 | 服务类 | Chroma Collection | 数据源 |
| --- | --- | --- | --- |
| 菜品营养分析 | `NutritionRAGService` | `nutrition_knowledge` | `data/nutrition_knowledge/chinese_food_composition.json` |
| 菜品过敏原增强检测 | `RecipeGraphService` | `recipe_knowledge_graph` | `data/recipe_knowledge/recipe_ingredient_allergen.json` |
| 运动热量/METs 扩展检索 | `ExerciseRAGService` | `exercise_knowledge` | `data/exercise_knowledge/exercise_mets_data.json` |

Phase 58 修正后，RAG 在真实服务逻辑中的接线如下：

- `/api/food/analyze`
  - 入口：`app/services/food_service.py`
  - 实际调用：`FoodAIService.analyze_food_nutrition()`
  - RAG 用法：先从营养知识库检索上下文，再把结果注入 LLM prompt。

- `/api/food/allergen/check`
  - 入口：`app/services/food_service.py`
  - 现在调用：`allergen_service.check_allergens_with_rag()`
  - RAG 用法：先做关键词检测，再用菜谱知识图谱补全隐性过敏原。

- `/api/trip/generate`
  - 入口：`app/services/trip_service.py`
  - 现在使用：`get_mets_service()`
  - RAG 用法：静态 METs 表未命中时，自动回退到 exercise RAG 检索。

- Weather Plan B / 室内替代运动
  - 入口：`app/services/weather_service.py`
  - 现在使用：`get_mets_service()`
  - RAG 用法：与 Trip 同一套 METs RAG 单例，避免天气方案和行程方案出现两套热量逻辑。

## 2. ChromaDB 在项目里的实际存储位置

LifeHub 使用的是 ChromaDB embedded 模式，不依赖额外独立服务。

- 向量库目录：`data/chroma_db`
- 代码位置：`app/services/vector_service.py`
- 默认客户端：`chromadb.PersistentClient(path=DEFAULT_DB_PATH)`

也就是说，RAG 数据是项目内本地持久化，不需要单独启动 Chroma Server。

## 3. 初始化方式

三套 RAG 服务都支持懒加载：

- 第一次检索时，如果 collection 不存在，会自动读取 JSON 数据并构建向量库。
- 构建完成后，collection 会持久化到 `data/chroma_db`。

如果你想在正式调接口前先把三套知识库建好，建议直接用脚本初始化。

## 4. 管理脚本

新增脚本：

- `utils/manage_rag.py`

在后端目录下执行。

### 4.1 查看状态

```powershell
cd D:\CSLearning\计算机设计比赛\lifehub-backend
python utils/manage_rag.py stats
```

作用：

- 输出 ChromaDB 路径
- 输出每个 collection 的 `row_count`
- 输出每套 RAG 是否已经初始化

如果只看某一类：

```powershell
python utils/manage_rag.py stats --targets nutrition
python utils/manage_rag.py stats --targets recipe
python utils/manage_rag.py stats --targets exercise
```

### 4.2 初始化知识库

```powershell
python utils/manage_rag.py init --targets all
```

等价于依次对三套服务执行 `ensure_initialized()`。

也可以只初始化部分目标：

```powershell
python utils/manage_rag.py init --targets nutrition recipe
```

### 4.3 强制重建

当你修改了 `data/` 下面的 JSON 数据源，想重灌 ChromaDB 时使用：

```powershell
python utils/manage_rag.py rebuild --targets all
```

或者仅重建某一套：

```powershell
python utils/manage_rag.py rebuild --targets recipe
```

### 4.4 做一次检索验收

营养知识库：

```powershell
python utils/manage_rag.py search --target nutrition --query "番茄炒蛋"
```

菜谱过敏原知识图谱：

```powershell
python utils/manage_rag.py search --target recipe --query "宫保鸡丁"
```

运动 METs 知识库：

```powershell
python utils/manage_rag.py search --target exercise --query "拳击训练"
```

## 5. 推荐的验收顺序

### 5.1 先建库

```powershell
python utils/manage_rag.py init --targets all
python utils/manage_rag.py stats
```

确认三点：

- `data/chroma_db` 已生成
- 三个 collection 都存在
- `row_count > 0`

### 5.2 验证过敏原 RAG

```powershell
curl -X POST http://127.0.0.1:8000/api/food/allergen/check `
  -H "Content-Type: application/json" `
  -d "{\"food_name\":\"宫保鸡丁\",\"ingredients\":[],\"user_allergens\":[\"peanut\"]}"
```

预期：

- 返回 `detected_allergens`
- `detection_methods` 里会出现 `rag_count`
- 命中知识图谱时会有 `rag_reasoning`

### 5.3 验证营养 RAG

```powershell
curl -X POST http://127.0.0.1:8000/api/food/analyze `
  -H "Content-Type: application/json" `
  -d "{\"food_name\":\"番茄炒蛋\"}"
```

说明：

- 这个接口不会直接把 `rag_context` 原样返回给前端。
- 它的正确验证方式不是看响应里有没有 `rag_context` 字段，而是确认营养知识库可检索，并确认该接口仍能正常返回营养分析结果。

### 5.4 验证运动 RAG

如果输入静态表没有的运动类型，`METsService` 会尝试走 exercise RAG。

推荐先做脚本检索：

```powershell
python utils/manage_rag.py search --target exercise --query "拳击训练"
```

然后再通过实际行程生成或天气替代逻辑验证热量计算链路。

## 6. 关键代码位置

- ChromaDB 封装：`app/services/vector_service.py`
- 嵌入模型：`app/services/embedding_service.py`
- 营养 RAG：`app/services/nutrition_rag_service.py`
- 菜谱过敏原 RAG：`app/services/recipe_graph_service.py`
- 运动 METs RAG：`app/services/exercise_rag_service.py`
- 过敏原服务入口：`app/services/food_service.py`
- Trip 热量逻辑入口：`app/services/trip_service.py`
- Weather Plan B 入口：`app/services/weather_service.py`

## 7. 这次修正的重点

这次不是新写一套 RAG，而是把原来已经存在但没有进入真实业务链路的部分接回来了：

- `food_service.check_allergens()` 之前走的是纯关键词检测
  - 现在改为 `check_allergens_with_rag()`

- `trip_service` 之前直接实例化 `METsService()`
  - 这样会绕过 `get_mets_service()` 中的 exercise RAG 注入
  - 现在改为统一使用 `get_mets_service()`

- `weather_service` 之前也直接实例化 `METsService()`
  - 现在同样改为统一使用 `get_mets_service()`

这样做的结果是：

- 运动相关服务不再有两套 METs 逻辑
- 过敏原检测 API 不再只停留在关键词阶段
- ChromaDB 中的数据会在真实接口链路里被消费，而不只是停留在底层类里
