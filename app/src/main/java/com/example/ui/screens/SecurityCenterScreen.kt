package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.SecuritySettingsEntity
import com.example.ui.components.CyberGridBackground
import com.example.ui.components.GlassCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.*
import com.example.viewmodel.AsimUiState
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun SecurityCenterScreen(
    state: AsimUiState,
    onOpenFaceEnrollOrVerify: (Boolean) -> Unit,
    onRemoveBiometric: () -> Unit,
    onUpdateSettings: (SecuritySettingsEntity) -> Unit,
    onChangePassword: (String, String) -> Unit,
    onRegenerateRecoveryKey: () -> Unit,
    onRevokeOtherSessions: () -> Unit,
    onRemoveTrustedDevice: (String) -> Unit,
    onMarkNotificationsRead: () -> Unit,
) {
    val user = state.activeUser ?: return
    val settings = state.securitySettings ?: SecuritySettingsEntity(userId = user.id)
    val enrolled = state.biometricEnrollment?.consentGranted == true

    var showChangePassword by remember { mutableStateOf(false) }

    CyberGridBackground {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Security Status Indicator
            item {
                GlassCard(borderColor = ElectricBlue.copy(alpha = 0.55f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("SECURITY CENTER", style = MaterialTheme.typography.labelMedium, color = ElectricCyan)
                            Text("Protection Score: ${state.securityScore}%", style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
                            Text(settings.encryptionStandard, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                        }
                        StatusPill(
                            text = if (state.securityScore >= 80) "FORTIFIED" else "NEEDS SETUP",
                            color = if (state.securityScore >= 80) EmeraldVerified else AmberWarning,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    LinearProgressIndicator(
                        progress = { state.securityScore / 100f },
                        modifier = Modifier.fillMaxWidth().height(7.dp).clip(CircleShape),
                        color = if (state.securityScore >= 80) EmeraldVerified else GoldAccent,
                    )
                    Spacer(Modifier.height(10.dp))
                    SecurityChecklistRow("PBKDF2-HMAC-SHA256 Master Key", true)
                    SecurityChecklistRow("Hardware Passkey Sign-In", settings.passkeyEnabled)
                    SecurityChecklistRow("Multi-Factor Guard (MFA)", settings.mfaEnabled)
                    SecurityChecklistRow("Face Liveness Enrollment", enrolled)
                }
            }

            // Protection Toggles & Biometrics
            item {
                SectionHeader("Authentication Controls", "Manage MFA, Passkeys, Password & Face Lock")
            }

            item {
                GlassCard {
                    ToggleSecurityRow(
                        title = "Multi-Factor Verification (MFA)",
                        subtitle = "Require second verification step for high-risk vault actions",
                        checked = settings.mfaEnabled,
                        onCheckedChange = { onUpdateSettings(settings.copy(mfaEnabled = it)) },
                    )
                    HorizontalDivider(color = SubtleBorder, modifier = Modifier.padding(vertical = 8.dp))
                    ToggleSecurityRow(
                        title = "Hardware Passkey / Biometric Login",
                        subtitle = "Allow Android BiometricPrompt passkey unlock on sign-in",
                        checked = settings.passkeyEnabled,
                        onCheckedChange = { onUpdateSettings(settings.copy(passkeyEnabled = it)) },
                    )
                    HorizontalDivider(color = SubtleBorder, modifier = Modifier.padding(vertical = 8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Face Verification Enrollment", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                            Text(
                                if (enrolled) "Enrolled with explicit consent (isolated encrypted hash)" else "Not enrolled yet",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary,
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { onOpenFaceEnrollOrVerify(!enrolled) },
                                modifier = Modifier.testTag("security_face_enroll_button"),
                                colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                            ) {
                                Text(if (enrolled) "Verify" else "Enroll")
                            }
                            if (enrolled) {
                                OutlinedButton(onClick = onRemoveBiometric) {
                                    Text("Remove", color = CrimsonAlert)
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = { showChangePassword = true },
                            modifier = Modifier.weight(1f).testTag("security_change_password_button"),
                        ) {
                            Icon(Icons.Rounded.Password, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Change Password")
                        }
                        OutlinedButton(
                            onClick = onRegenerateRecoveryKey,
                            modifier = Modifier.weight(1f).testTag("security_rotate_recovery_button"),
                            border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.6f)),
                        ) {
                            Icon(Icons.Rounded.Key, contentDescription = null, tint = GoldAccent, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Rotate Key", color = GoldAccent)
                        }
                    }
                }
            }

            // Active Sessions & Trusted Devices
            item {
                SectionHeader("Active Sessions & Devices", "Control signed-in endpoints") {
                    TextButton(onClick = onRevokeOtherSessions) {
                        Text("Sign Out Others", color = CrimsonAlert)
                    }
                }
            }

            items(state.trustedDevices, key = { it.id }) { dev ->
                GlassCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(dev.deviceName, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                            Text("${dev.osVersion} • Last seen ${formatTime(dev.lastSeenAt)}", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                        }
                        if (dev.isCurrentDevice) {
                            StatusPill("THIS DEVICE", EmeraldVerified)
                        } else {
                            TextButton(onClick = { onRemoveTrustedDevice(dev.id) }) {
                                Text("Remove", color = CrimsonAlert)
                            }
                        }
                    }
                }
            }

            items(state.sessions.take(5), key = { it.id }) { sess ->
                GlassCard(borderColor = if (sess.isActive) ElectricBlue.copy(alpha = 0.4f) else SubtleBorder) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text("Session • ${sess.deviceName}", style = MaterialTheme.typography.bodyLarge, color = TextPrimary)
                            Text("Started ${formatTime(sess.startedAt)}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        }
                        StatusPill(
                            text = if (sess.isActive) "ACTIVE" else "REVOKED",
                            color = if (sess.isActive) EmeraldVerified else TextMuted,
                        )
                    }
                }
            }

            // Notifications Inbox
            item {
                SectionHeader("Security Notifications", "${state.unreadNotificationCount} unread") {
                    if (state.unreadNotificationCount > 0) {
                        TextButton(onClick = onMarkNotificationsRead) {
                            Text("Mark All Read", color = ElectricCyan)
                        }
                    }
                }
            }
            if (state.notifications.isEmpty()) {
                item { GlassCard { Text("No notifications recorded.", color = TextSecondary) } }
            } else {
                items(state.notifications.take(6), key = { it.id }) { notif ->
                    GlassCard(borderColor = if (!notif.isRead) ElectricCyan.copy(alpha = 0.5f) else SubtleBorder) {
                        Text(notif.title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        Text(notif.message, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                        Text(formatTime(notif.timestamp), style = MaterialTheme.typography.labelSmall, color = TextMuted)
                    }
                }
            }

            // Security Events & Login History
            item {
                SectionHeader("Security Events & Audit Trail", "Immutable activity log")
            }
            items(state.securityEvents.take(10), key = { it.id }) { ev ->
                GlassCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(ev.eventType, style = MaterialTheme.typography.labelMedium, color = ElectricCyan)
                        Text(ev.severity, style = MaterialTheme.typography.labelSmall, color = if (ev.severity == "HIGH") CrimsonAlert else GoldAccent)
                    }
                    Text(ev.description, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                    Text(formatTime(ev.timestamp), style = MaterialTheme.typography.labelSmall, color = TextMuted)
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }

    if (showChangePassword) {
        var currentPwd by remember { mutableStateOf("") }
        var newPwd by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showChangePassword = false },
            containerColor = DeepNavySurface,
            title = { Text("Change Vault Password", color = TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = currentPwd,
                        onValueChange = { currentPwd = it },
                        label = { Text("Current Password") },
                        visualTransformation = PasswordVisualTransformation(),
                    )
                    OutlinedTextField(
                        value = newPwd,
                        onValueChange = { newPwd = it },
                        label = { Text("New Password (min 8 chars)") },
                        visualTransformation = PasswordVisualTransformation(),
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    onChangePassword(currentPwd, newPwd)
                    showChangePassword = false
                }) { Text("Update Password") }
            },
            dismissButton = {
                TextButton(onClick = { showChangePassword = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun SecurityChecklistRow(label: String, enabled: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
        Icon(
            if (enabled) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
            contentDescription = null,
            tint = if (enabled) EmeraldVerified else AmberWarning,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun ToggleSecurityRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

private fun formatTime(ms: Long): String {
    val fmt = SimpleDateFormat("MMM dd, HH:mm", Locale.getDefault())
    return fmt.format(Date(ms))
}
