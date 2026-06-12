package com.example.lifehub.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.geometry.Offset
import androidx.navigation.NavController
import com.example.lifehub.data.UserSession
import com.example.lifehub.navigation.Screen
import kotlinx.coroutines.delay

/** 闪屏页 / 开始页 */
@Composable
fun SplashPage(navController: NavController) {

    // 延时后根据会话状态跳转，避免已登录用户重复登录
    LaunchedEffect(Unit) {
        delay(2000)

        val targetRoute =
            try {
                val isLoggedIn = UserSession.isLoggedIn()
                val userId = UserSession.getUserId()
                val accessToken = UserSession.getAccessToken()
                val hasValidSession = isLoggedIn && userId != null && !accessToken.isNullOrBlank()

                if (!hasValidSession && (isLoggedIn || userId != null)) {
                    // 本地状态与token不一致时清理脏会话
                    UserSession.logout()
                }

                if (hasValidSession) Screen.Home.route else Screen.Login.route
            } catch (e: Exception) {
                Screen.Login.route
            }

        navController.navigate(targetRoute) {
            popUpTo(Screen.Splash.route) { inclusive = true }
        }
    }

    Box(
        modifier =
                Modifier.fillMaxSize()
                        .background(
                                brush =
                                        Brush.verticalGradient(
                                                colors =
                                                        listOf(
                                                                Color(0xFFF7F9FB),
                                                                Color(0xFFF4F8F8),
                                                                Color(0xFFEFF6F6)
                                                        )
                                        )
                        ),
        contentAlignment = Alignment.Center
    ) {
        // 背景波纹装饰
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .width(300.dp)
                    .height(600.dp)
                    .background(
                        brush = Brush.linearGradient(
                            colors = listOf(Color(0x0AD2DDE1), Color(0x33D4E6E9), Color(0x0AD2DDE1))
                        ),
                        shape = RoundedCornerShape(100.dp)
                    )
            )
        }

        // 中心标语
        Text(
            text = "守护每一次相伴",
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
            textAlign = TextAlign.Center,
            style =
            LocalTextStyle.current.merge(
                TextStyle(
                    brush = Brush.linearGradient(
                        listOf(Color(0xFF1B2A41), Color(0xFF24AFC2), Color(0xFF5AD9A2))
                    ),
                    shadow = Shadow(color = Color(0x3324AFC2), offset = Offset(0f, 8f), blurRadius = 14f),
                    fontSize = 40.sp,
                    fontStyle = FontStyle.Italic,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 2.2.sp
                )
            )
        )

        // 底部Logo组
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 40.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "知食慧动",
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = (-1).sp,
                    color = Color(0xFF31363F)
                )
                Box(
                    modifier =
                    Modifier.padding(start = 12.dp, top = 2.dp)
                        .width(36.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xFF82DDE2))
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Copyright © 2026 知食慧动",
                fontSize = 12.sp,
                color = Color(0xFFA3AFBD)
            )
        }
    }
}
