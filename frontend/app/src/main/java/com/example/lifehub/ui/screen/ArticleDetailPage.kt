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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.example.lifehub.viewmodel.ArticleDetailState
import com.example.lifehub.viewmodel.ArticleViewModel
import com.google.accompanist.permissions.ExperimentalPermissionsApi

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, ExperimentalPermissionsApi::class)

@Composable
fun ArticleDetailPage(articleId: String, navController: NavController, articleViewModel: ArticleViewModel = viewModel()) {
    val articleDetailState by articleViewModel.articleDetailState.collectAsState()
    val uriHandler = LocalUriHandler.current

    LaunchedEffect(articleId) {
        articleViewModel.getArticleDetail(articleId)
    }

    Column(
            modifier =
                    Modifier.fillMaxSize()
                            .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            Color(0xFFF2F5F8),
                                            Color(0xFFEDF2F6),
                                            Color.White
                                        )
                                    )
                            )
    ) {
        TopAppBar(
                title = { Text("文章详情", fontWeight = FontWeight.Bold, color = Color(0xFF263140)) },
                navigationIcon = {
                    IconButton(onClick = { navController.navigateUp() }) {
                        Icon(
                                Icons.Default.KeyboardArrowLeft,
                                contentDescription = "返回",
                                tint = Color(0xFF263140)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
        )

        when (val state = articleDetailState) {
            ArticleDetailState.Idle -> {}
            ArticleDetailState.Loading -> {
                Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = Color(0xFF4D6FA4))
                }
            }
            is ArticleDetailState.Success -> {
                val article = state.article
                LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // 覆盖图
                    item {
                        if (!article.coverImage.isNullOrEmpty()) {
                            AsyncImage(
                                    model = article.coverImage,
                                    contentDescription = article.title,
                                    modifier =
                                            Modifier.fillMaxWidth()
                                                    .height(200.dp)
                                                    .background(
                                                            Color(0xFFF5F5F5),
                                                            RoundedCornerShape(8.dp)
                                                    ),
                                    contentScale = ContentScale.Crop
                            )
                        }
                    }

                    // 标题和元信息
                    item {
                        Surface(shape = RoundedCornerShape(8.dp), color = Color.White) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(
                                        text = article.title,
                                        color = Color(0xFF263140),
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.Bold,
                                        lineHeight = 26.sp
                                )

                                Spacer(modifier = Modifier.height(10.dp))

                                Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                                text = article.sourceName,
                                                color = Color(0xFF4D6FA4),
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Medium
                                        )
                                        Text(
                                                text = formatDateString(article.publishTime),
                                                color = Color(0xFF8896A5),
                                                fontSize = 11.sp
                                        )
                                    }

                                    Text(
                                            text = "阅读约 ${article.readingMinutes} 分钟",
                                            color = Color(0xFF8896A5),
                                            fontSize = 11.sp
                                    )
                                }
                            }
                        }
                    }

                    // 摘要部分
                    item {
                        Surface(shape = RoundedCornerShape(8.dp), color = Color.White) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(
                                        text = "摘要",
                                        color = Color(0xFF263140),
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                        text = article.summary,
                                        color = Color(0xFF8896A5),
                                        fontSize = 13.sp,
                                        lineHeight = 20.sp
                                )
                            }
                        }
                    }

                    // 正文内容
                    item {
                        Surface(shape = RoundedCornerShape(8.dp), color = Color.White) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(
                                        text = "内容",
                                        color = Color(0xFF263140),
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                        text = article.content,
                                        color = Color(0xFF263140),
                                        fontSize = 13.sp,
                                        lineHeight = 22.sp
                                )
                            }
                        }
                    }

                    // 标签部分
                    if (article.tags.isNotEmpty()) {
                        item {
                            Surface(shape = RoundedCornerShape(8.dp), color = Color.White) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Text(
                                            text = "文章标签",
                                            color = Color(0xFF263140),
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        article.tags.forEach { tag ->
                                            Surface(
                                                    shape = RoundedCornerShape(16.dp),
                                                    color = Color(0xFFE8EEF6)
                                            ) {
                                                Text(
                                                        text = tag,
                                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                                                        color = Color(0xFF4D6FA4),
                                                        fontSize = 12.sp
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 查看原文按钮
                    item {
                        Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color(0xFF4D6FA4),
                                modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                    modifier =
                                            Modifier.padding(14.dp)
                                                    .fillMaxWidth()
                                                    .clickable {
                                                        if (article.articleUrl.isNotEmpty()) {
                                                            uriHandler.openUri(article.articleUrl)
                                                        }
                                                    },
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                        Icons.Default.OpenInBrowser,
                                        contentDescription = "查看原文",
                                        tint = Color.White
                                )
                                Spacer(modifier = Modifier.padding(6.dp))
                                Text(
                                        text = "查看原文",
                                        color = Color.White,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    item { Spacer(modifier = Modifier.height(20.dp)) }
                }
            }
            is ArticleDetailState.Error -> {
                Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                ) {
                    Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                    ) {
                        Text("加载失败：${state.message}", color = Color(0xFF8896A5), fontSize = 12.sp)
                        Spacer(modifier = Modifier.height(8.dp))
                        Surface(
                                shape = RoundedCornerShape(24.dp),
                                color = Color(0xFFE8EEF6),
                                modifier = Modifier.background(Color.Transparent)
                        ) {
                            Text(
                                    "重试",
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                    color = Color(0xFF4D6FA4),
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

private fun formatDateString(publishTime: String): String {
    return try {
        val parts = publishTime.split("T")
        if (parts.isNotEmpty()) parts[0] else publishTime
    } catch (e: Exception) {
        publishTime
    }
}
