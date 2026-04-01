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
        var phone by remember { mutableStateOf("") }
        var code by remember { mutableStateOf("") }
        var passwordVisible by remember { mutableStateOf(false) }
        var agreementChecked by remember { mutableStateOf(true) }
        var useSmsMode by remember { mutableStateOf(true) }
        var isLoading by remember { mutableStateOf(false) }
        var errorMessage by remember { mutableStateOf<String?>(null) }

        // 观察登录状态
        val loginState by viewModel.loginState.collectAsState()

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
                                onLoginSuccess(state.userId)
                        }
                        is LoginState.Error -> {
                                errorMessage = state.message
                                isLoading = false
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
                                        text = "银龄智护",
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
                                                        value = if (useSmsMode) phone else nickname,
                                                        placeholder =
                                                                if (useSmsMode) "请输入手机号码"
                                                                else "请输入昵称",
                                                        onValueChange = {
                                                                if (useSmsMode) phone = it else nickname = it
                                                                errorMessage = null
                                                        },
                                                        keyboardType =
                                                                if (useSmsMode) KeyboardType.Phone
                                                                else KeyboardType.Text
                                                )
                                                Divider(color = Color(0xFFE8EDF0), thickness = 1.dp)
                                                if (useSmsMode) {
                                                        Row(
                                                                modifier = Modifier.fillMaxWidth().height(56.dp),
                                                                verticalAlignment = Alignment.CenterVertically
                                                        ) {
                                                                AuthInputRow(
                                                                        value = code,
                                                                        placeholder = "请输入短信验证码",
                                                                        onValueChange = {
                                                                                code = it
                                                                                errorMessage = null
                                                                        },
                                                                        keyboardType = KeyboardType.Number,
                                                                        modifier = Modifier.weight(1f)
                                                                )
                                                                Text(
                                                                        text = "获取验证码",
                                                                        modifier =
                                                                                Modifier.clickable {
                                                                                        errorMessage =
                                                                                                "当前版本暂未接入短信接口，请切换密码登录"
                                                                                },
                                                                        color = Color(0xFF94D8DD),
                                                                        fontSize = 16.sp,
                                                                        fontWeight = FontWeight.Medium
                                                                )
                                                        }
                                                } else {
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
                                                        return@Button
                                                }
                                                if (useSmsMode) {
                                                        errorMessage = "当前项目登录接口为昵称+密码，请切换密码登录"
                                                        return@Button
                                                }
                                                if (nickname.isBlank()) {
                                                        errorMessage = "请输入昵称"
                                                        return@Button
                                                }
                                                if (password.isBlank()) {
                                                        errorMessage = "请输入密码"
                                                        return@Button
                                                }
                                                errorMessage = null
                                                isLoading = true
                                                viewModel.login(nickname, password)
                                        },
                                        modifier = Modifier.fillMaxWidth().height(56.dp),
                                        enabled = !isLoading,
                                        colors =
                                                ButtonDefaults.buttonColors(
                                                        containerColor = Color(0xFFB7E4E9),
                                                        disabledContainerColor = Color(0xFFD6E7E9)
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
                                                        text = if (useSmsMode) "登录/注册" else "登录",
                                                        color = Color.Black,
                                                        fontSize = 17.sp,
                                                        fontWeight = FontWeight.SemiBold
                                                )
                                        }
                                }

                                Spacer(modifier = Modifier.height(20.dp))

                                Text(
                                        text = if (useSmsMode) "密码登录" else "短信登录",
                                        modifier =
                                                Modifier.fillMaxWidth().clickable {
                                                        useSmsMode = !useSmsMode
                                                        errorMessage = null
                                                },
                                        textAlign = TextAlign.Center,
                                        fontSize = 16.sp,
                                        color = Color(0xFFA3AFBD)
                                )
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
                                                text = "我已阅读并同意银龄智护用户协议和隐私政策",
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
