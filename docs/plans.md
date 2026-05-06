# 知食慧动 1-2 天整合改造方案（按功能模块分工版）

## Context

这是一个全国大学生软件创新大赛项目（产品名：知食慧动 / Muselens），技术栈是 FastAPI 后端 + Android(Kotlin/Compose) 前端，做"饮食识别 + 营养分析 + 餐后运动规划"的健康管理 APP。

**当前问题**：
1. 老师反馈"做得没有深度"——但代码事实表明已有多模型协同+智能回退、3 套 RAG 知识库、推荐多因子打分、METs 公式、Agent 编排。问题不是"没有技术"，而是 **(a) 主线不清；(b) 技术深度藏在代码里，UI 上看不见；(c) 各模块联动弱**。
2. 顶层目录混乱：`backend/`、`frontend/`、`cache/`、`scripts/`、`其他/`、`比赛文档/`、`视频/`、散落的 README。
3. 时间窗口：1-2 天，3 人（按**功能模块**分工，不按前后端切分——每人负责自己模块的前端 + 后端 + 文档）。
4. 硬约束：**不加新功能；不删功能/模块/页面**；只做整合（字段扩展、合并展示、跨服务复用）、强化（让深度可见）、重命名/重组、目录清理；不能引入新依赖。

**预期产出**：
- 一条清晰的"创新主线"，让产品聚焦
- 后端关键 service 增加"可信 AI 证据"输出（citations / trace / inference_path / reasoning_factors）
- 前端把"AI 决策证据"在 UI 上露出来
- 顶层目录干净到一眼能看懂
- 答辩时 5 个"现场看得到"的创新点

---

## 核心策略：选定主线

**主线**：**"基于多源知识图谱的可信 AI 饮食-运动闭环"**
- 顶层一句话：吃-动-反馈一体化，**全链路 AI 可信、可解释、可追溯**。
- 三大支柱：① 三库 RAG 知识增强（营养/过敏原图谱/METs）② Agent 编排 + 多模型回退 ③ 餐前餐后净摄入闭环。
- 差异化点：每一次 AI 输出都附**引用来源**和**决策 trace**——薄荷/Keep 做不到。

**端云协同骨架**（[OnnxInference.kt](frontend/app/src/main/java/com/example/lifehub/ai/OnnxInference.kt)）保留代码，作为"已铺垫的端侧能力"提一句，但不作为主线宣称（PaddleOCR 模型权重/字典/后处理 1-2 天调不通）。

---

## 一、整合（不删功能，只让 API 更好用）

### 1.1 跨服务数据流打通

- **stats↔recommendation 数据流合流**：[recommendation_service.py](backend/app/services/recommendation_service.py) 的"剩余热量配额"内部计算改为调 [stats_service.get_goal_progress()](backend/app/services/stats_service.py)，让"今日剩余 → 推荐什么"在后端就拼起来。
- **餐前餐后端点接通**：核对当前 6 个 meal 端点，确保前端 BeforeMeal → AfterMeal 流程**能触发**（已知 bug：餐后无法触发）。如有冗余端点，标注为"deprecated"但保留兼容。

### 1.2 响应字段统一扩展（**不是新功能，是把已有 LLM 输出包一层**）

`food/analyze`、`food/recommend`、`trip/generate` 响应统一加 `ai_explanation` 字段：
```json
"ai_explanation": {
  "summary": "...",
  "citations": [{"source":"中国食物成分表 v6","entry":"鲈鱼·清蒸"}],
  "model_chain": ["doubao-seed-1-6", "rag:nutrition"],
  "trace_id": "..."
}
```

### 1.3 前端页面合并（保留功能，简化层级）

- TodayDietRecordsPage + DietRecordsMergedPage → 单一 `DietRecordsPage`（带 Tab：今日 / 全部）
- ExerciseHistoryPage + ExerciseSummaryPage → `ExerciseCenterPage`（Tab：当前结算 / 历史记录）
- AfterMealCameraPage 并入 BeforeMealCameraPage 的"补拍"模式（功能不丢）
- MealComparisonHistoryPage 合到 DietCenterPage 的"对比记录" Tab
- MyFavoritesPage 折叠成 DiscoveryPage 的过滤项
- RecommendationPage → 重命名 `SmartRecommendPage`

---

## 二、强化（**答辩深度的核心**）

| 强化                   | 文件                                                                                                                                                                                                                                                                                    | 改动量    | 收益                                                     |
| ---------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | --------- | -------------------------------------------------------- |
| RAG 引用透明化         | [nutrition_rag_service.py](backend/app/services/nutrition_rag_service.py)、[recipe_graph_service.py](backend/app/services/recipe_graph_service.py)、[exercise_rag_service.py](backend/app/services/exercise_rag_service.py) 各加 `get_*_with_citations()` 返回 `(context, citations[])` | 各 ~50 行 | UI 展示"营养数据来自《中国食物成分表》第 X 条"           |
| Agent trace 全链路打通 | [food_ai_service.py](backend/app/services/food_ai_service.py) 加轻量 trace 收集，对齐已有 [trip_agent_orchestrator.py](backend/app/services/agent_orchestrator/trip_agent_orchestrator.py) 的 `agentTrace` 结构                                                                         | ~100 行   | 任一菜品都能看到"AI 决策路径"                            |
| 多模型时间线端点       | 新增 `/api/user/ai-logs/timeline`，按 `request_id` 聚合 [ai_log_service.py](backend/app/services/ai_log_service.py) 已有日志                                                                                                                                                            | ~80 行    | 答辩截图："本次 = RAG 命中 3 条 + 豆包生成 + Agent 5 步" |
| 过敏原推理链           | [allergen_service.py](backend/app/services/allergen_service.py)、[recipe_graph_service.py](backend/app/services/recipe_graph_service.py) 响应加 `inference_path: ["大豆 → 酱油 → 红烧肉"]`                                                                                              | ~50 行    | "不仅识别明示过敏原，还能图谱推理隐性过敏原"             |
| 推荐打分明细           | [recommendation_service.py](backend/app/services/recommendation_service.py) 响应加 `reasoning_factors[]`（目标匹配 / 热量适配 / 偏好 / 过敏原硬过滤分项分数）                                                                                                                           | ~40 行    | UI "为什么推这道菜"折叠面板                              |
| METs 计算溯源          | [mets_service.py](backend/app/services/mets_service.py) 响应附公式参数：`{mets:4.3, weight:60, hours:0.5, source:"中国成人身体活动代谢当量数据库"}`                                                                                                                                     | ~30 行    | 运动结算页公式可点击查来源                               |

### 前端"证据展示"组件（**最重要——把代码深度翻译成评委看得见**）

1. **AiTraceCard.kt**（~150 行）：可折叠卡片，渲染后端 `agent_trace[]`，每步图标（工具/RAG/LLM/降级）、耗时、状态。挂 NutritionDetail / TripDetail / SmartRecommend 顶部。
2. **CitationChips.kt**（~80 行）：把 `citations[]` 渲染成 Chip，点击弹出原始条目。挂 NutritionDetail / AllergenWarningDialog。
3. **ModelChainBadge.kt**（~50 行）：右上角徽章 `豆包 ✓ → RAG ✓ → 通义降级`。
4. **AiCallLogPage 升级**：从列表 → "AI 决策时间线"，调用新 `/ai-logs/timeline` 按 `request_id` 聚合。

---

## 三、目录结构重构

```
e:/Study/Competition/计设/
├── backend/                    # 后端（不动）
├── frontend/                   # 软链保留
├── docs/                       # 新建：所有 .md 收纳
│   ├── README.md               # 由"总README.md"改名
│   ├── backend.md
│   ├── frontend.md
│   ├── design-outline.md
│   ├── competition/            # 比赛文档/ 整体迁入
│   └── archive/                # 其他/ 里的过程稿（修改建议/问题/MVP方案等）
├── media/                      # 新建：所有视频/图片
│   ├── promo/Muselens_产品宣传视频_v2.mp4
│   ├── demo/                   # 视频/1.mp4 ~ 7.mp4
│   ├── logo/
│   └── script/
├── scripts/                    # 已有
├── cache/                      # 运行时缓存（保留）
├── requirements.txt
├── .gitignore                  # 补：.history/、cache/、*.mp4
└── .vscode/
```

要点：
- `.history/` 入 gitignore（VSCode local-history 产物）
- 视频用 `git lfs` 或 .gitignore
- `其他/` 整目录消失，分流到 docs/archive、media/logo、media/demo
- `比赛文档/` → `docs/competition/`
- 新版 `docs/README.md` 画一张目录结构导览图

---

## 四、3 人 × 2 天任务分解（按功能模块分工，每人全栈）

### 角色划分

**人员 A — 饮食域负责人**：菜单识别 + 营养分析 + 过敏原 + 餐前餐后 + 推荐
- 后端：[food_ai_service.py](backend/app/services/food_ai_service.py)、[food_service.py](backend/app/services/food_service.py)、[nutrition_rag_service.py](backend/app/services/nutrition_rag_service.py)、[recipe_graph_service.py](backend/app/services/recipe_graph_service.py)、[allergen_service.py](backend/app/services/allergen_service.py)、[recommendation_service.py](backend/app/services/recommendation_service.py)、[meal_comparison_service.py](backend/app/services/meal_comparison_service.py)、[routers/food.py](backend/app/routers/food.py)
- 前端：CameraPage、NutritionDetailPage、SmartRecommendPage（重命名）、BeforeMealCameraPage（含补拍模式）、AfterMealCameraPage（合并到前者）、AllergenWarningDialog、DietCenterPage（合并对比记录 Tab）
- 共建组件：CitationChips.kt、ModelChainBadge.kt
- 文档：`docs/backend.md` 中"饮食域"章节、餐前餐后净摄入演示分镜

**人员 B — 运动域负责人**：行程规划 + Agent trace + 运动追踪 + METs + 天气 Plan B
- 后端：[trip_ai_service.py](backend/app/services/trip_ai_service.py)、[trip_service.py](backend/app/services/trip_service.py)、[agent_orchestrator/trip_agent_orchestrator.py](backend/app/services/agent_orchestrator/trip_agent_orchestrator.py)、[mets_service.py](backend/app/services/mets_service.py)、[exercise_rag_service.py](backend/app/services/exercise_rag_service.py)、[exercise_service.py](backend/app/services/exercise_service.py)、[weather_service.py](backend/app/services/weather_service.py)、[poi_service.py](backend/app/services/poi_service.py)、[offline_package_service.py](backend/app/services/offline_package_service.py)、[routers/trip.py](backend/app/routers/trip.py)、[routers/exercise.py](backend/app/routers/exercise.py)、[routers/weather.py](backend/app/routers/weather.py)
- 前端：TripPlanningPage、TripDetailPage、ExerciseTrackingPage、ExerciseCenterPage（合并 History+Summary）、OfflinePackagePage（保留）
- 共建组件：AiTraceCard.kt（主写）
- 文档：`docs/backend.md` 中"运动域"章节、运动 Agent trace 演示分镜
- 关键 bug 修复：餐后运动路线非假数据、地图显示、运动结束闪退

**人员 C — 用户中枢 / AI 透明化 / 文档目录负责人**：用户 + 统计 + AI 日志 + 发现 + 聊天 + 全部文档与目录
- 后端：[user_service.py](backend/app/services/user_service.py)、[stats_service.py](backend/app/services/stats_service.py)、[ai_log_service.py](backend/app/services/ai_log_service.py)、[discovery_service.py](backend/app/services/discovery_service.py)、[chat_service.py](backend/app/services/chat_service.py)（保留）、[routers/user.py](backend/app/routers/user.py)、[routers/stats.py](backend/app/routers/stats.py)、[routers/discovery.py](backend/app/routers/discovery.py)、[routers/chat.py](backend/app/routers/chat.py)
- 前端：LoginPage、RegisterPage、SplashPage、HomePage、ProfilePage、HealthInfoPage、AiCallLogPage（升级时间线）、StatsPage、GoalProgressPage、DiscoveryPage / ArticleDetailPage / MyFavoritesPage（折叠到 Discovery）、DietRecordsPage（合并 Today+Merged）
- 文档：所有目录重构（mv 操作）、`docs/README.md`、`docs/frontend.md`、`docs/competition/`、`media/` 整理、`.gitignore` 更新、答辩 PPT、最终演示视频剪辑

### Day 1（核心改造）

| 时段 | A 饮食域                                                                                                                | B 运动域                                                                                       | C 用户中枢/文档                                                                                                    |
| ---- | ----------------------------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------ |
| 上午 | RAG citations 改造（nutrition + recipe），food_ai_service 加 trace 收集                                                 | trip_agent_orchestrator trace 字段 review，mets_service 加公式参数溯源                         | 执行目录重构（mv + 改名 + 整理 .gitignore），写 docs/README.md 顶层导航                                            |
| 下午 | food/analyze、food/recommend 响应扩展 ai_explanation；recommendation_service 接 stats.goal_progress + reasoning_factors | exercise_rag citations，trip/generate 响应规范 ai_explanation；修复运动路线假数据/地图闪退 bug | ai_log_service 加 timeline 聚合，新增 `/api/user/ai-logs/timeline` 端点；写 docs/backend.md 总览 + 架构图          |
| 晚上 | 共建 CitationChips.kt + ModelChainBadge.kt；NutritionDetailPage 接证据组件；allergen inference_path                     | 共建 AiTraceCard.kt（主写）；TripDetailPage 顶部接 AiTraceCard                                 | AiCallLogPage 升级时间线视图；HomePage / ProfilePage / StatsPage / GoalProgressPage 跟改字段；DietRecords 两页合并 |

### Day 2（强化与演示）

| 时段 | A                                                                                                                      | B                                                                           | C                                                                                                             |
| ---- | ---------------------------------------------------------------------------------------------------------------------- | --------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------- |
| 上午 | SmartRecommendPage（重命名）接打分明细折叠面板；AllergenDialog 接推理路径；BeforeMealCamera 补拍模式（合并 AfterMeal） | ExerciseCenterPage 合并 History + Summary；运动结算页 METs 公式可点击查来源 | DiscoveryPage 折叠 MyFavorites 过滤项；改答辩 PPT 三页（主线/架构/闭环演示路径）；配 media/promo + media/logo |
| 下午 | DietCenterPage 合并对比记录 Tab；饮食域全链路联调（餐前 → 餐后 → 净摄入 → 推荐）                                       | 运动域全链路联调（Agent trace → 路线 → 追踪 → 结算 → 历史）                 | 跨域联调（饮食 → 推荐 → 运动 → 反馈）；按 demo 脚本录三段视频                                                 |
| 晚上 | 全员一起录最终演示（10 分钟一镜到底）+ 答辩话术对齐                                                                    |                                                                             |                                                                                                               |

### 时间紧时砍掉的"锦上添花"（按优先级，仅指强化项可降级，不指真删功能）
1. AiCallLog 时间线升级 → 保留旧版列表
2. 过敏原 inference_path → 保留检测即可
3. ModelChainBadge 徽章 → 保留 trace 卡 + citations 即可
4. METs 公式溯源 UI → 后端字段保留，前端只显示数字

**最小可演示集**（**绝对不能砍**）：① RAG citations 在营养页可见 ② Agent trace 在行程页可见 ③ 餐前餐后净摄入数字能算出来。

---

## 五、5 个"现场看得到"的创新点（答辩稿提纲）

1. **三库知识图谱 RAG + BGE-M3 向量检索，把 LLM 幻觉关在笼子里**
   - 证据：[nutrition_rag_service.py](backend/app/services/nutrition_rag_service.py)、[recipe_graph_service.py](backend/app/services/recipe_graph_service.py)、[exercise_rag_service.py](backend/app/services/exercise_rag_service.py)、[vector_service.py](backend/app/services/vector_service.py)、[embedding_service.py](backend/app/services/embedding_service.py)、`backend/data/{nutrition,recipe,exercise}_knowledge/`（3 ChromaDB 集合）
   - 现场：识别红烧肉，营养页底部 3 个 Citation Chip → 点开是《中国食物成分表》原文条目；过敏原弹窗展示推理链"大豆 → 酱油 → 红烧肉"

2. **Agent 编排 + 工具策略 + 失败降级，AI 有"决策路径"不是黑盒**
   - 证据：[trip_agent_orchestrator.py](backend/app/services/agent_orchestrator/trip_agent_orchestrator.py) 的 `ToolPolicy(timeout_ms, max_retry, fail_policy)`、`agentTrace[]` 全程记录
   - 现场：生成"晚饭后散步规划"，TripDetail 顶部展开 AiTraceCard——5 步工具调用、每步耗时、命中/降级一览

3. **多模型协同（豆包视觉 + 通义文本）+ RAG 增强 + 端云协同骨架**
   - 证据：[food_ai_service.py](backend/app/services/food_ai_service.py)（豆包 ARK）、[trip_ai_service.py](backend/app/services/trip_ai_service.py)（通义）、[ai_log_service.py](backend/app/services/ai_log_service.py) 6 类调用全记录、[OnnxInference.kt](frontend/app/src/main/java/com/example/lifehub/ai/OnnxInference.kt) 端侧推理预留
   - 现场：AI 调用日志时间线，按 `request_id` 聚合"豆包识别 → RAG 命中 → 通义生成"

4. **METs 科学公式 + RAG 扩展运动库到 100+，热量计算可解释**
   - 证据：[mets_service.py](backend/app/services/mets_service.py)（691 行 METs 表）、[exercise_rag_service.py](backend/app/services/exercise_rag_service.py) 扩展、`backend/data/exercise_knowledge/exercise_mets_data.json`
   - 现场：运动结算页"消耗 = METs(4.3) × 体重(60kg) × 时长(0.5h) = 129 kcal"，参数全可点击查来源

5. **饮食-运动闭环：餐前识别→净摄入→剩余配额→精准推荐→餐后运动**
   - 证据：`food_ai_service.recognize_menu_image` → `meal_comparison_service.calculate_net_intake` → `recommendation_service`（多因子）→ `stats_service.get_goal_progress` → `trip_ai_service.generate_trip` → `mets_service`
   - 现场：演示视频一镜到底——拍菜单 → 识别 → 餐后补拍 → "你今天还能摄入 X kcal" → 选餐后散步 → "30 分钟可消耗本餐 60%"

---

## 六、关键修改文件清单

### A 饮食域
- [backend/app/services/food_ai_service.py](backend/app/services/food_ai_service.py) — 加 trace 收集
- [backend/app/services/nutrition_rag_service.py](backend/app/services/nutrition_rag_service.py) — get_*_with_citations
- [backend/app/services/recipe_graph_service.py](backend/app/services/recipe_graph_service.py) — citations + inference_path
- [backend/app/services/allergen_service.py](backend/app/services/allergen_service.py) — inference_path
- [backend/app/services/recommendation_service.py](backend/app/services/recommendation_service.py) — 接 stats，加 reasoning_factors
- [backend/app/services/meal_comparison_service.py](backend/app/services/meal_comparison_service.py)、[backend/app/services/food_service.py](backend/app/services/food_service.py)
- [backend/app/routers/food.py](backend/app/routers/food.py) — 响应字段扩展
- 前端：CameraPage / NutritionDetailPage / SmartRecommendPage（重命名）/ BeforeMealCameraPage / AllergenWarningDialog / DietCenterPage / DietRecordsPage
- 新建组件：`frontend/app/src/main/java/com/example/lifehub/ui/components/CitationChips.kt`、`ModelChainBadge.kt`

### B 运动域
- [backend/app/services/trip_ai_service.py](backend/app/services/trip_ai_service.py)、[trip_service.py](backend/app/services/trip_service.py)
- [backend/app/services/agent_orchestrator/trip_agent_orchestrator.py](backend/app/services/agent_orchestrator/trip_agent_orchestrator.py) — trace 字段对齐
- [backend/app/services/mets_service.py](backend/app/services/mets_service.py) — 公式参数溯源
- [backend/app/services/exercise_rag_service.py](backend/app/services/exercise_rag_service.py) — citations
- [backend/app/services/exercise_service.py](backend/app/services/exercise_service.py)、[weather_service.py](backend/app/services/weather_service.py)、[poi_service.py](backend/app/services/poi_service.py)、[offline_package_service.py](backend/app/services/offline_package_service.py)
- [backend/app/routers/trip.py](backend/app/routers/trip.py)、[exercise.py](backend/app/routers/exercise.py)、[weather.py](backend/app/routers/weather.py)
- 前端：TripPlanningPage / TripDetailPage / ExerciseTrackingPage / ExerciseCenterPage（合并）/ OfflinePackagePage
- 新建组件：`frontend/app/src/main/java/com/example/lifehub/ui/components/AiTraceCard.kt`
- Bug 修复：运动路线假数据、地图显示、闪退

### C 用户中枢/AI 透明化/文档目录
- [backend/app/services/user_service.py](backend/app/services/user_service.py)、[stats_service.py](backend/app/services/stats_service.py)、[ai_log_service.py](backend/app/services/ai_log_service.py) — 加 timeline 聚合
- [backend/app/services/discovery_service.py](backend/app/services/discovery_service.py)、[chat_service.py](backend/app/services/chat_service.py)（保留）
- [backend/app/routers/user.py](backend/app/routers/user.py) — 新增 `/ai-logs/timeline`
- [stats.py](backend/app/routers/stats.py)、[discovery.py](backend/app/routers/discovery.py)、[chat.py](backend/app/routers/chat.py)
- 前端：LoginPage / RegisterPage / SplashPage / HomePage / ProfilePage / HealthInfoPage / AiCallLogPage（时间线升级）/ StatsPage / GoalProgressPage / DiscoveryPage / ArticleDetailPage
- 文档/目录：
  - 新建 `docs/`、`media/` 目录树
  - `总README.md` → `docs/README.md`（重写顶层导航）
  - `backendREADME.md` → `docs/backend.md`（架构图）
  - `frontendREADME.md` → `docs/frontend.md`
  - `开发与设计文档大纲.md` → `docs/design-outline.md`
  - `比赛文档/` → `docs/competition/`
  - `其他/` 拆分到 `docs/archive/` + `media/logo/` + `media/demo/`
  - `视频/` → `media/demo/`
  - `Muselens_产品宣传视频_v2.mp4` → `media/promo/`
  - 更新 `.gitignore`：`.history/`、`cache/`、`*.mp4`（或 git lfs）
- 答辩 PPT、最终演示视频剪辑

---

## 七、端到端验证

完成后按以下流程验证（**就是答辩演示流程**）：

1. **启动**：`uvicorn backend.app.main:app --reload` + Android Studio Run
2. **闭环验证**（10 分钟一镜到底）：
   - 登录 → 首页"今日剩余 1200 kcal"
   - 饮食中心 → 拍菜单 → 识别 → NutritionDetail：**Citation Chips + AiTraceCard + ModelChainBadge**
   - 餐前拍 → 餐后补拍 → 净摄入数字（如 "实际摄入 480 kcal，剩 720 kcal"）
   - 智能推荐 → SmartRecommendPage 展示**打分明细**（目标匹配 / 热量适配 / 偏好 / 过敏原硬过滤）
   - 运动规划 → TripDetail 展开 **AiTraceCard 看 5 步 Agent**
   - 运动追踪 → 结算页 **METs 公式可点击查来源**
   - 个人中心 → AI 调用日志 → **时间线视图按 request_id 聚合**
3. **回归点**：
   - 所有保留页面正常打开（无空页/闪退）
   - 已知 bug 修复：餐前餐后能触发餐后拍摄、运动路线非假数据、地图能显示
4. **目录验证**：`tree -L 2 e:/Study/Competition/计设/` 输出干净
