# 知食慧动 后端说明文档

## 1. 后端定位

知食慧动后端基于 FastAPI，面向“饮食-运动-复盘”闭环提供可组合的 AI 能力与业务 API。
核心目标：在真实生活场景下，将识别、推荐、执行、复盘四段链路打通，并保证可扩展、可回退、可观测。

## 2. 技术栈与版本

- Web 框架：FastAPI
- 应用服务器：Uvicorn
- ORM：SQLAlchemy 2.x
- 数据库：MySQL 8.0
- 鉴权：JWT（access token + refresh token）
- AI 平台：
  - 通义千问（DASHSCOPE）
  - 火山引擎豆包（ARK）
- 向量检索：ChromaDB（embedded 持久化）
- 嵌入模型：BAAI/bge-m3（sentence-transformers）
- 图像与文件：python-multipart、本地 uploads 目录

参考依赖文件：requirements.txt

## 3. 目录与模块设计

后端核心目录：backend/app

### 3.1 路由层（routers）

- food.py：菜单识别、营养分析、饮食记录、过敏原检测、推荐、餐前餐后对比
- trip.py：运动计划生成、路线生成、Plan B、离线包
- weather.py：天气查询与天气驱动策略
- stats.py：热量/营养/目标达成/运动频率统计
- exercise.py：运动过程记录与历史查询
- discovery.py：发现页内容聚合、文章收藏
- user.py：注册登录、偏好管理、头像上传、数据遗忘
- chat.py：AI 会话与消息存储

### 3.2 服务层（services）

- food_service.py：饮食主流程编排
- food_ai_service.py：豆包 AI 识别与营养分析
- recommendation_service.py：个性化菜品推荐评分
- trip_service.py：运动计划业务主编排
- weather_service.py：天气评估与替代方案
- mets_service.py：METs 热量消耗计算
- discovery_service.py：资讯聚合、缓存刷新、封面回退、收藏管理
- nutrition_rag_service.py / recipe_graph_service.py / exercise_rag_service.py：三套 RAG 检索
- vector_service.py / embedding_service.py：向量库与向量化基础设施
- agent_orchestrator/trip_agent_orchestrator.py：Trip Agent 编排器（可开关）
- ai_log_service.py：AI 调用日志

### 3.3 数据层

- db_models：SQLAlchemy 实体（user、diet_record、trip_plan、trip_item、meal_comparison、article_favorite 等）
- crud：按实体封装数据读写
- migrations：全量建表与阶段迁移脚本

### 3.4 运行与基础设施层

- database.py：数据库连接与初始化
- dependencies.py：依赖注入、鉴权用户解析
- main.py：应用入口、CORS、路由注册、生命周期任务
- cache/discovery_articles.json：发现页缓存
- uploads：头像、餐前餐后等文件落地目录

## 4. 关键创新点

### 4.1 多模型协同与回退

- 菜品识别/分析优先豆包 AI
- 菜品分析、菜单识别在失败场景可回退到通义千问链路
- Trip 生成支持 legacy 与 Agent 两种流程，按环境变量切换（TRIP_AGENT_ENABLED）

### 4.2 “可执行”推荐而非静态建议

- 饮食推荐结合用户目标、剩余热量、历史偏好与过敏原过滤
- 运动计划结合今日摄入与用户体重，输出可执行计划项
- 天气不适配时自动生成 Plan B，提升执行连续性

### 4.3 RAG 深度接线业务链路

- 营养分析：nutrition_knowledge
- 过敏原增强检测：recipe_knowledge_graph
- 运动 METs 扩展：exercise_knowledge

RAG 并非独立演示能力，而是直接参与真实接口决策逻辑。

### 4.4 发现页异步缓存架构

- API 默认返回本地缓存，确保低延迟稳定响应
- 后台定时任务异步刷新资讯源，避免外部网络波动阻塞主请求
- 文章封面缺失时按类别兜底回退，提高页面完整性

## 5. 数据库设计说明

核心表（详见 migrations/create_db.sql）：

1. user
- 用户账号、健康目标、过敏原、身体参数（体重/身高/年龄/性别）、头像地址

2. diet_record
- 用户饮食条目与营养数据，支撑摄入统计与推荐反馈

3. menu_recognition
- 菜单识别结果留存，支持回溯与连续分析

4. trip_plan + trip_item
- 运动计划主从结构，支持多天、多项活动

5. meal_comparison
- 餐前餐后图像特征与净摄入计算结果

6. article_favorite
- 用户收藏文章，联合唯一键（user_id, article_id）防重复

设计要点：
- 高读频场景配置必要索引（如 user_id + 日期）
- 主链路实体均有时间戳，便于复盘分析
- JSON 字段用于弹性存储标签、过敏原、同行人等半结构化信息

## 6. 关键算法与策略

### 6.1 推荐算法（RecommendationService）

评分流程：

1. 读取用户目标、身体参数、过敏原
2. 用 Mifflin-St Jeor 公式估算 BMR，再结合活动系数得到 TDEE
3. 按目标调整热量目标（减脂/增肌/控糖/均衡）
4. 计算当日剩余热量配额
5. 候选菜多因子打分：
- 目标匹配
- 热量配额适配
- 历史偏好加权
- 过敏原硬过滤
6. 输出透明推荐理由与标签

### 6.2 METs 热量计算（METsService）

消耗热量计算公式：

kcal = METs × 体重(kg) × 时间(h)

特性：
- 内置常见运动 METs 值
- 中文/英文运动名称映射
- 静态表未命中时回退 exercise RAG 扩展

### 6.3 Trip Agent 编排（可开关）

- 工具化拆分：用户上下文读取、摄入读取、AI 生成、持久化入库
- 预算控制：步骤数、工具调用次数、总耗时
- 失败降级：异常自动回退 legacy 流程
- 全链路 trace：记录每步耗时与错误，便于答辩展示工程性

### 6.4 发现页资讯聚合策略

- 多源聚合 + 统一摘要结构化
- 本地缓存优先返回
- 封面缺失按类别回退默认图
- 收藏接口支持增删查列，前后端一致性强

## 7. API 设计与安全

### 7.1 统一 API 风格

- RESTful 路由设计
- 统一 code/message/data 响应结构
- 文档地址：/docs、/redoc

### 7.2 鉴权

- 登录发放 access token + refresh token
- 受保护接口通过 Authorization: Bearer token 访问
- token 刷新接口降低频繁登录成本

### 7.3 安全与鲁棒性

- 密码哈希存储（bcrypt）
- 上传文件类型校验（头像 jpg/jpeg/png/webp）
- 后台任务异常隔离，不影响主请求链路

## 8. 部署架构

### 8.1 本地开发

- Python 3.11
- MySQL 8.0
- uvicorn 启动 FastAPI

### 8.2 Docker 部署

- docker-compose.yml 提供 mysql + backend 双服务
- 挂载 data 与 uploads，保证向量库和上传文件持久化

## 9. 安装与启动

### 9.1 环境变量

在 backend/.env 中配置：

- DASHSCOPE_API_KEY
- ARK_API_KEY
- DB_HOST / DB_PORT / DB_USER / DB_PASSWORD / DB_NAME
- JWT_SECRET_KEY

### 9.2 手动启动

1. 创建并激活虚拟环境
2. 安装依赖：pip install -r requirements.txt
3. 执行数据库脚本：migrations/create_db.sql（或按 phase 脚本增量迁移）
4. 启动：uvicorn app.main:app --host 0.0.0.0 --port 8000 --reload

### 9.3 Docker 启动

1. 在 backend 目录执行 docker compose up -d --build
2. 访问 http://localhost:8000/docs 验证 API

## 10. 可观测性与测试

- 日志：trip 路由支持 route_debug.log 跟踪
- AI 调用：支持调用日志查询，便于成本与质量审计
- 测试：backend/test 下包含多阶段接口测试与集成测试

## 11. 版本边界与演进方向

当前完成：
- 饮食识别与推荐闭环
- 运动规划、跟踪、复盘闭环
- 发现页聚合与收藏、用户头像、统计分析

规划方向：
- 家属端/医生端协同
- 高风险预警与应急联动
- 更完整的个体长期健康干预模型

## 12. 答辩建议配图点位（请手动补图）

1. 后端总体模块图
- 建议位置：本节后追加图片
- 文件名建议：images/backend_arch.png

2. 数据库 ER 图
- 建议位置：数据库设计章节后
- 文件名建议：images/backend_er.png

3. 推荐算法流程图
- 建议位置：关键算法章节后
- 文件名建议：images/backend_recommend_flow.png

4. Trip Agent 分流与降级流程图
- 建议位置：Trip Agent 章节后
- 文件名建议：images/backend_trip_agent_flow.png

5. Swagger 接口截图
- 建议位置：API 设计章节后
- 文件名建议：images/backend_swagger.png
