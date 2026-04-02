# Agent可视化展示方案

## 概述

本文档为前端开发者提供在手机应用中展示Agent执行过程的建议实现方案。

### 关键特性
- ✅ 实时显示Agent执行的每一步
- ✅ 区分Agent流程与Legacy流程
- ✅ 展示耗时和执行状态
- ✅ 支持重试机制可视化

---

## 1. API响应结构

### 完整响应示例（Agent流程）

```json
{
  "code": 200,
  "message": "运动计划生成成功",
  "flowType": "agent",
  "data": {
    "tripId": 456,
    "title": "周末郊外健身计划",
    "destination": "公园",
    "startDate": "2025-04-05",
    "endDate": "2025-04-06",
    "items": [
      {
        "tripItemId": 1,
        "placeName": "家门口",
        "dayIndex": 1,
        "startTime": "08:00",
        "duration": 60,
        "placeType": "户外",
        "calories": 250,
        "notes": "[METs=3.5, 体重=70kg, 时长=60分钟]"
      }
    ],
    "agentTrace": [
      {
        "tool": "tool_get_user_context",
        "ok": true,
        "attempt": 1,
        "latency_ms": 145
      },
      {
        "tool": "tool_get_today_intake",
        "ok": true,
        "attempt": 1,
        "latency_ms": 89
      },
      {
        "tool": "tool_generate_trip_data",
        "ok": true,
        "attempt": 1,
        "latency_ms": 3456
      },
      {
        "tool": "tool_persist_trip",
        "ok": true,
        "attempt": 1,
        "latency_ms": 267
      }
    ]
  }
}
```

### 失败降级示例（Agent失败→Legacy恢复）

```json
{
  "code": 200,
  "message": "运动计划生成成功(已自动降级)",
  "flowType": "legacy",
  "data": { ... },
  "agentTrace": null
}
```

---

## 2. 前端UI展示建议

### 方案A - 流程进度动画（推荐）

**适用场景**：用户等待行程生成期间的反馈

**UI布局**：
```
┌─────────────────────────────────┐
│   正在为您规划运动行程中...     │
├─────────────────────────────────┤
│                                  │
│  ⏳ 读取用户信息              │
│     耗时: 145ms                  │
│                                  │
│  ⏳ 读取今日摄入热量          │
│     耗时: 89ms                   │
│                                  │
│  ⏳ AI生成行程计划            │
│     耗时: 3456ms (推理中...)     │
│                                  │
│  ⏸ 保存行程数据                │
│     待执行...                    │
│                                  │
├─────────────────────────────────┤
│   总耗时: 3957ms  执行步骤: 4/4 │
└─────────────────────────────────┘
```

**实现伪代码**：
```javascript
// React 示例
function TripGenerationProgress({ apiResponse }) {
  const steps = [
    { name: "读取用户信息", icon: "👤" },
    { name: "读取今日摄入热量", icon: "🍽️" },
    { name: "AI生成行程计划", icon: "🤖" },
    { name: "保存行程数据", icon: "💾" }
  ];

  return (
    <div className="progress-container">
      <h2>正在为您规划运动行程中...</h2>
      {apiResponse.data?.agentTrace?.map((trace, idx) => (
        <div key={idx} className="step">
          <span className={`icon ${trace.ok ? "done" : "pending"}`}>
            {trace.ok ? "✅" : "⏳"} {steps[idx].name}
          </span>
          <span className="latency">
            耗时: {trace.latency_ms}ms
            {trace.attempt > 1 && ` (重试${trace.attempt}次)`}
          </span>
        </div>
      ))}
      <div className="summary">
        总耗时: {totalLatency}ms |
        执行步骤: {apiResponse.data?.agentTrace?.length}/4
      </div>
    </div>
  );
}
```

**CSS样式建议**：
```css
.step {
  display: flex;
  justify-content: space-between;
  padding: 12px;
  margin: 8px 0;
  border-left: 4px solid #4CAF50;
  background: #f5f5f5;
  border-radius: 4px;
  animation: slideIn 0.3s ease-out;
}

.step .icon {
  font-weight: bold;
  font-size: 14px;
}

.step .latency {
  color: #666;
  font-size: 12px;
  font-family: "Courier New", monospace;
}

@keyframes slideIn {
  from {
    opacity: 0;
    transform: translateX(-10px);
  }
  to {
    opacity: 1;
    transform: translateX(0);
  }
}
```

---

### 方案B - 详细执行日志卡片

**适用场景**：高级用户或调试模式

**UI布局**：
```
┌──────────────────────────────────────┐
│  🤖 Agent 执行过程日志 (实验特性)    │
├──────────────────────────────────────┤
│ ⏱️ 总耗时: 3957ms                    │
│ 🎯 流程类型: Agent (自适应编排)      │
│ 📊 执行步骤: 4/4 成功                │
├──────────────────────────────────────┤
│ 详 细 执 行 日 志                    │
├──────────────────────────────────────┤
│ [14:32:05.123] tool_get_user_context │
│   ├─ 状态: ✅ 成功                    │
│   ├─ 耗时: 145ms (1/1)              │
│   └─ 结果: 用户体重=70kg 地点=中关村 │
│                                      │
│ [14:32:05.268] tool_get_today_intake │
│   ├─ 状态: ✅ 成功                    │
│   ├─ 耗时: 89ms (1/1)               │
│   └─ 结果: 今日摄入=2150kcal        │
│                                      │
│ [14:32:05.357] tool_generate_trip...│
│   ├─ 状态: ✅ 成功                    │
│   ├─ 耗时: 3456ms (1/1)             │
│   └─ 结果: 生成4个行程节点           │
│                                      │
│ [14:32:08.813] tool_persist_trip    │
│   ├─ 状态: ✅ 成功                    │
│   ├─ 耗时: 267ms (1/1)              │
│   └─ 结果: tripId=456 保存成功      │
├──────────────────────────────────────┤
│ [查看详细API响应] [复制日志] [关闭]   │
└──────────────────────────────────────┘
```

**实现伪代码**：
```javascript
function AgentExecutionLog({ apiResponse }) {
  const trace = apiResponse.data?.agentTrace || [];
  const totalLatency = trace.reduce((sum, t) => sum + t.latency_ms, 0);

  return (
    <div className="log-container">
      <header className="log-header">
        <span>🤖 Agent 执行过程日志</span>
        <button onClick={() => navigator.clipboard.writeText(JSON.stringify(trace))}>
          复制
        </button>
      </header>
      <div className="log-stats">
        ⏱️ 总耗时: {totalLatency}ms | 📊 步骤: {trace.length}/4
      </div>
      <div className="log-entries">
        {trace.map((entry, idx) => (
          <div key={idx} className="log-entry">
            <div className="entry-header">
              <span className="tool-name">{entry.tool}</span>
              <span className={`status ${entry.ok ? "ok" : "error"}`}>
                {entry.ok ? "✅ 成功" : "❌ 失败"}
              </span>
              <span className="latency">{entry.latency_ms}ms</span>
              {entry.attempt > 1 && (
                <span className="retry">重试({entry.attempt})</span>
              )}
            </div>
          </div>
        ))}
      </div>
    </div>
  );
}
```

---

### 方案C - 简化版本（推荐用于基础应用）

**适用场景**：主要显示最终结果，不需要过程细节

```javascript
function TripResult({ apiResponse }) {
  const flowLabel = apiResponse.flowType === "agent" ? "🤖 AI编排" : "⚙️ 标准流程";

  return (
    <div>
      <h2>{apiResponse.data.title}</h2>
      <p className="flow-badge">{flowLabel}</p>
      {/* 显示行程详情 */}
    </div>
  );
}
```

---

## 3. 后端Print日志映射

### 控制台输出示例

```
[Agent工具] 正在执行【读取用户上下文】(userId=123)
[Agent工具] 【读取用户上下文】完成 健康目标=balanced 体重=70kg
[Agent工具] 正在执行【读取今日摄入热量】(userId=123)
[Agent工具] 【读取今日摄入热量】完成 总摄入=2150kcal 记录数=5
[Agent工具] 正在执行【AI生成行程数据】 query='周末去公园健身' 已摄入=2150kcal
[Agent工具] 【AI生成行程数据】完成 生成行程项4个 标题='周末郊外健身计划'
[Agent工具] 正在执行【落库保存行程】 title='周末郊外健身计划' items=4
[Agent工具] 【落库保存行程】完成 tripId=456 items=4
[Agent执行完成] request_id=a1b2c3d4e5f6 耗时=3957ms 步骤数=4
```

### 日志重定向建议（生产环境）

对于手机应用调试，可在生产环境从日志文件提取信息：

```python
# 使用 route_debug.log 文件获取过程信息
# 路径: /backend/route_debug.log
# 定期清理: 保留最近1000条记录，超过则覆盖

# 前端轮询检查（可选）
GET /api/debug/recent-traces?limit=10
# 返回最近执行的Agent traces
```

---

## 4. 流程类型判别逻辑

前端可根据 `flowType` 字段判别执行路径：

| flowType | 状态 | UI表现 | 用户提示 |
|----------|------|-------|--------|
| `agent` | 正常编排 | 显示每步执行过程 | "正在为您智能规划..." |
| `legacy` | 自动降级 | 简化显示，提示"已自动优化" | "系统已优化流程速度" |
| `legacy` + 原生legacy调用 | 显式legacy | 隐藏执行过程 | "使用标准流程生成" |

---

## 5. 性能优化建议

### 网络传输优化

由于 `agentTrace` 是可选字段，前端可以通过查询参数控制是否返回详细日志：

```javascript
// 请求时附加参数
const params = new URLSearchParams();
params.append('include_trace', debug_mode ? '1' : '0');

fetch(`/api/trip/generate?${params}`, {
  method: 'POST',
  body: JSON.stringify(request),
  headers: { 'Content-Type': 'application/json' }
});
```

**后端对应修改** (可选)：
```python
@router.post("/generate")
async def generate_trip(
    request: GenerateTripRequest,
    include_trace: int = Query(1),  # 默认包含trace
    db: Session = Depends(get_db)
):
    response = trip_service.generate_trip(db, request)
    if not include_trace:
        response.data.agentTrace = None  # 清空trace字段减小响应体
    return response
```

### 前端渲染优化

```javascript
// 虚拟化长列表（>10步时）
import { FixedSizeList } from 'react-window';

function LargeTraceList({ trace }) {
  if (trace.length > 10) {
    return (
      <FixedSizeList
        height={400}
        itemCount={trace.length}
        itemSize={60}
      >
        {({ index, style }) => (
          <TraceItem style={style} trace={trace[index]} />
        )}
      </FixedSizeList>
    );
  }
  return trace.map(t => <TraceItem trace={t} />);
}
```

---

## 6. 错误处理与降级

### 当Agent执行失败时

后端会自动触发 `legacy_fallback`，响应中的 `flowType` 会被设置为 `legacy`。

**前端处理建议**：
```javascript
function handleTripResponse(response) {
  if (response.code !== 200) {
    showError(response.message);
    return;
  }

  if (response.flowType === 'legacy') {
    showWarning('系统已自动采用备用方案生成，结果可能有所不同');
  } else if (response.flowType === 'agent') {
    showSuccess('使用智能规划引擎生成，质量更优');
  }

  displayTrip(response.data);
}
```

---

## 7. 测试建议

### 本地调试

启用 Agent 后，通过以下方式验证可视化功能：

```bash
# 1. 启动后端（Agent模式）
export TRIP_AGENT_ENABLED=1
uvicorn app.main:app --reload

# 2. 在浏览器控制台查看日志
curl -X POST http://localhost:8000/api/trip/generate \
  -H "Content-Type: application/json" \
  -d '{"userId": 1, "query": "周末健身", "preferences": null}'

# 3. 检查响应中的 agentTrace 字段
# 应该包含 4 条执行记录
```

### 前端测试用例

```javascript
describe('Agent可视化', () => {
  it('应该显示Agent执行步骤', () => {
    const response = {
      flowType: 'agent',
      data: {
        agentTrace: [
          { tool: 'tool1', ok: true, latency_ms: 100 },
          { tool: 'tool2', ok: true, latency_ms: 200 }
        ]
      }
    };

    const { getByText } = render(<TripGenerationProgress apiResponse={response} />);
    expect(getByText(/Step 1/)).toBeInTheDocument();
    expect(getByText(/100ms/)).toBeInTheDocument();
  });

  it('应该在Legacy模式下隐藏trace', () => {
    const response = {
      flowType: 'legacy',
      data: { agentTrace: null }
    };

    const { container } = render(<TripGenerationProgress apiResponse={response} />);
    expect(container.querySelector('.agent-trace')).not.toBeInTheDocument();
  });
});
```

---

## 8. 常见问题

### Q: 为什么有时候 `agentTrace` 是 null？
**A:** 当后端自动降级到 legacy 路径时，`agentTrace` 会被清空。检查 `flowType` 字段判别。

### Q: 能否实时流式传输执行步骤（WebSocket）？
**A:** 目前采用轮询 poll 方案。如需实时流，可改造为 Server-Sent Events (SSE) 或 WebSocket，但需后端重构。

### Q: 性能开销有多大？
**A:** 记录 trace 增加 <1% CPU 开销（4步工具），网络传输增加 ~200 bytes，可忽略。

### Q: 是否支持国际化（i18n）？
**A:** 后端 print 使用中文，前端建议独立维护 i18n 键：
```javascript
const toolNames = {
  'tool_get_user_context': t('agent.step.user_context'),
  'tool_get_today_intake': t('agent.step.intake'),
  // ...
};
```

---

## 9. 后续优化方向

- [ ] 支持用户自定义可视化主题（亮/暗色）
- [ ] 集成用户行为分析（哪些步骤最耗时）
- [ ] 支持执行过程分享（截图/分享日志）
- [ ] 实时告警（某步骤超时）
- [ ] A/B 测试（Agent vs Legacy 质量对比）

---

**相关文档**：
- [Route A Implementation Doc](./route_a_trip_agent_orchestrator_impl.md)
- [AGENTS.md](../AGENTS.md)
