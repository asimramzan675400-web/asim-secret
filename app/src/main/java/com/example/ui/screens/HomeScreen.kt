package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.components.*
import com.example.ui.theme.*
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(
    onGetStarted: () -> Unit,
    onSecureLogin: () -> Unit,
) {
    val scrollState = rememberScrollState()
    val scope = rememberCoroutineScope()
    var showPolicyDialog by remember { mutableStateOf<String?>(null) }

    CyberGridBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            // Top Brand Bar
            AsimBrandHeader()

            // Hero Banner Card
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_hero_vault_1795854410820),
                    contentDescription = "ASIM SECRET encrypted vault graphic",
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(230.dp),
                    contentScale = ContentScale.Crop,
                )
                Surface(
                    modifier = Modifier.matchParentSize(),
                    color = ObsidianBlack.copy(alpha = 0.56f),
                ) {}
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    StatusPill(
                        text = "AES-256-GCM • ANDROID KEYSTORE",
                        color = GoldAccent,
                        icon = Icons.Rounded.VerifiedUser,
                    )
                    Text(
                        text = "YOUR DIGITAL LIFE.\nPROTECTED.",
                        style = MaterialTheme.typography.displayMedium,
                        color = TextPrimary,
                    )
                    Text(
                        text = "One secure place for your personal information, identity and important documents.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = TextSecondary,
                    )
                }
            }

            // Primary Action Buttons
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onGetStarted,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("home_get_started_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = TextPrimary),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Text("GET STARTED", style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.width(8.dp))
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = onSecureLogin,
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("home_secure_login_button"),
                        border = BorderStroke(1.dp, ElectricCyan),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Icon(Icons.Rounded.LockOpen, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("SECURE LOGIN", color = ElectricCyan, style = MaterialTheme.typography.labelLarge)
                    }

                    OutlinedButton(
                        onClick = { scope.launch { scrollState.animateScrollTo(780) } },
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("home_explore_security_button"),
                        border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.7f)),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Icon(Icons.Rounded.Security, contentDescription = null, tint = GoldAccent, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("EXPLORE", color = GoldAccent, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            // Live Biometric Reticle Visual
            GlassCard(borderColor = VioletGlow.copy(alpha = 0.45f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Image(
                            painter = painterResource(id = R.drawable.img_biometric_shield_1795854410866),
                            contentDescription = "Biometric scanner mesh illustration",
                            modifier = Modifier
                                .size(116.dp)
                                .clip(RoundedCornerShape(18.dp)),
                            contentScale = ContentScale.Crop,
                        )
                        AnimatedBiometricReticle(size = 118.dp, accentColor = ElectricCyan)
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text("BIOMETRIC GATEWAY", style = MaterialTheme.typography.labelMedium, color = ElectricCyan)
                        Text(
                            "Liveness + Hardware Verification",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                        )
                        Text(
                            "Requires explicit camera consent, active eye-blink liveness, and hardware biometric or passphrase confirmation before unlocking sensitive records.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                        )
                    }
                }
            }

            // Features Showcase
            SectionHeader(
                title = "Platform Capabilities",
                subtitle = "Zero-trust architecture across personal, academic, and enterprise vaults",
            )

            FeatureGridCard(
                icon = Icons.Rounded.EnhancedEncryption,
                accent = ElectricBlue,
                title = "Encrypted Personal Data Vault",
                description = "AES-256-GCM encryption backed by Android Keystore for personal IDs, addresses, academic records, credentials, and private files.",
            )
            FeatureGridCard(
                icon = Icons.Rounded.FaceRetouchingNatural,
                accent = VioletGlow,
                title = "Biometric Identity & Liveness",
                description = "CameraX + ML Kit active liveness verification paired with Android BiometricPrompt. Biometric templates remain isolated and encrypted.",
            )
            FeatureGridCard(
                icon = Icons.Rounded.School,
                accent = GoldAccent,
                title = "Dedicated Role Portals",
                description = "Tailored workspaces for Students, Teachers, Employees, School/College/University Admins, Organizations, and Super Administrators.",
            )
            FeatureGridCard(
                icon = Icons.Rounded.AdminPanelSettings,
                accent = EmeraldVerified,
                title = "Strict Admin Privacy Separation",
                description = "Super Administrators oversee platform health, roles, and security audits without automatic access to private user documents.",
            )

            // About, Privacy, Terms & Contact Links
            GlassCard {
                Text("ABOUT ASIM SECRET & GOVERNANCE", style = MaterialTheme.typography.labelMedium, color = GoldAccent)
                Spacer(Modifier.height(6.dp))
                Text(
                    "ASIM SECRET is a privacy-first digital vault designed so individuals and institutions stay in complete control of their identity, files, and consent. We never sell personal data or display ads.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TextButton(onClick = { showPolicyDialog = "privacy" }) {
                        Text("Privacy Policy", color = ElectricCyan)
                    }
                    TextButton(onClick = { showPolicyDialog = "terms" }) {
                        Text("Terms", color = ElectricCyan)
                    }
                    TextButton(onClick = { showPolicyDialog = "contact" }) {
                        Text("Contact", color = GoldAccent)
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }

    if (showPolicyDialog != null) {
        val (title, body) = when (showPolicyDialog) {
            "privacy" -> "Privacy Policy" to "ASIM SECRET encrypts your sensitive vault records and private documents on-device using Android Keystore AES-256-GCM keys. Biometric face enrollment stores only an encrypted salted mathematical hash with your explicit informed consent—raw camera frames are never persisted. You may view, export, or permanently delete your data at any time."
            "terms" -> "Terms & Conditions" to "You retain sole ownership of all records and documents stored in ASIM SECRET. While industry-standard encryption and multi-layer verification are enforced, no digital system can be guaranteed 100% immune to all threats. Keep your Recovery Key stored offline."
            else -> "Contact ASIM SECRET" to "Platform Security & Privacy Desk\nSupport Email: security@asimsecret.vault\nPlatform Governance: In-App Security Center & Audit Portal"
        }
        AlertDialog(
            onDismissRequest = { showPolicyDialog = null },
            containerColor = DeepNavySurface,
            title = { Text(title, color = TextPrimary) },
            text = { Text(body, color = TextSecondary, style = MaterialTheme.typography.bodyMedium) },
            confirmButton = {
                TextButton(onClick = { showPolicyDialog = null }) {
                    Text("Close", color = ElectricCyan)
                }
            },
        )
    }
}

@Composable
private fun FeatureGridCard(
    icon: ImageVector,
    accent: Color,
    title: String,
    description: String,
) {
    GlassCard(borderColor = accent.copy(alpha = 0.35f)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = accent.copy(alpha = 0.16f),
                modifier = Modifier.size(44.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(24.dp))
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = TextPrimary, fontWeight = FontWeight.SemiBold)
                Text(description, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
            }
        }
    }
}
