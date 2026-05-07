"""
智能生活服务工具 - FastAPI主应用
"""
from contextlib import asynccontextmanager
from fastapi import FastAPI
from fastapi.middleware.cors import CORSMiddleware
from dotenv import load_dotenv
import os
import logging
import asyncio

# 导入数据脱敏中间件

# 加载环境变量
load_dotenv()

from app.utils.runtime_env import configure_runtime_environment

configure_runtime_environment()

# 导入路由
from app.routers import food_router
from app.routers import user as user_router
from app.routers import trip as trip_router
from app.routers import weather as weather_router
from app.routers import stats as stats_router
from app.routers import exercise as exercise_router
from app.routers import chat as chat_router
from app.routers import discovery as discovery_router

# 导入数据库
from app.database import check_db_connection, init_db
from app.services import discovery_service

logger = logging.getLogger(__name__)


async def _background_refresh_discovery_cache():
    """
    后台定时任务：每60秒刷新一次发现页缓存
    不阻塞其他API请求，即使网络超时也不会中断服务
    """
    await asyncio.sleep(10)  # 启动10秒后开始首次刷新（等待应用完全启动）

    while True:
        try:
            logger.info("开始后台刷新发现页缓存...")
            await discovery_service.refresh_discovery_sources_async()
            logger.info("发现页缓存刷新完成")
        except Exception as e:
            logger.error("后台刷新发现页缓存失败: %s", str(e))

        # 每60秒刷新一次
        await asyncio.sleep(60)


@asynccontextmanager
async def lifespan(app: FastAPI):
    """
    应用生命周期管理（启动和关闭事件）
    替代已弃用的 @app.on_event("startup") 和 @app.on_event("shutdown")
    """
    # 启动时执行
    print("🚀 应用启动中...")
    # 检查数据库连接
    if check_db_connection():
        print("✅ 数据库连接正常")
        # 自动初始化数据库表（如果不存在则创建，已存在则跳过）
        try:
            init_db()
            print("✅ 数据库表初始化完成")
        except Exception as e:
            print(f"⚠️  数据库表初始化警告: {e}")
    else:
        print("⚠️  警告：数据库连接失败，请检查配置")

    # 启动后台任务：定期刷新发现页缓存
    try:
        background_task = asyncio.create_task(_background_refresh_discovery_cache())
        print("✅ 后台发现页缓存刷新任务已启动")
    except Exception as e:
        print(f"⚠️  后台任务启动失败: {e}")
        background_task = None

    yield  # 应用运行期间

    # 关闭时执行（如果需要清理资源，在这里添加）
    if background_task:
        background_task.cancel()
        try:
            await background_task
        except asyncio.CancelledError:
            pass
    print("🛑 应用关闭中...")


# 创建FastAPI应用
app = FastAPI(
    title="知食慧动API",
    description="提供健康管理、饮食分析与出行规划等AI驱动服务",
    version="1.0.0",
    docs_url="/docs",
    redoc_url="/redoc",
    lifespan=lifespan  # 使用新的lifespan事件处理器
)

# 配置CORS（跨域资源共享）
app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],  # 开发阶段允许所有来源，生产环境需要限制
    allow_credentials=True,
    allow_methods=["*"],
    allow_headers=["*"],
)

# 注册数据脱敏中间件（Phase 54）



# 注册路由
app.include_router(food_router)
app.include_router(user_router.router)
app.include_router(trip_router.router)
app.include_router(weather_router.router)
app.include_router(stats_router.router)
app.include_router(exercise_router.router)
app.include_router(chat_router.router)
app.include_router(discovery_router.router)


@app.get("/")
def root():
    """根路径"""
    return {
        "message": "知食慧动API",
        "version": "1.0.0",
        "docs": "/docs"
    }


@app.get("/health")
def health_check():
    """健康检查"""
    api_key_set = bool(os.getenv("DASHSCOPE_API_KEY"))
    return {
        "status": "ok",
        "api_key_configured": api_key_set
    }


if __name__ == "__main__":
    import uvicorn
    import sys

    host = os.getenv("HOST", "0.0.0.0")
    port = int(os.getenv("PORT", 8000))
    # 在打包为可执行文件（PyInstaller）时禁用 reload，避免不停重载
    is_frozen = getattr(sys, "frozen", False)
    env_reload = os.getenv("RELOAD")  # 可通过设置 RELOAD=1 在开发模式下强制启用
    reload_enabled = (not is_frozen) and (env_reload == "1" or env_reload is None)
    if is_frozen:
        print("⚙️ 检测到打包运行环境（frozen），禁用自动重载 reload")
    elif env_reload == "0":
        print("⚙️ RELOAD=0，禁用自动重载 reload")
    elif env_reload == "1":
        print("⚙️ RELOAD=1，启用自动重载 reload")

    workers = int(os.getenv("UVICORN_WORKERS", "1"))
    if reload_enabled and workers > 1:
        print("⚙️ 已启用 reload，多 worker 无效，使用 workers=1")
        workers = 1

    if reload_enabled:
        uvicorn.run(app=app, host=host, port=port, reload=True)
    else:
        uvicorn.run(
            app=app,
            host=host,
            port=port,
            reload=False,
            workers=max(1, workers),
        )
