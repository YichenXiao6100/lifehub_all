-- Phase 71: 运动计划 AI 说明加长 + 结构化要点（与 Plan B 风格对齐）
-- MySQL 8+

ALTER TABLE trip_plan
    MODIFY COLUMN ai_explanation TEXT NULL COMMENT 'AI生成解释说明（长文）';

ALTER TABLE trip_plan
    ADD COLUMN ai_advice_bullets JSON NULL COMMENT 'AI结构化建议要点 JSON 数组' AFTER ai_explanation;
