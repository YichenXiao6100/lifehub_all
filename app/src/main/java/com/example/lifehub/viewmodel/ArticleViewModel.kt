package com.example.lifehub.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.lifehub.data.*
import com.example.lifehub.network.RetrofitClient
import com.example.lifehub.ui.feedback.AppMessageCenter
import com.example.lifehub.ui.feedback.toFriendlyMessage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** 文章ViewModel - 管理文章列表和详情相关的状态和API调用 */
class ArticleViewModel : ViewModel() {

    private val apiService = RetrofitClient.apiService

    // 文章列表状态
    private val _articleListState = MutableStateFlow<ArticleListState>(ArticleListState.Idle)
    val articleListState: StateFlow<ArticleListState> = _articleListState.asStateFlow()

    // 文章详情状态
    private val _articleDetailState = MutableStateFlow<ArticleDetailState>(ArticleDetailState.Idle)
    val articleDetailState: StateFlow<ArticleDetailState> = _articleDetailState.asStateFlow()

    // 刷新状态
    private val _refreshState = MutableStateFlow<RefreshState>(RefreshState.Idle)
    val refreshState: StateFlow<RefreshState> = _refreshState.asStateFlow()

    // 收藏状态
    private val _favoriteArticleIds = MutableStateFlow<Set<String>>(emptySet())
    val favoriteArticleIds: StateFlow<Set<String>> = _favoriteArticleIds.asStateFlow()

    private val _favoriteListState = MutableStateFlow<FavoriteListState>(FavoriteListState.Idle)
    val favoriteListState: StateFlow<FavoriteListState> = _favoriteListState.asStateFlow()

    // 分页信息
    private val _currentOffset = MutableStateFlow(0)
    private val _currentKeyword = MutableStateFlow<String?>(null)

    /**
     * 获取文章列表
     * @param limit 单页数量
     * @param offset 偏移量（用于分页）
     * @param keyword 搜索关键词（可选）
     * @param loadMore 是否为加载更多（true时不重置列表，false时重置）
     */
    fun getArticles(
            limit: Int = 10,
            offset: Int = 0,
            keyword: String? = null,
            loadMore: Boolean = false
    ) {
        viewModelScope.launch {
            // 不是加载更多时设为 Loading，加载更多时继续显示现有列表
            if (!loadMore) {
                _articleListState.value = ArticleListState.Loading
                _currentOffset.value = 0
                _currentKeyword.value = keyword
            } else {
                _currentOffset.value = offset
            }

            try {
                val response = apiService.getArticles(
                        limit = limit,
                        offset = offset,
                        keyword = keyword
                )

                if (response.code == 200 && response.data != null) {
                    if (loadMore) {
                        // 加载更多：合并数据
                        val currentState = _articleListState.value
                        if (currentState is ArticleListState.Success) {
                            val mergedItems = currentState.items + response.data.items
                            _articleListState.value = ArticleListState.Success(
                                    items = mergedItems,
                                    total = response.data.total,
                                    hasMore = response.data.hasMore
                            )
                        }
                    } else {
                        // 首次加载或刷新：直接替换
                        _articleListState.value = ArticleListState.Success(
                                items = response.data.items,
                                total = response.data.total,
                                hasMore = response.data.hasMore
                        )
                    }
                } else {
                    _articleListState.value = ArticleListState.Error(response.message ?: "获取文章失败")
                }
            } catch (e: Exception) {
                Log.e("ArticleViewModel", "getArticles error: ${e.message}")
                _articleListState.value = ArticleListState.Error(e.message ?: "网络请求失败")
            }
        }
    }

    /**
     * 获取文章详情
     * @param articleId 文章ID
     */
    fun getArticleDetail(articleId: String) {
        viewModelScope.launch {
            _articleDetailState.value = ArticleDetailState.Loading

            try {
                val response = apiService.getArticleDetail(articleId)

                if (response.code == 200 && response.data != null) {
                    _articleDetailState.value = ArticleDetailState.Success(response.data)
                } else {
                    _articleDetailState.value = ArticleDetailState.Error(response.message ?: "获取文章详情失败")
                }
            } catch (e: Exception) {
                Log.e("ArticleViewModel", "getArticleDetail error: ${e.message}")
                _articleDetailState.value = ArticleDetailState.Error(e.message ?: "网络请求失败")
            }
        }
    }

    /**
     * 刷新文章（触发RSS抓取）
     */
    fun refreshArticles() {
        viewModelScope.launch {
            _refreshState.value = RefreshState.Loading

            try {
                val response = apiService.refreshArticles(
                        RefreshArticlesRequest(force = true)
                )

                if (response.code == 200) {
                    _refreshState.value = RefreshState.Success(
                            response.data?.fetchedCount ?: 0,
                            response.data?.newCount ?: 0
                    )
                    // 刷新后重新获取列表
                    getArticles(
                            limit = 10,
                            offset = 0,
                            keyword = _currentKeyword.value,
                            loadMore = false
                    )
                } else {
                    _refreshState.value = RefreshState.Error(response.message ?: "刷新失败")
                }
            } catch (e: Exception) {
                Log.e("ArticleViewModel", "refreshArticles error: ${e.message}")
                _refreshState.value = RefreshState.Error(e.message ?: "网络请求失败")
            }
        }
    }

    /** 重置刷新状态 */
    fun resetRefreshState() {
        _refreshState.value = RefreshState.Idle
    }

    /** 重置文章详情状态 */
    fun resetArticleDetailState() {
        _articleDetailState.value = ArticleDetailState.Idle
    }

    /** 重置文章列表状态 */
    fun resetArticleListState() {
        _articleListState.value = ArticleListState.Idle
    }

    fun loadFavorites() {
        viewModelScope.launch {
            _favoriteListState.value = FavoriteListState.Loading
            try {
                val response = apiService.getFavoriteArticles()
                if (response.code == 200 && response.data != null) {
                    _favoriteListState.value = FavoriteListState.Success(response.data.items)
                    _favoriteArticleIds.value = response.data.items.map { it.id }.toSet()
                } else {
                    _favoriteListState.value = FavoriteListState.Error(response.message ?: "获取收藏失败")
                }
            } catch (e: Exception) {
                _favoriteListState.value = FavoriteListState.Error(e.message ?: "网络请求失败")
            }
        }
    }

    fun toggleFavorite(article: Article) {
        viewModelScope.launch {
            val isFavoriteNow = _favoriteArticleIds.value.contains(article.id)
            try {
                val response = if (isFavoriteNow) {
                    apiService.removeFavoriteArticle(article.id)
                } else {
                    apiService.addFavoriteArticle(FavoriteArticleRequest(article))
                }

                if (response.code == 200) {
                    val updated = _favoriteArticleIds.value.toMutableSet()
                    if (response.data?.isFavorite == true) {
                        updated.add(article.id)
                        AppMessageCenter.success("收藏成功")
                    } else {
                        updated.remove(article.id)
                        AppMessageCenter.info("已取消收藏")
                    }
                    _favoriteArticleIds.value = updated

                    // 同步刷新收藏列表页状态
                    if (_favoriteListState.value is FavoriteListState.Success) {
                        val listResp = apiService.getFavoriteArticles()
                        if (listResp.code == 200 && listResp.data != null) {
                            _favoriteListState.value = FavoriteListState.Success(listResp.data.items)
                        }
                    }
                } else {
                    AppMessageCenter.error(toFriendlyMessage(response.message, "收藏失败"))
                }
            } catch (e: Exception) {
                // 收藏失败不打断主流程
                AppMessageCenter.error(toFriendlyMessage(e.message, "收藏失败"))
            }
        }
    }
}

/** 文章列表状态 */
sealed class ArticleListState {
    object Idle : ArticleListState()
    object Loading : ArticleListState()
    data class Success(
            val items: List<Article>,
            val total: Int,
            val hasMore: Boolean
    ) : ArticleListState()
    data class Error(val message: String) : ArticleListState()
}

/** 文章详情状态 */
sealed class ArticleDetailState {
    object Idle : ArticleDetailState()
    object Loading : ArticleDetailState()
    data class Success(val article: ArticleDetail) : ArticleDetailState()
    data class Error(val message: String) : ArticleDetailState()
}

/** 刷新状态 */
sealed class RefreshState {
    object Idle : RefreshState()
    object Loading : RefreshState()
    data class Success(val fetchedCount: Int, val newCount: Int) : RefreshState()
    data class Error(val message: String) : RefreshState()
}

sealed class FavoriteListState {
    object Idle : FavoriteListState()
    object Loading : FavoriteListState()
    data class Success(val items: List<FavoriteArticle>) : FavoriteListState()
    data class Error(val message: String) : FavoriteListState()
}
