package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.ui.components.CyberGridBackground
import com.example.ui.components.GlassCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.*
import com.example.viewmodel.AsimUiState
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun ProfilePrivacyScreen(
    state: AsimUiState,
    onUpdateProfile: (String, String, String, String, String?) -> Unit,
    onExportAllData: (Uri) -> Unit,
    onDeleteAccount: () -> Unit,
    onLogout: () -> Unit,
) {
    val user = state.activeUser ?: return
    var fullName by remember(user.id) { mutableStateOf(user.fullName) }
    var mobile by remember(user.id) { mutableStateOf(user.mobileNumber) }
    var orgName by remember(user.id) { mutableStateOf(user.organizationName) }
    var city by remember(user.id) { mutableStateOf(user.city) }
    var avatarUri by remember(user.id) { mutableStateOf(user.avatarUri) }
    var confirmDelete by remember { mutableStateOf(false) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri -> if (uri != null) avatarUri = uri.toString() },
    )

    val exportJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
        onResult = { uri -> if (uri != null) onExportAllData(uri) },
    )

    CyberGridBackground {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Profile Editor Card
            item {
                SectionHeader("Profile Settings", "Manage your identity metadata")
                Spacer(Modifier.height(8.dp))
                GlassCard {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = ElevatedNavy,
                            border = BorderStroke(1.dp, ElectricCyan),
                            modifier = Modifier.size(64.dp),
                        ) {
                            if (!avatarUri.isNullOrBlank()) {
                                AsyncImage(
                                    model = avatarUri,
                                    contentDescription = "Profile avatar",
                                    modifier = Modifier.fillMaxSize().clip(CircleShape),
                                    contentScale = ContentScale.Crop,
                                )
                            } else {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Rounded.Person, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(32.dp))
                                }
                            }
                        }
                        Column {
                            Text(user.email, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                            Text(state.activeCategory.label, style = MaterialTheme.typography.labelSmall, color = GoldAccent)
                            TextButton(
                                onClick = {
                                    photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                },
                                contentPadding = PaddingValues(0.dp),
                            ) {
                                Text("Change Avatar", color = ElectricCyan)
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(value = fullName, onValueChange = { fullName = it }, label = { Text("Full Name") }, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(value = mobile, onValueChange = { mobile = it }, label = { Text("Mobile Number") }, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(value = orgName, onValueChange = { orgName = it }, label = { Text("Organization / Institution") }, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(value = city, onValueChange = { city = it }, label = { Text("City") }, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = { onUpdateProfile(fullName, mobile, orgName, city, avatarUri) },
                        modifier = Modifier.fillMaxWidth().testTag("profile_save_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                    ) {
                        Text("Save Profile Changes")
                    }
                }
            }

            // Privacy Controls & Data Portability
            item {
                SectionHeader("Privacy & Data Control", "Export, access logs & account erasure")
                Spacer(Modifier.height(8.dp))
                GlassCard(borderColor = ElectricCyan.copy(alpha = 0.45f)) {
                    Text(
                        "You own 100% of your data. ASIM SECRET never sells personal data and never serves behavioral ads.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                    )
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = { exportJsonLauncher.launch("asim_secret_data_export.json") },
                        modifier = Modifier.fillMaxWidth().testTag("privacy_export_data_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = VioletGlow),
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Download My Data Archive (JSON)")
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = onLogout,
                            modifier = Modifier.weight(1f).testTag("profile_logout_button"),
                            border = BorderStroke(1.dp, GoldAccent),
                        ) {
                            Icon(Icons.Rounded.Logout, contentDescription = null, tint = GoldAccent, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Sign Out", color = GoldAccent)
                        }
                        OutlinedButton(
                            onClick = { confirmDelete = true },
                            modifier = Modifier.weight(1f).testTag("privacy_delete_account_button"),
                            border = BorderStroke(1.dp, CrimsonAlert),
                        ) {
                            Icon(Icons.Rounded.DeleteForever, contentDescription = null, tint = CrimsonAlert, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Delete Vault", color = CrimsonAlert)
                        }
                    }
                }
            }

            // Consent Records
            item {
                SectionHeader("Consent History", "${state.consentRecords.size} recorded decisions")
            }
            items(state.consentRecords.take(6), key = { it.id }) { consent ->
                GlassCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(consent.consentType, style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                            Text("Policy ${consent.policyVersion} • ${formatDate(consent.timestamp)}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        }
                        StatusPill(
                            text = if (consent.granted) "GRANTED" else "REVOKED",
                            color = if (consent.granted) EmeraldVerified else CrimsonAlert,
                        )
                    }
                }
            }

            // Access Audit Logs
            item {
                SectionHeader("Access & Audit Logs", "Owner-visible record of vault activity")
            }
            items(state.auditLogs.take(8), key = { it.id }) { log ->
                GlassCard {
                    Text(log.action, style = MaterialTheme.typography.labelMedium, color = ElectricCyan)
                    Text(log.details, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                    Text(formatDate(log.timestamp), style = MaterialTheme.typography.labelSmall, color = TextMuted)
                }
            }

            // Legal & Contact
            item {
                GlassCard {
                    Text("PRIVACY POLICY, TERMS & CONTACT", style = MaterialTheme.typography.labelMedium, color = GoldAccent)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "• Encryption: AES-256-GCM hardware-backed keys in Android Keystore.\n" +
                            "• Biometrics: Isolated encrypted signature hash; raw camera frames never stored.\n" +
                            "• Contact: security@asimsecret.vault",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                    )
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = DeepNavySurface,
            title = { Text("Delete Account & Wipe Vault?", color = CrimsonAlert) },
            text = {
                Text(
                    "This permanently erases your profile, encrypted records, encrypted documents, biometric data, and audit history from this device. This action cannot be undone.",
                    color = TextSecondary,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmDelete = false
                        onDeleteAccount()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonAlert),
                ) { Text("Permanently Delete") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("Cancel") }
            },
        )
    }
}

private fun formatDate(ms: Long): String {
    return SimpleDateFormat("MMM dd, yyyy HH:mm", Locale.getDefault()).format(Date(ms))
}
