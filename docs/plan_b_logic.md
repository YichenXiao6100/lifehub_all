# Plan B（天气动态室内替代方案）逻辑说明与测试指南

本文描述当前实现中 Plan B 的完整数据流、决策依据、高德地点推荐与**强制触发**方式，便于联调与维护。

---

## 1. 如何测试 Plan B

### 1.1 前置条件

- 后端可访问，数据库中存在有效的 `trip_plan`（运动计划）及关联的 `trip_item`。
- **天气与地理编码**：实况天气走高德，需配置环境变量 `AMAP_KEY`（与 `poi_service`、`weather_service` 共用）。未配置时天气拉取可能失败，评估会退化为「无法获取天气数据」等分支。
- **高德 POI**：`POIService` 在 `AMAP_KEY` 非空时才会请求周边/关键词检索；否则仍会返回带 `is_fallback: true` 的兜底地点条目，便于前端展示与点击跳转说明。

### 1.2 接口测试（推荐）

请求：

```http
GET /api/trip/plan-b/{plan_id}?force=false
```

- 默认 `force` 为 `false`：仅当服务端判定**恶劣天气**（见下文）时，`data.need_plan_b` 为 `true` 并返回室内方案与地点建议。

**强制 Plan B（无视好天气）**：

```http
GET /api/trip/plan-b/{plan_id}?force=true
```

等价写法：`force=1`（FastAPI 对布尔查询参数通常接受 `true`/`1`）。

示例（本地）：

```text
curl "http://localhost:8000/api/trip/plan-b/1?force=true"
```

关注响应字段：

| 字段 | 含义 |
|------|------|
| `data.need_plan_b` | 是否展示 Plan B（强制时为 `true`） |
| `data.forced_trigger` | 本次是否在「需要 Plan B」前提下由 `force` 触发（用于前端显示「测试强制」徽标；逻辑为 `force && need_plan_b`） |
| `data.reason` | 触发说明（强制且天气良好时与天气无关的说明文案） |
| `data.advice_bullets` | 结构化建议要点 |
| `data.detailed_advice` | 合并叙述 + 若有真实高德 POI 会追加首选场馆一句 |
| `data.alternative_locations` | 高德 POI 列表或兜底项（至少一条可展示记录） |

### 1.3 Android 端测试

1. 打开**运动计划详情页**（`TripDetailPage`）。
2. 页面加载后会自动请求一次 Plan B（`force=false`），与天气横幅、Plan B 卡片联动。
3. 在 Plan B 区域底部有按钮：**「强制加载 Plan B（测试）」**（`WeatherAlert.kt` 中 `PlanBSection`）。
4. 点击后调用 `TripViewModel.fetchPlanB(planId, force = true)`，即 Retrofit：`GET .../plan-b/{id}?force=true`。
5. 若成功且 `need_plan_b == true`，卡片上可出现 **「测试强制」** 徽标（`data.forced_trigger == true` 时）。

---

## 2. 「强制 Plan B」是否已开启？开关在哪里？

- **没有**单独的全局配置文件或环境变量叫「开启强制 Plan B」。功能已**内置在接口与 App 中**，按需通过参数/按钮触发。
- **后端开关位置**：查询参数 `force`，定义在 `backend/app/routers/trip.py` 的路由 `GET /plan-b/{plan_id}`，默认 `False`。
- **业务逻辑位置**：`backend/app/services/trip_service.py` 中函数 `get_plan_b(db, plan_id, force=False)`；`need_plan_b = weather_eval["is_bad_weather"] or force`。
- **前端开关位置**：
  - 网络层：`frontend/app/src/main/java/com/example/lifehub/network/ApiService.kt` 的 `getPlanB(..., @Query("force") force: Boolean = false)`。
  - UI：`frontend/app/src/main/java/com/example/lifehub/ui/components/WeatherAlert.kt` 的 `PlanBSection`（底部 `OutlinedButton`）。
  - 调用处：`frontend/app/src/main/java/com/example/lifehub/ui/screen/TripDetailPage.kt` 传入 `planId` 与 `onForcePlanB`。

---

## 3. Plan B 逻辑复盘（后端）

### 3.1 总流程

```mermaid
flowchart TD
    A[GET plan-b / plan_id] --> B[加载 TripPlan + User]
    B --> C[拉取实况天气]
    C --> D[evaluate_weather]
    D --> E{need_plan_b = 坏天气 OR force}
    E -->|否| F[返回 need_plan_b=false]
    E -->|是| G[generate_plan_b 室内组合]
    G --> H[组装 advice_bullets / detailed_advice]
    H --> I[解析搜索坐标 + 高德 POI]
    I --> J[返回 PlanBData]
```

入口：`trip_service.get_plan_b`（`backend/app/services/trip_service.py`）。

### 3.2 天气数据来源

- 若计划有 `latitude` / `longitude`：`weather_service.get_weather_by_coords`（逆地理 + 高德实况）。
- 否则若有 `destination`：`get_weather_by_address`（地理编码 + 实况）。
- 异常时 `weather_data` 可能为 `None`，随后 `evaluate_weather(None)` 得到偏保守的「未知」评估（通常不触发坏天气，除非配合 `force`）。

### 3.3 天气评估 `evaluate_weather`（`weather_service.py`）

综合因素包括：

- **WMO 天气代码**或高德**中文天气现象**文本映射的严重程度（good / mild / moderate / severe）。
- **极端温度**：低于约 -10℃ 或高于约 38℃ 会抬高严重度并写入 `warnings`。
- **大风**：风速约 ≥50 km/h（由高德风力等级换算）抬高严重度。
- **湿度与体感**：例如高湿 + 高温的闷热组合、高湿中温、高温低湿补水提示等，写入 `warnings` 并可能抬高 `severity`。
- **`is_bad_weather`**：`severity` 为 `moderate` 或 `severe` 时为 `true`。

输出进入 `WeatherAssessment`（含 `humidity` 等字段）供前端展示。

### 3.4 是否生成 Plan B

```text
need_plan_b = is_bad_weather OR force
```

- `reason`：默认拼接天气描述与建议；若 `force and not is_bad_weather`，改为说明「用户强制请求…与实况天气无关」。

### 3.5 室内方案 `generate_plan_b`（`weather_service.py`）

输入：原计划 `trip_item` 汇总的 `place_name/type/duration/cost`、用户体重、`weather_eval`、**主导** `place_type`（出现次数最多）、**总时长**。

- **热量目标**：各 item 的 `cost` 之和作为 kcal 目标；若全为 0，则用默认「步行 30 分钟」类 METs 估算。
- **`_select_indoor_alternatives`**：从内置 `INDOOR_EXERCISES` 库中选最多 3 种不同类型，按 METs 与「锚定强度」接近程度排序；`severe` 或闷热类 warning 时略降低锚定 METs，偏向可控强度；若主导类型偏健身房，优先穿插力量类。
- 每项生成 **`rationale`** 短文案（热身、强度、与原计划有氧类型匹配、长时长拆分提示等）。

### 3.6 结构化建议与叙述

在 `get_plan_b` 内组装的 `advice_bullets` 大致包括：

- 原计划热量、总时长、主导场景类型与室内组合目标说明；
- 天气 `warnings` 逐条；
- 有温湿度时补充室内空调环境建议；
- 完成顺序与酌情减量建议。

`detailed_advice` 默认由上述 bullets 拼接；若首个高德 POI 非兜底，再追加一句「首选替代地点…」。

### 3.7 高德替代地点（`poi_service.py` + `get_plan_b`）

1. **搜索坐标**：优先计划自带经纬度；否则对 `destination` 做 `geocode_address`。
2. **`AMAP_KEY` 可用且有坐标**：`search_for_exercise(..., exercise_type="indoor", radius=4000)` 周边检索。
3. **仍为空**且天气结果中有 `city`：按关键词「综合体育馆 / 健身中心 / 羽毛球馆」调用 `search_text`（市内）。
4. **仍为空**：全国向 `search_text("健身房")`（仍带参考点算距离）。
5. **仍无结果**：写入一条带 `is_fallback: true` 的说明型记录（保证列表至少一条）；无坐标时另有「缺坐标」兜底文案。
6. **POI 异常**：捕获异常后追加文案，并视情况写入 `fallback_after_error` 记录。

前端对非 `(0,0)` 坐标可点击跳转高德 URI 标记页（见 `WeatherAlert.kt` 中 `PlanBLocationCard`）。

### 3.8 响应模型要点（`app/models/trip.py`）

- `PlanBData`：`original_duration_minutes`、`advice_bullets`、`forced_trigger`、`alternative_locations`、`detailed_advice` 等与前端 `WeatherData.kt` / `PlanBCard` 对齐。
- `PlanBAlternative`：`rationale`。
- `WeatherAssessment`：`humidity`。

---

## 4. 与前端模块对应关系

| 后端 | 前端 |
|------|------|
| `PlanBResponse` | `PlanBResponse` / `PlanBData`（`WeatherData.kt`） |
| `PlanBAlternative.rationale` | `PlanBAlternative.rationale` |
| `alternative_locations[]` | `PlanBLocationRow` 列表 |
| `GET ...?force=` | `ApiService.getPlanB(planId, force)` |
| — | `PlanBSection`、`PlanBCard`（`WeatherAlert.kt`） |

---

## 5. 相关文件索引

| 职责 | 路径 |
|------|------|
| 路由 | `backend/app/routers/trip.py` |
| 编排与 POI | `backend/app/services/trip_service.py` |
| 天气评估与室内 METs 方案 | `backend/app/services/weather_service.py` |
| 高德 POI | `backend/app/services/poi_service.py` |
| 模型 | `backend/app/models/trip.py` |
| 单测参考 | `backend/test/test_phase32_weather_plan_b.py` |
| 前端 API | `frontend/.../network/ApiService.kt` |
| 前端 VM | `frontend/.../viewmodel/TripViewModel.kt` |
| 前端 UI | `frontend/.../ui/components/WeatherAlert.kt`、`TripDetailPage.kt` |

---

*文档版本随代码迭代，若接口字段变更请同步更新本节。*
