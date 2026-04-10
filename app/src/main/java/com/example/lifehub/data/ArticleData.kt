package com.example.lifehub.data

import com.google.gson.annotations.SerializedName

/** 文章列表项 */
data class Article(
        @SerializedName("id") val id: String,
        @SerializedName("title") val title: String,
        @SerializedName("summary") val summary: String,
        @SerializedName("cover_image") val coverImage: String?,
        @SerializedName("source_name") val sourceName: String,
        @SerializedName("source_url") val sourceUrl: String,
        @SerializedName("article_url") val articleUrl: String,
        @SerializedName("category") val category: String,
        @SerializedName("tags") val tags: List<String> = emptyList(),
        @SerializedName("publish_time") val publishTime: String
)

/** 文章详情 */
data class ArticleDetail(
        @SerializedName("id") val id: String,
        @SerializedName("title") val title: String,
        @SerializedName("summary") val summary: String,
        @SerializedName("content") val content: String,
        @SerializedName("source_name") val sourceName: String,
        @SerializedName("source_url") val sourceUrl: String,
        @SerializedName("article_url") val articleUrl: String,
        @SerializedName("cover_image") val coverImage: String?,
        @SerializedName("category") val category: String,
        @SerializedName("tags") val tags: List<String> = emptyList(),
        @SerializedName("publish_time") val publishTime: String,
        @SerializedName("fetched_at") val fetchedAt: String,
        @SerializedName("reading_minutes") val readingMinutes: Int
)

/** 获取文章列表响应 */
data class ArticleListResponse(
        @SerializedName("code") val code: Int,
        @SerializedName("message") val message: String?,
        @SerializedName("data") val data: ArticleListData?
)

/** 文章列表数据 */
data class ArticleListData(
        @SerializedName("items") val items: List<Article> = emptyList(),
        @SerializedName("total") val total: Int = 0,
        @SerializedName("limit") val limit: Int = 10,
        @SerializedName("offset") val offset: Int = 0,
        @SerializedName("has_more") val hasMore: Boolean = false
)

/** 获取文章详情响应 */
data class ArticleDetailResponse(
        @SerializedName("code") val code: Int,
        @SerializedName("message") val message: String?,
        @SerializedName("data") val data: ArticleDetail?
)

/** 刷新文章接口请求 */
data class RefreshArticlesRequest(
        @SerializedName("force") val force: Boolean = false
)

/** 刷新文章响应 */
data class RefreshArticlesResponse(
        @SerializedName("code") val code: Int,
        @SerializedName("message") val message: String?,
        @SerializedName("data") val data: RefreshData?
)

/** 刷新结果数据 */
data class RefreshData(
        @SerializedName("fetched_count") val fetchedCount: Int = 0,
        @SerializedName("new_count") val newCount: Int = 0,
        @SerializedName("timestamp") val timestamp: String = ""
)

/** 收藏文章请求 */
data class FavoriteArticleRequest(
        @SerializedName("article") val article: Article
)

/** 收藏文章项 */
data class FavoriteArticle(
        @SerializedName("id") val id: String,
        @SerializedName("title") val title: String,
        @SerializedName("summary") val summary: String,
        @SerializedName("cover_image") val coverImage: String?,
        @SerializedName("source_name") val sourceName: String,
        @SerializedName("source_url") val sourceUrl: String,
        @SerializedName("article_url") val articleUrl: String,
        @SerializedName("category") val category: String,
        @SerializedName("tags") val tags: List<String> = emptyList(),
        @SerializedName("publish_time") val publishTime: String,
        @SerializedName("created_at") val createdAt: String
)

data class FavoriteArticleListData(
        @SerializedName("items") val items: List<FavoriteArticle> = emptyList(),
        @SerializedName("total") val total: Int = 0
)

data class FavoriteArticleListResponse(
        @SerializedName("code") val code: Int,
        @SerializedName("message") val message: String?,
        @SerializedName("data") val data: FavoriteArticleListData?
)

data class FavoriteToggleData(
        @SerializedName("article_id") val articleId: String,
        @SerializedName("is_favorite") val isFavorite: Boolean
)

data class FavoriteToggleResponse(
        @SerializedName("code") val code: Int,
        @SerializedName("message") val message: String?,
        @SerializedName("data") val data: FavoriteToggleData?
)
