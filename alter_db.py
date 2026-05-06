from app.database import engine
from sqlalchemy import text

with engine.begin() as conn:
    print("Start altering table trip_plan...")
    try:
        conn.execute(text("ALTER TABLE trip_plan ADD COLUMN ai_explanation VARCHAR(2000) COMMENT 'AI生成解释说明';"))
        print("Success!")
    except Exception as e:
        print(f"Error: {e}")
