# 知食慧动 前端说明文档

## 1. 前端定位

知食慧动前端是面向 Android 的健康行为干预应用客户端。
它将后端能力组织为可感知、可执行、可复盘的用户旅程，重点解决“知道但做不到”的执行断层问题。

## 2. 技术栈

- 语言：Kotlin
- UI：Jetpack Compose + Material 3
- 架构：MVVM（ViewModel + StateFlow）
- 网络：Retrofit + OkHttp + Gson
- 图片：Coil
- 导航：Navigation Compose
- 异步：Kotlin Coroutines
- 本地存储：DataStore（用户配置）、Room（离线能力扩展）
- 地图与定位：高德地图 SDK + Google Play Services Location
- 图表：Vico
- 端侧推理：ONNX Runtime Android（阶段能力）

## 3. 目录结构

前端核心目录：frontend/app/src/main/java/com/example/lifehub

- navigation：全局路由与底部导航
- ui/screen：页面级 Composable
- ui/components：通用视觉组件
- viewmodel：状态管理与业务调用
- network：ApiService 接口定义、RetrofitClient 鉴权与网络配置
- data：请求/响应数据模型、会话模型

## 4. 界面设计原则

### 4.1 视觉目标

- 健康场景的低压力视觉：以浅绿、浅蓝、低饱和中性色为主
- 卡片化信息分层：提升扫描效率，减少首屏认知负荷
- 高可读文本层级：标题、次级说明、状态提示清晰分层

### 4.2 页面风格概览

1. 首页（Home）
- 今日健康概览卡片突出“剩余热量”核心数字
- 快捷入口直达菜单识别、AI 运动
- 最近计划模块承接运动执行路径

2. 饮食中心（DietCenter）
- 围绕饮食识别、记录、统计、推荐构建入口矩阵
- 热量分析入口与统计页打通，减少路径错误

3. 发现页（Discovery）
- 顶部搜索 + 刷新胶囊按钮
- 文章列表卡片化展示，支持收藏心形即时反馈
- 无图场景依赖后端兜底封面，确保视觉完整性

4. 推荐页（Recommendation）
- 轻绿色渐变背景，强调健康主题
- 餐次筛选器（早餐/午餐/晚餐/加餐）
- 推荐摘要卡 + 推荐列表，形成决策闭环

5. 个人中心（Profile）
- 头像上传与首字母兜底显示
- 数据卡片（体重、运动、饮食、计划）快速总览
- 入口聚合（周报、热量统计、收藏、离线包）

## 5. 用户交互体验设计

### 5.1 关键交互链路

1. 饮食识别链路
拍照识别 -> 营养分析 -> 饮食记录 -> 今日统计变化

2. 推荐执行链路
推荐页选餐次 -> 查看可解释推荐理由 -> 执行饮食决策

3. 运动执行链路
AI 运动生成计划 -> 轨迹跟踪 -> 运动结算 -> 统计复盘

4. 发现内容链路
发现列表浏览 -> 文章详情 -> 收藏/取消收藏 -> 我的收藏复用

5. 个人管理链路
登录/注册 -> 偏好设置 -> 头像上传 -> 数据总览

### 5.2 反馈机制

- 加载反馈：CircularProgressIndicator、占位状态
- 错误反馈：ErrorCard/提示文案 + 重试入口
- 成功反馈：状态流更新、UI 即时刷新
- 认证反馈：401 拦截后触发统一失效事件，回到登录

### 5.3 体验一致性

- 所有业务页面采用 StateFlow 单向数据流
- 底部导航保留 Tab 状态与恢复能力
- 相对路径图片统一转换绝对地址（含头像和餐食图片）

## 6. 交互与状态管理架构

### 6.1 ViewModel 分层

- FoodViewModel：饮食识别、记录、推荐、餐前餐后
- TripViewModel：计划生成、计划列表、详情、Plan B
- ExerciseViewModel：运动跟踪与历史
- StatsViewModel：多维统计
- ArticleViewModel：发现页、详情、收藏状态管理
- UserViewModel：用户偏好、登录注册、头像上传

### 6.2 状态模式

常用状态范式：
- Idle
- Loading
- Success(data)
- Error(message)

优点：
- 页面逻辑清晰
- 便于测试
- 异常场景覆盖完整

## 7. 网络与鉴权设计

### 7.1 网络层

- ApiService 统一定义全部 REST 接口
- RetrofitClient 提供 BASE_URL 注入、超时、日志、拦截器

### 7.2 鉴权策略

- 公开接口白名单不加 token
- 受保护接口自动添加 Authorization
- 401 统一触发会话失效事件，降低页面散落处理成本

### 7.3 环境切换

BASE_URL 支持从 local.properties 或 gradle 参数注入：
- 模拟器默认 http://10.0.2.2:8000/
- 真机可配置局域网地址

## 8. 安装与运行

### 8.1 开发环境

- Android Studio（建议最新稳定版）
- JDK 11+
- Android SDK 26+

### 8.2 本地配置

在 frontend/local.properties 中设置：

- BASE_URL=http://你的后端地址:8000/
- AMAP_API_KEY=你的高德地图 key

### 8.3 构建运行

1. 打开 frontend 工程
2. 同步 Gradle
3. 选择模拟器或真机
4. 运行 app 模块

## 9. 可用性与性能实践

- 页面按需请求，避免无效全量刷新
- 列表使用 LazyColumn，降低渲染开销
- 网络超时按业务场景分级（读超时更长，适配 AI 分析）
- 图片加载统一交给 Coil，避免重复实现

## 10. 已落地体验亮点

1. 发现页收藏功能
- 卡片心形按钮即时切换
- 与我的收藏页双向同步

2. 头像交互
- 一键选图上传
- 头像未设置时自动显示昵称首字母

3. 推荐页视觉升级
- 更轻的健康主题色
- 信息层级更明确
- 决策路径更短

4. 热量分析入口修正
- 饮食中心“热量分析”正确进入统计页面

## 11. 未来优化方向

- 高级动效与过渡动画统一规范
- 无障碍支持（字体缩放、读屏标签）
- 前端埋点体系，完善行为漏斗分析
- 离线能力与弱网容错进一步增强

## 12. 答辩建议配图点位（请手动补图）

1. 首页、饮食中心、运动规划、发现页、个人中心五联屏
- 建议文件：images/frontend_screens_5in1.png

2. 发现页收藏前后对比图
- 建议文件：images/frontend_discovery_favorite_compare.png

3. 推荐页视觉改版前后对比图
- 建议文件：images/frontend_recommend_compare.png

4. 头像上传流程截图
- 建议文件：images/frontend_avatar_upload_flow.png

5. 前端导航结构图
- 建议文件：images/frontend_navigation_map.png
