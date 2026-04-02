# Route A 落地说明：Trip 进程内 Agent 编排

## 目标

在不改变现有 API 契约和数据库结构的前提下，为 `/api/trip/generate` 增加可开关的 Agent 编排能力，并保留可一键回退的 legacy 流程。

## 本次改动

### 1) 新增 Agent 编排器

新增文件：
- `app/services/agent_orchestrator/trip_agent_orchestrator.py`
- `app/services/agent_orchestrator/__init__.py`

核心能力：
- 统一工具执行契约（`ToolResult`）：`ok/data/error/meta`
- 工具执行策略（`ToolPolicy`）：超时、重试、回退策略
- 结构化校验：校验 AI 返回的 `trip_data` 关键字段
- 执行预算控制：最大步骤数、最大工具调用次数、总时延上限
- 失败自动降级：编排异常时回退 legacy 流程
- 全链路 trace 日志：记录每个工具调用耗时、重试与错误

### 2) trip_service 接入分流与降级

修改文件：
- `app/services/trip_service.py`

新增内容：
- 环境变量开关：`TRIP_AGENT_ENABLED`（默认关闭）
- 分流入口：`generate_trip()` 中按开关选择 `agent flow` 或 `legacy flow`
- 工具化函数：
  - `_tool_get_user_context`
  - `_tool_get_today_intake`
  - `_tool_generate_trip_data`
  - `_tool_persist_trip`
- legacy 保留：`_generate_trip_legacy`
- Agent 接入：`TripAgentOrchestrator.run(...)`，并配置 `legacy_fallback`

说明：
- 外部路由与响应模型不变，`app/routers/trip.py` 无需修改。
- 原主流程逻辑仍可完整执行，Agent 仅负责编排与守护。

## 开关与运行方式

### 环境变量

- `TRIP_AGENT_ENABLED=0`：使用 legacy 流程（默认）
- `TRIP_AGENT_ENABLED=1`：启用 Agent 编排流程

PowerShell 示例：

```powershell
$env:TRIP_AGENT_ENABLED="1"
uvicorn app.main:app --host 0.0.0.0 --port 8000 --reload
```

关闭 Agent：

```powershell
$env:TRIP_AGENT_ENABLED="0"
```

## 验证结果

### 1) 编辑器诊断检查

以下文件无错误：
- `app/services/trip_service.py`
- `app/services/agent_orchestrator/trip_agent_orchestrator.py`

### 2) 语法编译检查

执行：

```powershell
python -m compileall app/services/trip_service.py app/services/agent_orchestrator/trip_agent_orchestrator.py
```

结果：`EXIT_CODE=0`

## 验收建议（手工）

1. 在 `TRIP_AGENT_ENABLED=0` 下请求 `/api/trip/generate`，记录响应基线。
2. 切换到 `TRIP_AGENT_ENABLED=1`，重复同一请求，确认响应 schema 一致。
3. 人工制造异常（例如 AI key 错误或超时）观察是否自动回退到 legacy。
4. 检查 `route_debug.log`，确认能看到每个工具步骤的 trace。

## 回滚方案

无需回退代码，直接将：

- `TRIP_AGENT_ENABLED=0`

即可恢复到原有 legacy 流程。

## 风险与后续

当前是可运行 PoC，建议下一步补充：
- `test/` 中增加对 Agent 开关分流和降级的自动化测试
- 对工具级时延与失败率建立基础监控
- 稳定后再评估扩展到 `food_service`
