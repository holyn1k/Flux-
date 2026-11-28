package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.SettingsEthernet
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.flux.shared.max.MaxConnectionProtocolMode

@Composable
fun ConnectionProtocolPickerDialog(
    currentMode: MaxConnectionProtocolMode,
    connectionDiagnostics: String = "",
    onSelectMode: (MaxConnectionProtocolMode) -> Unit,
    onRetryCurrent: () -> Unit,
    onDismiss: () -> Unit
) {
    var selectedMode by remember(currentMode) { mutableStateOf(currentMode) }
    val hasChanged = selectedMode != currentMode

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.SettingsEthernet,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = "Протокол подключения",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Выбранный протокол сохраняется постоянно и применяется сразу.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (connectionDiagnostics.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("protocol_diagnostics_badge")
                    ) {
                        Text(
                            text = connectionDiagnostics,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                        )
                    }
                }

                ProtocolOptionCard(
                    title = "Старый (как в 1.1 и 1.2)",
                    description = "Чистый протокол api.oneme.ru (v10) без LOGIN2, APK-проверок и обхода VPN.",
                    icon = Icons.Rounded.History,
                    selected = selectedMode == MaxConnectionProtocolMode.LEGACY_V12,
                    tag = "protocol_option_legacy",
                    onClick = { selectedMode = MaxConnectionProtocolMode.LEGACY_V12 }
                )

                ProtocolOptionCard(
                    title = "WebSocket (web.max.ru)",
                    description = "Стабильный HTTPS/WebSocket канал ws-api.oneme.ru — устойчив к обрывам мобильных сетей и DPI.",
                    icon = Icons.Rounded.Public,
                    selected = selectedMode == MaxConnectionProtocolMode.WEBSOCKET_STABLE,
                    tag = "protocol_option_websocket",
                    onClick = { selectedMode = MaxConnectionProtocolMode.WEBSOCKET_STABLE }
                )

                ProtocolOptionCard(
                    title = "Новый (1.3+)",
                    description = "Сервер api2.oneme.ru (v11), авто-переключение TCP/WebSocket, IPv6/NAT64 и обход VPN.",
                    icon = Icons.Rounded.Bolt,
                    selected = selectedMode == MaxConnectionProtocolMode.MODERN_V13,
                    tag = "protocol_option_modern",
                    onClick = { selectedMode = MaxConnectionProtocolMode.MODERN_V13 }
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (hasChanged) {
                        onSelectMode(selectedMode)
                    } else {
                        onRetryCurrent()
                    }
                    onDismiss()
                },
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("protocol_apply_button")
            ) {
                Text(if (hasChanged) "Сохранить и подключить" else "Переподключиться")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("protocol_cancel_button")
            ) {
                Text("Отмена")
            }
        }
    )
}

@Composable
private fun ProtocolOptionCard(
    title: String,
    description: String,
    icon: ImageVector,
    selected: Boolean,
    tag: String,
    onClick: () -> Unit
) {
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    }
    val borderColor = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
    }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            RadioButton(
                selected = selected,
                onClick = null,
                modifier = Modifier.padding(top = 2.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
