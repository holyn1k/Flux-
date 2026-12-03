package com.example.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.localization.FluxStrings
import com.example.ui.components.FluxFlowEntrance
import com.example.ui.components.FluxLogo
import com.example.ui.components.FluxWallpaperBackground
import com.example.ui.theme.LocalFluxVisualConfig

@Composable
fun WelcomeScreen(
    strings: FluxStrings,
    onAcceptAndContinue: () -> Unit
) {
    var activeAgreementDoc by remember { mutableStateOf<Int?>(null) } // 1 = Terms, 2 = Privacy
    val visual = LocalFluxVisualConfig.current
    val floatTransition = rememberInfiniteTransition(label = "welcome_float")
    val floatOffset by floatTransition.animateFloat(
        initialValue = -5f,
        targetValue = 5f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "logo_float"
    )

    Box(modifier = Modifier.fillMaxSize()) {
        FluxWallpaperBackground()
        Scaffold(
            containerColor = Color.Transparent
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .safeDrawingPadding(),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 460.dp)
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 24.dp, vertical = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Spacer(modifier = Modifier.height(24.dp))

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        FluxFlowEntrance(delayMs = 60, offsetYDp = 32f) {
                            FluxLogo(
                                size = 148.dp,
                                modifier = Modifier.graphicsLayer {
                                    if (visual.animationDurationMillis > 0) {
                                        translationY = floatOffset * density
                                    }
                                }
                            )
                        }

                        Spacer(modifier = Modifier.height(30.dp))

                        FluxFlowEntrance(delayMs = 200, offsetYDp = 24f) {
                            Text(
                                text = strings.welcomeTitle,
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onBackground,
                                textAlign = TextAlign.Center
                            )
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        FluxFlowEntrance(delayMs = 340, offsetYDp = 20f) {
                            Text(
                                text = strings.welcomeSubtitlePrefix,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        FluxFlowEntrance(delayMs = 460, offsetYDp = 16f) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Пользовательское соглашение",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary,
                                    textDecoration = TextDecoration.Underline,
                                    modifier = Modifier
                                        .clickable { activeAgreementDoc = 1 }
                                        .padding(horizontal = 4.dp, vertical = 6.dp)
                                        .testTag("user_agreement_link")
                                )
                                Text(
                                    text = "•",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = strings.privacyPolicy,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary,
                                    textDecoration = TextDecoration.Underline,
                                    modifier = Modifier
                                        .clickable { activeAgreementDoc = 2 }
                                        .padding(horizontal = 4.dp, vertical = 6.dp)
                                        .testTag("privacy_policy_link")
                                )
                            }
                        }
                    }

                    FluxFlowEntrance(delayMs = 560, offsetYDp = 26f, modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Button(
                                onClick = onAcceptAndContinue,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(54.dp)
                                    .testTag("accept_continue_button"),
                                shape = RoundedCornerShape(27.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                )
                            ) {
                                Text(
                                    text = strings.acceptAndContinue,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                        }
                    }
                }
            }
        }
    }

    if (activeAgreementDoc != null) {
        val isPrivacy = activeAgreementDoc == 2
        val docTitle = if (isPrivacy) strings.privacyPolicy else "Пользовательское соглашение"
        val docBody = if (isPrivacy) {
            """
            1. Локальное хранение данных
            Flux работает напрямую с серверами мессенджера MAX по защищённому TLS-соединению. Токен авторизации, локальный кеш переписки, черновики и персональные настройки интерфейса хранятся исключительно на вашем устройстве.

            2. Доступ к контактам, камере и микрофону
            • Контакты телефонной книги используются только по вашему запросу для поиска собеседников в MAX и показа друзей, которых можно пригласить в Flux.
            • Микрофон и камера активируются исключительно во время звонков, записи голосовых сообщений и видеокружочков.

            3. Отсутствие сторонней рекламы и трекинга
            Сторонние рекламные трекеры не используются. Вы в любой момент можете очистить кеш или выйти из аккаунта в настройках Flux.
            """.trimIndent()
        } else {
            """
            Добро пожаловать в Flux — альтернативный клиент для мессенджера MAX!

            1. Основные условия использования
            Нажимая «Принять и продолжить», вы подтверждаете ознакомление с правилами работы клиента Flux и обязуетесь использовать сервис добросовестно, без рассылки спама, автоматизированных атак и нарушения законодательства.

            2. Работа с учётной записью MAX
            • Вход выполняется напрямую через официальные серверы авторизации MAX (по номеру телефона, коду подтверждения или QR-коду).
            • Вся история чатов, каналов, групп, стикеров, историй и контактов синхронизируется с вашей учётной записью MAX.

            3. Конфиденциальность и безопасность
            • Ссылки, боты и мини-приложения открываются внутри защищённого окружения Flux с изоляцией локального хранилища.
            • Вы можете в любое время управлять уведомлениями, приватностью, активными сессиями и облачной синхронизацией в разделе «Настройки».
            """.trimIndent()
        }

        Dialog(
            onDismissRequest = { activeAgreementDoc = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            val bgBrush = Brush.verticalGradient(
                colors = listOf(Color(0xFF0E121B), Color(0xFF0A0D14), Color(0xFF07090E))
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(bgBrush)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = Color(0xFF131824),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f)),
                    tonalElevation = 6.dp,
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 520.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 20.dp, vertical = 18.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            FluxLogo(size = 36.dp)
                            Text(
                                text = docTitle,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFF3F6FC),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Spacer(modifier = Modifier.height(14.dp))
                        HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                        Spacer(modifier = Modifier.height(14.dp))

                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color.White.copy(alpha = 0.04f),
                            border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.08f)),
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState())
                                    .padding(horizontal = 16.dp, vertical = 14.dp)
                            ) {
                                Text(
                                    text = docBody,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color(0xFFD5DCEB),
                                    lineHeight = 22.sp
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = { activeAgreementDoc = null },
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = Color(0xFFD5DCEB)
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(52.dp)
                            ) {
                                Text(
                                    text = strings.close,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }

                            Button(
                                onClick = {
                                    activeAgreementDoc = null
                                    onAcceptAndContinue()
                                },
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(52.dp)
                                    .testTag("agreement_modal_accept_button")
                            ) {
                                Text(
                                    text = "Принять",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
