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
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.example.lifehub.data.FavoriteArticle
import com.example.lifehub.navigation.Screen
import com.example.lifehub.viewmodel.ArticleViewModel
import com.example.lifehub.viewmodel.FavoriteListState

@OptIn(ExperimentalMaterial3Api::class)

@Composable
fun MyFavoritesPage(
    navController: NavController,
    articleViewModel: ArticleViewModel = viewModel()
) {
    val favoriteListState by articleViewModel.favoriteListState.collectAsState()

    LaunchedEffect(Unit) {
        articleViewModel.loadFavorites()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFFF3F8F6), Color.White)))
    ) {
        TopAppBar(
            title = { Text("我的收藏", fontWeight = FontWeight.Bold, color = Color(0xFF204833)) },
            navigationIcon = {
                IconButton(onClick = { navController.popBackStack() }) {
                    Icon(Icons.Default.ArrowBack, contentDescription = "返回", tint = Color(0xFF204833))
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
        )

        when (val state = favoriteListState) {
            is FavoriteListState.Idle,
            is FavoriteListState.Loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Color(0xFF2F9E63))
                }
            }
            is FavoriteListState.Error -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(text = state.message, color = Color(0xFF7B8A81), fontSize = 14.sp)
                }
            }
            is FavoriteListState.Success -> {
                if (state.items.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Default.BookmarkBorder, contentDescription = null, tint = Color(0xFFAAC3B5), modifier = Modifier.size(52.dp))
                            Spacer(modifier = Modifier.height(10.dp))
                            Text("还没有收藏文章", color = Color(0xFF7B8A81), fontSize = 14.sp)
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(state.items) { item ->
                            FavoriteCard(
                                item = item,
                                onOpen = { navController.navigate(Screen.ArticleDetail.createRoute(item.id)) },
                                onUnfavorite = {
                                    articleViewModel.toggleFavorite(
                                        com.example.lifehub.data.Article(
                                            id = item.id,
                                            title = item.title,
                                            summary = item.summary,
                                            coverImage = item.coverImage,
                                            sourceName = item.sourceName,
                                            sourceUrl = item.sourceUrl,
                                            articleUrl = item.articleUrl,
                                            category = item.category,
                                            tags = item.tags,
                                            publishTime = item.publishTime
                                        )
                                    )
                                }
                            )
                        }
                        item { Spacer(modifier = Modifier.height(24.dp)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun FavoriteCard(
    item: FavoriteArticle,
    onOpen: () -> Unit,
    onUnfavorite: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color.White,
        tonalElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            if (!item.coverImage.isNullOrBlank()) {
                AsyncImage(
                    model = item.coverImage,
                    contentDescription = item.title,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp),
                    contentScale = ContentScale.Crop
                )
                Spacer(modifier = Modifier.height(8.dp))
            }

            Text(item.title, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(modifier = Modifier.height(6.dp))
            Text(item.summary, color = Color(0xFF77857C), fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(modifier = Modifier.clickable { onOpen() }, verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.OpenInNew, contentDescription = null, tint = Color(0xFF4D6FA4), modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.size(4.dp))
                        Text("查看", color = Color(0xFF4D6FA4), fontSize = 12.sp)
                    }
                    Row(modifier = Modifier.clickable { onUnfavorite() }, verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Favorite, contentDescription = null, tint = Color(0xFFE16B73), modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.size(4.dp))
                        Text("取消收藏", color = Color(0xFFE16B73), fontSize = 12.sp)
                    }
                }
                Text(item.sourceName, color = Color(0xFF8CA095), fontSize = 11.sp)
            }
        }
    }
}
