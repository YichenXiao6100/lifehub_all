# TripPlan 生成流程（保姆级说明）

本文描述从接口请求到 TripPlan 落库、再到响应返回的完整链路。重点覆盖 Agent 编排与 legacy 流程、AI 生成、POI 增强、METs 计算、数据库写入与响应结构。

## 1. 入口：Trip 生成接口

入口函数：`generate_trip()`
- 文件：[app/services/trip_service.py](app/services/trip_service.py)
- 触发方式：`POST /api/trip/generate`（路由在 [app/routers/trip.py](app/routers/trip.py)）
- 请求体模型：`GenerateTripRequest`（见 [app/models/trip.py](app/models/trip.py)）

关键字段：
- `userId`: 用户 ID（后端用当前登录用户覆盖）
- `query`: 用户描述（如“规划餐后运动，消耗300卡路里”）
- `preferences`: 健康目标、过敏原等
- `latitude/longitude`: 用户位置
- `sessionId`: 可选，用于对话记录

进入 `generate_trip()` 后，会根据环境变量 `TRIP_AGENT_ENABLED` 决定走 Agent 编排或 legacy 流程。

## 2. Agent 编排流程（推荐路径）

入口：`TripAgentOrchestrator.run()`
- 文件：[app/services/agent_orchestrator/trip_agent_orchestrator.py](app/services/agent_orchestrator/trip_agent_orchestrator.py)

编排的四个工具函数（在 [app/services/trip_service.py](app/services/trip_service.py) 中实现）：
1) `_tool_get_user_context`：读取用户上下文
2) `_tool_get_today_intake`：读取当天摄入热量
3) `_tool_generate_trip_data`：AI 生成行程结构
4) `_tool_persist_trip`：落库保存 TripPlan 与 TripItem

### 2.1 工具 1：读取用户上下文
- 函数：`_tool_get_user_context`
- 输入：`db`, `request`
- 动作：
  - 读取用户健康目标、过敏原
  - 读取用户体重（空则使用 `METsService.DEFAULT_WEIGHT_KG`）
  - 从请求中取 `latitude/longitude` 组装 `user_location`
- 输出：
  - `preferences`、`user_weight`、`user_location`

### 2.2 工具 2：读取今日摄入
- 函数：`_tool_get_today_intake`
- 输入：`db`, `user_id`
- 动作：读取当日饮食记录，求和 `calories`
- 输出：`total_calories_intake`

### 2.3 工具 3：AI 生成行程结构
- 函数：`_tool_generate_trip_data`
- 调用：`TripAIService.generate_trip()`
- 文件：[app/services/trip_ai_service.py](app/services/trip_ai_service.py)

AI 生成逻辑（TripAIService 内部三步）：
1) `_extract_exercise_intent`：解析用户意图（时长、强度、目标消耗等）
2) `_generate_exercise_plan`：让 LLM 生成计划结构（含 `items`）
3) `_enrich_plan_with_poi`：用 POI 服务把虚构地点替换为真实地点

输出 `trip_data` 结构：
- `title`, `destination`, `startDate`, `endDate`, `items[]`
- 每个 `item` 至少包含：`placeName`、`placeType`、`duration` 等

### 2.4 工具 4：落库保存 TripPlan 与 TripItem
- 函数：`_tool_persist_trip`
- 动作：
  1) 解析 `trip_data.startDate/endDate` 生成 `TripPlan`
  2) 遍历 `trip_data.items`，生成 `TripItem`
  3) 对每个 item 计算消耗热量（METs 公式）

#### METs 热量计算
- 文件：[app/services/mets_service.py](app/services/mets_service.py)
- 公式：$calories = METs \times weight(kg) \times hours$
- 代码调用：`mets_service.calculate_calories()` + `mets_service.get_mets_value()`
- 将 METs 计算依据写入 `notes` 字段（如 `[METs=3.5, 体重=60kg, 时长=30分钟]`）

### 2.5 生成响应 + Agent Trace
- `TripAgentOrchestrator.run()` 成功后：
  - `GenerateTripResponse.flowType = "agent"`
  - `TripData.agentTrace = trace[]`（每个 tool 的耗时、成功状态）

## 3. Legacy 流程（降级路径）

入口：`_generate_trip_legacy()`
- 文件：[app/services/trip_service.py](app/services/trip_service.py)
- 逻辑与 Agent 相同，但不记录 trace：
  - 用户上下文 -> 今日摄入 -> AI 生成 -> 落库
- 响应 `flowType = "legacy"`

## 4. 落库后的响应结构

核心模型见 [app/models/trip.py](app/models/trip.py)：
- `GenerateTripResponse`
  - `code`, `message`, `flowType`
  - `data: TripData`
- `TripData`
  - `tripId`, `title`, `destination`, `startDate`, `endDate`
  - `items: List[TripItemData]`
  - `agentTrace`（仅 Agent 流程）
- `TripItemData`
  - `placeName`, `placeType`, `duration`, `cost`
  - `notes` 含 METs 计算依据
  - `place` 含 POI 坐标

## 5. 关键文件索引（答辩可引用）

- 入口服务：
  - [app/services/trip_service.py](app/services/trip_service.py)
- AI 生成：
  - [app/services/trip_ai_service.py](app/services/trip_ai_service.py)
- Agent 编排：
  - [app/services/agent_orchestrator/trip_agent_orchestrator.py](app/services/agent_orchestrator/trip_agent_orchestrator.py)
- 数据模型：
  - [app/models/trip.py](app/models/trip.py)
- METs 计算：
  - [app/services/mets_service.py](app/services/mets_service.py)

## 6. 一句话总结（答辩版）

TripPlan 的生成是“用户意图 -> AI 计划 -> POI 纠偏 -> METs 精算 -> 数据落库 -> 可解释响应”的闭环流程，其中 Agent 模式会记录每一步调用轨迹，用于展示 AI 决策路径。
