-- ============================================================
-- Phase 60: 收藏功能与头像字段
-- ============================================================

ALTER TABLE `user`
ADD COLUMN `avatar_url` varchar(500) DEFAULT NULL COMMENT '头像URL/路径' AFTER `gender`;

CREATE TABLE IF NOT EXISTS `article_favorite` (
  `id` int NOT NULL AUTO_INCREMENT,
  `user_id` int NOT NULL COMMENT '用户ID',
  `article_id` varchar(64) NOT NULL COMMENT '文章ID',
  `title` varchar(255) NOT NULL COMMENT '文章标题',
  `summary` varchar(1000) NOT NULL COMMENT '文章摘要',
  `cover_image` varchar(500) DEFAULT NULL COMMENT '封面图URL',
  `source_name` varchar(100) NOT NULL COMMENT '来源名称',
  `article_url` varchar(1000) NOT NULL COMMENT '原文链接',
  `category` varchar(50) NOT NULL COMMENT '分类',
  `tags` json DEFAULT NULL COMMENT '标签',
  `publish_time` varchar(64) NOT NULL COMMENT '发布时间',
  `created_at` timestamp NULL DEFAULT CURRENT_TIMESTAMP COMMENT '收藏时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_user_article_favorite` (`user_id`, `article_id`),
  KEY `idx_article_favorite_user` (`user_id`),
  CONSTRAINT `fk_article_favorite_user` FOREIGN KEY (`user_id`) REFERENCES `user` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='文章收藏表';
