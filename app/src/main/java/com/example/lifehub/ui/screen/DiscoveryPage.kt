package com.example.lifehub.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.example.lifehub.data.Article
import com.example.lifehub.navigation.Screen
import com.example.lifehub.viewmodel.ArticleListState
import com.example.lifehub.viewmodel.ArticleViewModel
import com.google.accompanist.permissions.ExperimentalPermissionsApi

private val DiscoverBgTop = Color(0xFFF2F5F8)
private val DiscoverBgBottom = Color(0xFFFFFFFF)
private val DiscoverPrimary = Color(0xFF263140)
private val DiscoverSub = Color(0xFF8896A5)
private val DiscoverAccent = Color(0xFF4D6FA4)
private val DiscoverAccentSoft = Color(0xFFE8EEF6)
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, ExperimentalPermissionsApi::class)
@Composable
fun DiscoveryPage(navController: NavController, articleViewModel: ArticleViewModel = viewModel()) {
    val articleListState by articleViewModel.articleListState.collectAsState()
    val refreshState by articleViewModel.refreshState.collectAsState()
    val favoriteArticleIds by articleViewModel.favoriteArticleIds.collectAsState()

    var searchQuery by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        articleViewModel.getArticles(limit = 10, offset = 0, keyword = null, loadMore = false)
        articleViewModel.loadFavorites()
    }

    Column(
            modifier =
                    Modifier.fillMaxSize()
                            .background(
                                    Brush.verticalGradient(
                                        listOf(DiscoverBgTop, Color(0xFFEDF2F6), DiscoverBgBottom)
                                    )
                            )
    ) {
        TopAppBar(
                title = { Text("发现", fontWeight = FontWeight.Bold, color = DiscoverPrimary) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
        )

        // 搜索框
        Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("搜索文章...") },
                    leadingIcon = {
                        Icon(Icons.Default.Search, contentDescription = "搜索", tint = DiscoverSub)
                    },
                    trailingIcon =
                            if (searchQuery.isNotEmpty()) {
                                {
                                    Icon(
                                            Icons.Default.Close,
                                            contentDescription = "清空",
                                            modifier = Modifier.clickable { searchQuery = "" },
                                            tint = DiscoverSub
                                    )
                                }
                            } else {
                                null
                            },
                    shape = RoundedCornerShape(28.dp),
                    colors =
                            OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = Color.White,
                                    unfocusedContainerColor = Color.White,
                                    focusedBorderColor = DiscoverAccent,
                                    unfocusedBorderColor = Color(0xFFD9E0E6)
                            ),
                    singleLine = true
            )

            IconButton(
                    onClick = {
                        if (searchQuery.isNotEmpty()) {
                            articleViewModel.getArticles(
                                    limit = 10,
                                    offset = 0,
                                    keyword = searchQuery,
                                    loadMore = false
                            )
                        } else {
                            articleViewModel.getArticles(
                                    limit = 10,
                                    offset = 0,
                                    keyword = null,
                                    loadMore = false
                            )
                        }
                    }
            ) {
                Icon(Icons.Default.Search, contentDescription = "搜索", tint = DiscoverAccent)
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // 刷新按钮
        Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = DiscoverAccentSoft,
                    modifier = Modifier.clickable { articleViewModel.refreshArticles() }
            ) {
                Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (refreshState is com.example.lifehub.viewmodel.RefreshState.Loading) {
                        CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = DiscoverAccent
                        )
                    } else {
                        Icon(
                                Icons.Default.Refresh,
                                contentDescription = "刷新",
                                tint = DiscoverAccent,
                                modifier = Modifier.size(16.dp)
                        )
                    }
                    Text("刷新", color = DiscoverAccent, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // 文章列表
        when (val state = articleListState) {
            ArticleListState.Idle -> {}
            ArticleListState.Loading -> {
                Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = DiscoverAccent)
                }
            }
            is ArticleListState.Success -> {
                if (state.items.isEmpty()) {
                    Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                    ) {
                        Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                        ) {
                            Text("暂无相关文章", color = DiscoverSub, fontSize = 14.sp)
                            Spacer(modifier = Modifier.height(8.dp))
                            Surface(
                                    shape = RoundedCornerShape(24.dp),
                                    color = DiscoverAccentSoft,
                                    modifier = Modifier.clickable {
                                        articleViewModel.getArticles()
                                    }
                            ) {
                                Text(
                                        "重新刷新",
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                        color = DiscoverAccent,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                } else {
                    LazyColumn(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 20.dp)
                    ) {
                        items(state.items) { article ->
                            ArticleCard(
                                    article = article,
                                    isFavorite = favoriteArticleIds.contains(article.id),
                                    onToggleFavorite = { articleViewModel.toggleFavorite(article) },
                                    onClick = {
                                        navController.navigate(
                                                Screen.ArticleDetail.createRoute(article.id)
                                        )
                                    }
                            )
                        }

                        if (state.hasMore) {
                            item {
                                Box(
                                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                                        contentAlignment = Alignment.Center
                                ) {
                                    Surface(
                                            shape = RoundedCornerShape(24.dp),
                                            color = DiscoverAccentSoft,
                                            modifier = Modifier.clickable {
                                                articleViewModel.getArticles(
                                                        limit = 10,
                                                        offset = state.items.size,
                                                        keyword = searchQuery.ifEmpty { null },
                                                        loadMore = true
                                                )
                                            }
                                    ) {
                                        Text(
                                                "加载更多",
                                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                                                color = DiscoverAccent,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Medium
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            is ArticleListState.Error -> {
                Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                ) {
                    Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                    ) {
                        Text("加载失败：${state.message}", color = DiscoverSub, fontSize = 12.sp)
                        Spacer(modifier = Modifier.height(8.dp))
                        Surface(
                                shape = RoundedCornerShape(24.dp),
                                color = DiscoverAccentSoft,
                                modifier = Modifier.clickable {
                                    articleViewModel.getArticles()
                                }
                        ) {
                            Text(
                                    "重试",
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                    color = DiscoverAccent,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ArticleCard(
    article: Article,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onClick: () -> Unit
) {
    Surface(
            shape = RoundedCornerShape(12.dp),
            color = Color.White,
            modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
            tonalElevation = 2.dp
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            // 缩略图
            if (!article.coverImage.isNullOrEmpty()) {
                AsyncImage(
                        model = article.coverImage,
                        contentDescription = article.title,
                        modifier =
                                Modifier.fillMaxWidth()
                                        .height(160.dp)
                                        .background(
                                                Color(0xFFF5F5F5),
                                                RoundedCornerShape(8.dp)
                                        ),
                        contentScale = ContentScale.Crop
                )
                Spacer(modifier = Modifier.height(10.dp))
            } else {
                Box(
                        modifier =
                                Modifier.fillMaxWidth()
                                        .height(120.dp)
                                        .background(
                                                Color(0xFFF5F5F5),
                                                RoundedCornerShape(8.dp)
                                        ),
                        contentAlignment = Alignment.Center
                ) {
                    Text("无封面", color = DiscoverSub, fontSize = 12.sp)
                }
                Spacer(modifier = Modifier.height(10.dp))
            }

            // 标题（两行截断）
            Text(
                    text = article.title,
                    color = DiscoverPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    lineHeight = 20.sp
            )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = "收藏",
                        tint = if (isFavorite) Color(0xFFE16B73) else DiscoverSub,
                        modifier = Modifier
                            .size(20.dp)
                            .clickable { onToggleFavorite() }
                    )
                    }

            Spacer(modifier = Modifier.height(6.dp))

            // 摘要（三行截断）
            Text(
                    text = article.summary,
                    color = DiscoverSub,
                    fontSize = 12.sp,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    lineHeight = 18.sp
            )

            Spacer(modifier = Modifier.height(8.dp))

            // 底部信息：来源 + 发布时间 + 标签
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = article.sourceName, color = DiscoverAccent, fontSize = 11.sp)
                    Text(
                            text = formatPublishTime(article.publishTime),
                            color = DiscoverSub,
                            fontSize = 11.sp
                    )
                }

                // 标签
                if (article.tags.isNotEmpty()) {
                    Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                    ) {
                        article.tags.take(2).forEach { tag ->
                            Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = DiscoverAccentSoft
                            ) {
                                Text(
                                        text = tag,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                        color = DiscoverAccent,
                                        fontSize = 10.sp
                                )
                            }
                        }
                        if (article.tags.size > 2) {
                            Text(
                                    text = "+${article.tags.size - 2}",
                                    color = DiscoverSub,
                                    fontSize = 10.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun formatPublishTime(publishTime: String): String {
    return try {
        val parts = publishTime.split("T")
        if (parts.isNotEmpty()) parts[0] else publishTime
    } catch (e: Exception) {
        publishTime
    }
}
