package com.example.lifehub.ui.screen

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.example.lifehub.data.UserSession
import com.example.lifehub.navigation.Screen
import com.example.lifehub.ui.feedback.AppMessageCenter
import com.example.lifehub.ui.feedback.toFriendlyMessage
import com.example.lifehub.ui.theme.*
import com.example.lifehub.viewmodel.LoginState
import com.example.lifehub.viewmodel.UserViewModel

/** 登录页面 */
@Composable
fun LoginPage(
        navController: NavController,
        onLoginSuccess: (Int) -> Unit,
        viewModel: UserViewModel = viewModel()
) {
        val context = LocalContext.current
        UserSession.init(context)

        var nickname by remember { mutableStateOf("") }
        var password by remember { mutableStateOf("") }
        var passwordVisible by remember { mutableStateOf(false) }
        var agreementChecked by remember { mutableStateOf(true) }
        var isLoading by remember { mutableStateOf(false) }
        var errorMessage by remember { mutableStateOf<String?>(null) }
        val canSubmit = nickname.isNotBlank() && password.isNotBlank() && agreementChecked

        // 观察登录状态
        val loginState by viewModel.loginState.collectAsState()

        // 进入登录页先清空旧状态，避免历史 Success 被重复消费导致误跳转到“我的”
        LaunchedEffect(Unit) {
                viewModel.resetLoginState()
        }

        // 处理登录成功
        LaunchedEffect(loginState) {
                when (val state = loginState) {
                        is LoginState.Success -> {
                                // 保存登录信息
                                UserSession.saveLogin(
                                        userId = state.userId,
                                        username = nickname,
                                        nickname = state.nickname
                                )
                                isLoading = false
                                AppMessageCenter.success("登录成功")
                                onLoginSuccess(state.userId)
                                viewModel.resetLoginState()
                        }
                        is LoginState.Error -> {
                                val friendlyMessage = when {
                                        state.message.contains("昵称", ignoreCase = true) && state.message.contains("密码", ignoreCase = true) -> "密码或者昵称错误"
                                        state.message.contains("不存在", ignoreCase = true) -> "密码或者昵称错误"
                                        else -> toFriendlyMessage(state.message, "登录失败")
                                }
                                errorMessage = friendlyMessage
                                AppMessageCenter.error(friendlyMessage)
                                isLoading = false
                                viewModel.resetLoginState()
                        }
                        is LoginState.Loading -> {
                                isLoading = true
                        }
                        else -> {}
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
                contentAlignment = Alignment.TopCenter
        ) {
                Box(
                        modifier =
                                Modifier.size(240.dp)
                                        .align(Alignment.TopEnd)
                                        .offset(x = 80.dp, y = (-20).dp)
                                        .clip(CircleShape)
                                        .background(Color(0x1AD2DDE1))
                )
                Box(
                        modifier =
                                Modifier.size(180.dp)
                                        .align(Alignment.CenterStart)
                                        .offset(x = (-70).dp, y = (-60).dp)
                                        .clip(CircleShape)
                                        .background(Color(0x14D4E6E9))
                )

                Column(
                        modifier =
                                Modifier.fillMaxSize()
                                        .padding(start = 28.dp, end = 28.dp, top = 84.dp, bottom = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceBetween
                ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                        text = "知食慧动",
                                        fontSize = 52.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = (-2).sp,
                                        color = Color(0xFF31363F)
                                )
                                Box(
                                        modifier =
                                                Modifier.padding(start = 56.dp, top = 2.dp)
                                                        .width(22.dp)
                                                        .height(5.dp)
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .background(Color(0xFF82DDE2))
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                        text = "守护每一次温暖的相伴",
                                        fontSize = 18.sp,
                                        color = Color(0xFF94A0B2)
                                )
                        }

                        Column(modifier = Modifier.fillMaxWidth()) {
                                Surface(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(16.dp),
                                        color = Color(0xCCFFFFFF)
                                ) {
                                        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                                                AuthInputRow(
                                                        value = nickname,
                                                        placeholder = "请输入昵称",
                                                        onValueChange = {
                                                                nickname = it
                                                                errorMessage = null
                                                        },
                                                        keyboardType = KeyboardType.Text
                                                )
                                                Divider(color = Color(0xFFE8EDF0), thickness = 1.dp)
                                                Row(
                                                        modifier = Modifier.fillMaxWidth().height(56.dp),
                                                        verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                        AuthInputRow(
                                                                value = password,
                                                                placeholder = "请输入密码",
                                                                onValueChange = {
                                                                        password = it
                                                                        errorMessage = null
                                                                },
                                                                keyboardType = KeyboardType.Password,
                                                                visualTransformation =
                                                                        if (passwordVisible)
                                                                                VisualTransformation.None
                                                                        else PasswordVisualTransformation(),
                                                                modifier = Modifier.weight(1f)
                                                        )
                                                        IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                                                Icon(
                                                                        imageVector =
                                                                                if (passwordVisible)
                                                                                        Icons.Default.Visibility
                                                                                else
                                                                                        Icons.Default.VisibilityOff,
                                                                        contentDescription = null,
                                                                        tint = Color(0xFF9FA8B5)
                                                                )
                                                        }
                                                }
                                        }
                                }

                                if (!errorMessage.isNullOrBlank()) {
                                        Spacer(modifier = Modifier.height(10.dp))
                                        Text(
                                                text = errorMessage.orEmpty(),
                                                color = ErrorRed,
                                                fontSize = 13.sp,
                                                modifier = Modifier.padding(start = 2.dp)
                                        )
                                }

                                Spacer(modifier = Modifier.height(18.dp))

                                Button(
                                        onClick = {
                                                if (!agreementChecked) {
                                                        errorMessage = "请先阅读并同意用户协议与隐私政策"
                                                        AppMessageCenter.error(errorMessage!!)
                                                        return@Button
                                                }
                                                if (nickname.isBlank()) {
                                                        errorMessage = "请输入昵称"
                                                        AppMessageCenter.error(errorMessage!!)
                                                        return@Button
                                                }
                                                if (password.isBlank()) {
                                                        errorMessage = "请输入密码"
                                                        AppMessageCenter.error(errorMessage!!)
                                                        return@Button
                                                }
                                                errorMessage = null
                                                isLoading = true
                                                viewModel.login(nickname, password)
                                        },
                                        modifier = Modifier.fillMaxWidth().height(56.dp),
                                        enabled = !isLoading && canSubmit,
                                        colors =
                                                ButtonDefaults.buttonColors(
                                                        containerColor = Color(0xFF1F7087),
                                                        contentColor = Color.White,
                                                        disabledContainerColor = Color(0xFFE4EBF1),
                                                        disabledContentColor = Color(0xFF96A5B2)
                                                ),
                                        shape = RoundedCornerShape(28.dp)
                                ) {
                                        if (isLoading) {
                                                CircularProgressIndicator(
                                                        modifier = Modifier.size(22.dp),
                                                        color = Color.White,
                                                        strokeWidth = 2.dp
                                                )
                                        } else {
                                                Text(
                                                        text = "登录",
                                                        color = Color.Black,
                                                        fontSize = 17.sp,
                                                        fontWeight = FontWeight.SemiBold
                                                )
                                        }
                                }


                        }

                        Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally
                        ) {

                                Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center
                                ) {
                                        Checkbox(
                                                checked = agreementChecked,
                                                onCheckedChange = {
                                                        agreementChecked = it
                                                        errorMessage = null
                                                },
                                                colors =
                                                        CheckboxDefaults.colors(
                                                                checkedColor = Color(0xFF62C6CE),
                                                                uncheckedColor = Color(0xFFAFBBC6),
                                                                checkmarkColor = Color.White
                                                        )
                                        )
                                        Text(
                                                text = "我已阅读并同意知食慧动用户协议和隐私政策",
                                                color = Color(0xFF8796A7),
                                                fontSize = 14.sp,
                                                modifier = Modifier.clickable {
                                                        agreementChecked = !agreementChecked
                                                        errorMessage = null
                                                }
                                        )
                                }

                                Spacer(modifier = Modifier.height(10.dp))

                                Text(
                                        text = "没有账号？去注册",
                                        color = Color(0xFF8FA1B0),
                                        fontSize = 14.sp,
                                        modifier = Modifier.clickable { navController.navigate(Screen.Register.route) }
                                )
                        }
                }
        }
}

@Composable
private fun AuthInputRow(
        value: String,
        placeholder: String,
        onValueChange: (String) -> Unit,
        keyboardType: KeyboardType,
        modifier: Modifier = Modifier,
        visualTransformation: VisualTransformation = VisualTransformation.None
) {
        BasicTextField(
                value = value,
                onValueChange = onValueChange,
                modifier = modifier.fillMaxWidth(),
                singleLine = true,
                visualTransformation = visualTransformation,
                textStyle = TextStyle(color = Color(0xFF364152), fontSize = 18.sp),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = keyboardType),
                decorationBox = { innerTextField ->
                        Box(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                                contentAlignment = Alignment.CenterStart
                        ) {
                                if (value.isEmpty()) {
                                        Text(text = placeholder, fontSize = 16.sp, color = Color(0xFFC1C8D1))
                                }
                                innerTextField()
                        }
                }
        )
}

@Composable
private fun SocialCircle(text: String, color: Color) {
        Box(
                modifier =
                        Modifier.size(52.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFF3F6F8))
                                .border(BorderStroke(1.dp, Color(0xFFE0E7ED)), CircleShape),
                contentAlignment = Alignment.Center
        ) {
                Text(text = text, color = color, fontWeight = FontWeight.Bold, fontSize = 22.sp)
        }
}
