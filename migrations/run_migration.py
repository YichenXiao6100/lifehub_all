"""
执行数据库迁移脚本（补齐历史库缺失列）
"""
import os
import sys
from dotenv import load_dotenv

# 加载环境变量
load_dotenv()

# 添加项目路径
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

def run_migration():
    """执行数据库迁移"""
    import pymysql
    
    # 从环境变量获取数据库配置
    db_config = {
        'host': os.getenv('DB_HOST', 'localhost'),
        'port': int(os.getenv('DB_PORT', 3306)),
        'user': os.getenv('DB_USER', 'root'),
        'password': os.getenv('DB_PASSWORD', ''),
        'database': os.getenv('DB_NAME', 'lifehub')
    }
    
    print(f"连接数据库: {db_config['host']}:{db_config['port']}/{db_config['database']}")
    
    try:
        conn = pymysql.connect(**db_config)
        cursor = conn.cursor()
        
        migrations = [
            # user
            ("user", "weight", "ALTER TABLE `user` ADD COLUMN `weight` FLOAT DEFAULT NULL COMMENT '体重（kg）'"),
            ("user", "height", "ALTER TABLE `user` ADD COLUMN `height` FLOAT DEFAULT NULL COMMENT '身高（cm）'"),
            ("user", "age", "ALTER TABLE `user` ADD COLUMN `age` INT DEFAULT NULL COMMENT '年龄'"),
            ("user", "gender", "ALTER TABLE `user` ADD COLUMN `gender` VARCHAR(10) DEFAULT NULL COMMENT '性别: male/female/other'"),
            ("user", "avatar_url", "ALTER TABLE `user` ADD COLUMN `avatar_url` VARCHAR(500) DEFAULT NULL COMMENT '头像URL/路径'"),
            # trip_plan
            ("trip_plan", "route_cache", "ALTER TABLE `trip_plan` ADD COLUMN `route_cache` JSON NULL COMMENT '已生成路线缓存（JSON）'"),
            ("trip_plan", "route_cache_updated_at", "ALTER TABLE `trip_plan` ADD COLUMN `route_cache_updated_at` TIMESTAMP NULL COMMENT '路线缓存更新时间'"),
            ("trip_plan", "ai_explanation", "ALTER TABLE `trip_plan` ADD COLUMN `ai_explanation` TEXT NULL COMMENT 'AI生成解释说明（长文，向用户解释依据与执行建议）'"),
            ("trip_plan", "ai_advice_bullets", "ALTER TABLE `trip_plan` ADD COLUMN `ai_advice_bullets` JSON NULL COMMENT 'AI结构化建议要点，JSON 字符串数组'"),
        ]

        print("开始迁移缺失字段...")
        for table_name, column_name, sql in migrations:
            cursor.execute("""
                SELECT 1 FROM INFORMATION_SCHEMA.COLUMNS
                WHERE TABLE_SCHEMA = %s AND TABLE_NAME = %s AND COLUMN_NAME = %s
            """, (db_config['database'], table_name, column_name))
            exists = cursor.fetchone() is not None
            if exists:
                print(f"  ⏭️ {table_name}.{column_name} 已存在，跳过")
                continue
            print(f"  ➕ 添加字段: {table_name}.{column_name}")
            try:
                cursor.execute(sql)
                conn.commit()
                print(f"  ✅ 成功添加 {table_name}.{column_name}")
            except Exception as e:
                print(f"  ⚠️ 添加 {table_name}.{column_name} 失败: {e}")
        
        cursor.close()
        conn.close()
        print("\n✅ 数据库迁移完成!")
        return True
        
    except Exception as e:
        print(f"❌ 数据库迁移失败: {e}")
        return False


if __name__ == "__main__":
    success = run_migration()
    sys.exit(0 if success else 1)
