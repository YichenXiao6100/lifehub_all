"""
数据库连接配置
"""
from sqlalchemy import create_engine, text
from sqlalchemy.ext.declarative import declarative_base
from sqlalchemy.orm import sessionmaker
from dotenv import load_dotenv
import os

# 加载环境变量
load_dotenv()

# 从环境变量读取数据库配置
DB_HOST = os.getenv("DB_HOST", "localhost")
DB_PORT = os.getenv("DB_PORT", "3306")
DB_USER = os.getenv("DB_USER", "root")
DB_PASSWORD = os.getenv("DB_PASSWORD", "")
DB_NAME = os.getenv("DB_NAME", "lifehub")

# 构建数据库URL
# 格式: mysql+pymysql://用户名:密码@主机:端口/数据库名
DATABASE_URL = f"mysql+pymysql://{DB_USER}:{DB_PASSWORD}@{DB_HOST}:{DB_PORT}/{DB_NAME}?charset=utf8mb4"

# 创建数据库引擎
# echo=True 会在控制台打印SQL语句（开发时有用）
engine = create_engine(
    DATABASE_URL,
    echo=False,  # 生产环境设为False
    pool_pre_ping=True,  # 连接前检查连接是否有效
    pool_recycle=3600,  # 1小时后回收连接
)

# 创建会话工厂
SessionLocal = sessionmaker(autocommit=False, autoflush=False, bind=engine)

# 创建基础模型类
Base = declarative_base()


def get_db():
    """
    获取数据库会话（依赖注入）
    使用方式：
    @app.get("/api/xxx")
    async def some_endpoint(db: Session = Depends(get_db)):
        # 使用 db 进行数据库操作
        pass
    """
    db = SessionLocal()
    try:
        yield db
    finally:
        db.close()


def init_db():
    """
    初始化数据库（创建所有表）
    首次运行时调用此函数创建表结构
    """
    # 导入所有模型，确保它们被注册到Base.metadata
    # 注意：必须在函数内部导入，避免循环导入
    import app.db_models.user
    import app.db_models.diet_record
    import app.db_models.trip_plan
    import app.db_models.trip_item
    import app.db_models.menu_recognition
    import app.db_models.meal_comparison
    import app.db_models.exercise_record
    import app.db_models.ai_call_log
    import app.db_models.chat_session
    import app.db_models.chat_message
    import app.db_models.article_favorite
    
    # 创建所有表
    Base.metadata.create_all(bind=engine)
    _ensure_legacy_columns()
    print("✅ 数据库表创建成功！")


def _ensure_legacy_columns():
    """
    为历史数据库自动补齐缺失列（幂等）。
    说明：create_all 不会为已有表追加新列，所以这里做轻量补列。
    """
    statements = [
        # user 表
        "ALTER TABLE `user` ADD COLUMN `weight` FLOAT DEFAULT NULL COMMENT '体重（kg）'",
        "ALTER TABLE `user` ADD COLUMN `height` FLOAT DEFAULT NULL COMMENT '身高（cm）'",
        "ALTER TABLE `user` ADD COLUMN `age` INT DEFAULT NULL COMMENT '年龄'",
        "ALTER TABLE `user` ADD COLUMN `gender` VARCHAR(10) DEFAULT NULL COMMENT '性别: male/female/other'",
        "ALTER TABLE `user` ADD COLUMN `avatar_url` VARCHAR(500) DEFAULT NULL COMMENT '头像URL/路径'",
        # trip_plan 表
        "ALTER TABLE `trip_plan` ADD COLUMN `route_cache` JSON NULL COMMENT '已生成路线缓存（JSON）'",
        "ALTER TABLE `trip_plan` ADD COLUMN `route_cache_updated_at` TIMESTAMP NULL COMMENT '路线缓存更新时间'",
        "ALTER TABLE `trip_plan` ADD COLUMN `ai_explanation` TEXT NULL COMMENT 'AI生成解释说明（长文，向用户解释依据与执行建议）'",
        "ALTER TABLE `trip_plan` ADD COLUMN `ai_advice_bullets` JSON NULL COMMENT 'AI结构化建议要点，JSON 字符串数组'",
    ]

    applied = []
    with engine.begin() as conn:
        for sql in statements:
            try:
                conn.execute(text(sql))
                col_name = sql.split("`")[3]
                applied.append(col_name)
            except Exception:
                # 字段已存在时会抛错，这里按幂等处理直接忽略
                continue

    if applied:
        print(f"✅ 自动补齐数据库字段: {', '.join(applied)}")


def check_db_connection():
    """
    检查数据库连接是否正常
    """
    try:
        with engine.connect() as conn:
            # SQLAlchemy 2.0 需要使用 text() 包装 SQL 语句
            conn.execute(text("SELECT 1"))
        print("✅ 数据库连接成功！")
        return True
    except Exception as e:
        print(f"❌ 数据库连接失败: {str(e)}")
        return False

