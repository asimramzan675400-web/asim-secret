package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import coil.compose.AsyncImage
import com.example.data.AccountCategory
import com.example.security.CryptoVaultManager
import com.example.ui.components.AsimBrandHeader
import com.example.ui.components.CyberGridBackground
import com.example.ui.components.GlassCard
import com.example.ui.theme.*

enum class AuthMode { LOGIN, SIGN_UP, RECOVERY }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AuthScreen(
    initialMode: AuthMode,
    isBusy: Boolean,
    statusMessage: String?,
    isErrorStatus: Boolean,
    onBackHome: () -> Unit,
    onLogin: (String, String) -> Unit,
    onBiometricPasskeyLogin: (String) -> Unit,
    onRegister: (
        fullName: String,
        email: String,
        mobile: String,
        category: AccountCategory,
        orgName: String,
        city: String,
        avatarUri: String?,
        password: String,
    ) -> Unit,
    onRecover: (email: String, recoveryKey: String, newPassword: String) -> Unit,
    onDismissStatus: () -> Unit,
) {
    val context = LocalContext.current
    var mode by remember(initialMode) { mutableStateOf(initialMode) }
    var showOAuthGuide by remember { mutableStateOf(false) }

    // Login & shared fields
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    // Sign-Up fields
    var fullName by remember { mutableStateOf("") }
    var mobile by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(AccountCategory.PERSONAL_USER) }
    var categoryExpanded by remember { mutableStateOf(false) }
    var organizationName by remember { mutableStateOf("") }
    var city by remember { mutableStateOf("") }
    var avatarUri by remember { mutableStateOf<Uri?>(null) }

    // Recovery fields
    var recoveryKey by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var localError by remember { mutableStateOf<String?>(null) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri -> if (uri != null) avatarUri = uri },
    )

    CyberGridBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                IconButton(
                    onClick = onBackHome,
                    modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back to Home", tint = TextPrimary)
                }
                AsimBrandHeader(subtitle = "ZERO-TRUST AUTHENTICATION GATEWAY")
            }

            // Mode Tabs
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                val tabs = listOf(
                    AuthMode.LOGIN to "Login",
                    AuthMode.SIGN_UP to "Sign Up",
                    AuthMode.RECOVERY to "Recover",
                )
                tabs.forEachIndexed { idx, (tabMode, label) ->
                    SegmentedButton(
                        selected = mode == tabMode,
                        onClick = {
                            mode = tabMode
                            localError = null
                            onDismissStatus()
                        },
                        shape = SegmentedButtonDefaults.itemShape(index = idx, count = tabs.size),
                    ) {
                        Text(label, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            if (localError != null || statusMessage != null) {
                val msg = localError ?: statusMessage.orEmpty()
                val err = localError != null || isErrorStatus
                GlassCard(
                    borderColor = if (err) CrimsonAlert else EmeraldVerified,
                    containerColor = if (err) CrimsonContainer else EmeraldContainer,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            if (err) Icons.Rounded.ErrorOutline else Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = if (err) CrimsonAlert else EmeraldVerified,
                        )
                        Text(msg, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                    }
                }
            }

            GlassCard {
                when (mode) {
                    AuthMode.LOGIN -> {
                        Text("SECURE VAULT LOGIN", style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Authenticate with your encrypted passphrase or device hardware passkey.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                        )
                        Spacer(Modifier.height(14.dp))

                        OutlinedTextField(
                            value = email,
                            onValueChange = { email = it },
                            label = { Text("Email Address") },
                            leadingIcon = { Icon(Icons.Rounded.Email, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("login_email_input"),
                        )
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = { Text("Vault Password") },
                            leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null) },
                            trailingIcon = {
                                IconButton(onClick = { showPassword = !showPassword }) {
                                    Icon(
                                        if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                        contentDescription = "Toggle password visibility",
                                    )
                                }
                            },
                            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("login_password_input"),
                        )
                        Spacer(Modifier.height(16.dp))

                        Button(
                            onClick = {
                                localError = null
                                onLogin(email, password)
                            },
                            enabled = !isBusy,
                            modifier = Modifier.fillMaxWidth().height(52.dp).testTag("login_submit_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            if (isBusy) {
                                CircularProgressIndicator(modifier = Modifier.size(22.dp), color = TextPrimary, strokeWidth = 2.dp)
                            } else {
                                Text("UNLOCK & SIGN IN", style = MaterialTheme.typography.labelLarge)
                            }
                        }

                        Spacer(Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = {
                                if (email.isBlank()) {
                                    localError = "Enter your registered email first to use hardware passkey unlock."
                                    return@OutlinedButton
                                }
                                val activity = context as? FragmentActivity
                                if (activity == null) {
                                    localError = "Biometric host unavailable."
                                    return@OutlinedButton
                                }
                                val manager = BiometricManager.from(context)
                                val canAuth = manager.canAuthenticate(
                                    BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL
                                )
                                if (canAuth != BiometricManager.BIOMETRIC_SUCCESS) {
                                    localError = "Device biometric or screen lock is not configured on this device."
                                    return@OutlinedButton
                                }
                                val prompt = BiometricPrompt(
                                    activity,
                                    ContextCompat.getMainExecutor(context),
                                    object : BiometricPrompt.AuthenticationCallback() {
                                        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                                            onBiometricPasskeyLogin(email)
                                        }

                                        override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                                            localError = errString.toString()
                                        }
                                    }
                                )
                                val info = BiometricPrompt.PromptInfo.Builder()
                                    .setTitle("ASIM SECRET Hardware Passkey")
                                    .setSubtitle("Verify device biometric to sign in as $email")
                                    .setAllowedAuthenticators(
                                        BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL
                                    )
                                    .build()
                                prompt.authenticate(info)
                            },
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("login_passkey_button"),
                            border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.7f)),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Icon(Icons.Rounded.Fingerprint, contentDescription = null, tint = GoldAccent)
                            Spacer(Modifier.width(8.dp))
                            Text("PASSKEY / BIOMETRIC SIGN-IN", color = GoldAccent)
                        }
                    }

                    AuthMode.SIGN_UP -> {
                        Text("CREATE ENCRYPTED VAULT", style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Every account receives an isolated AES-256-GCM vault and offline Recovery Key.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                        )
                        Spacer(Modifier.height(14.dp))

                        // Profile Picture Picker (Zero-permission Photo Picker)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = ElevatedNavy,
                                border = BorderStroke(1.dp, ElectricBlue),
                                modifier = Modifier.size(64.dp),
                            ) {
                                if (avatarUri != null) {
                                    AsyncImage(
                                        model = avatarUri,
                                        contentDescription = "Selected profile picture",
                                        modifier = Modifier.fillMaxSize().clip(CircleShape),
                                        contentScale = ContentScale.Crop,
                                    )
                                } else {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Rounded.PersonAdd, contentDescription = null, tint = ElectricCyan)
                                    }
                                }
                            }
                            OutlinedButton(
                                onClick = {
                                    photoPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                modifier = Modifier.minimumInteractiveComponentSize(),
                            ) {
                                Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (avatarUri == null) "Add Profile Photo" else "Change Photo")
                            }
                        }

                        Spacer(Modifier.height(12.dp))
                        OutlinedTextField(
                            value = fullName,
                            onValueChange = { fullName = it },
                            label = { Text("Full Name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("signup_name_input"),
                        )
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = email,
                            onValueChange = { email = it },
                            label = { Text("Email Address") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("signup_email_input"),
                        )
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = mobile,
                            onValueChange = { mobile = it },
                            label = { Text("Mobile Number") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("signup_mobile_input"),
                        )
                        Spacer(Modifier.height(10.dp))

                        ExposedDropdownMenuBox(
                            expanded = categoryExpanded,
                            onExpandedChange = { categoryExpanded = !categoryExpanded },
                        ) {
                            OutlinedTextField(
                                value = selectedCategory.label,
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Account Category") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = categoryExpanded) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                    .testTag("signup_category_dropdown"),
                            )
                            ExposedDropdownMenu(
                                expanded = categoryExpanded,
                                onDismissRequest = { categoryExpanded = false },
                            ) {
                                AccountCategory.entries.forEach { cat ->
                                    DropdownMenuItem(
                                        text = { Text(cat.label) },
                                        onClick = {
                                            selectedCategory = cat
                                            categoryExpanded = false
                                        },
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = organizationName,
                            onValueChange = { organizationName = it },
                            label = { Text("Organization / Institution") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("signup_org_input"),
                        )
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = city,
                            onValueChange = { city = it },
                            label = { Text("City") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("signup_city_input"),
                        )
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = { Text("Master Password (min 8 chars)") },
                            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { showPassword = !showPassword }) {
                                    Icon(
                                        if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                        contentDescription = "Toggle password visibility",
                                    )
                                }
                            },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("signup_password_input"),
                        )

                        if (password.isNotEmpty()) {
                            val (strength, label) = CryptoVaultManager.evaluatePasswordStrength(password)
                            Spacer(Modifier.height(8.dp))
                            LinearProgressIndicator(
                                progress = { strength / 100f },
                                modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
                                color = when {
                                    strength >= 80 -> EmeraldVerified
                                    strength >= 50 -> GoldAccent
                                    else -> CrimsonAlert
                                },
                            )
                            Spacer(Modifier.height(4.dp))
                            Text("Strength: $label ($strength%)", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        }

                        Spacer(Modifier.height(16.dp))
                        Button(
                            onClick = {
                                localError = null
                                onRegister(
                                    fullName,
                                    email,
                                    mobile,
                                    selectedCategory,
                                    organizationName,
                                    city,
                                    avatarUri?.toString(),
                                    password,
                                )
                            },
                            enabled = !isBusy,
                            modifier = Modifier.fillMaxWidth().height(52.dp).testTag("signup_submit_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Text("CREATE ENCRYPTED ACCOUNT", style = MaterialTheme.typography.labelLarge)
                        }
                    }

                    AuthMode.RECOVERY -> {
                        Text("ACCOUNT RECOVERY", style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Reset your password offline using your ASIM Recovery Key. All prior sessions will be revoked.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                        )
                        Spacer(Modifier.height(14.dp))
                        OutlinedTextField(
                            value = email,
                            onValueChange = { email = it },
                            label = { Text("Registered Email") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("recovery_email_input"),
                        )
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = recoveryKey,
                            onValueChange = { recoveryKey = it },
                            label = { Text("Recovery Key (ASIM-XXXX-XXXX-XXXX-XXXX)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("recovery_key_input"),
                        )
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = newPassword,
                            onValueChange = { newPassword = it },
                            label = { Text("New Vault Password") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("recovery_new_password_input"),
                        )
                        Spacer(Modifier.height(16.dp))
                        Button(
                            onClick = {
                                localError = null
                                onRecover(email, recoveryKey, newPassword)
                            },
                            enabled = !isBusy,
                            modifier = Modifier.fillMaxWidth().height(52.dp).testTag("recovery_submit_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = VioletGlow),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Text("VERIFY RECOVERY KEY & RESET", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }

            // Honest Cloud Federation / OAuth Setup Notice (no fake buttons!)
            GlassCard(borderColor = SubtleBorder) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("LOCAL ENCRYPTED VAULT MODE", style = MaterialTheme.typography.labelMedium, color = ElectricCyan)
                        Text(
                            "Running with Android Keystore AES-256-GCM + Room isolation. Cloud OAuth (Google/GitHub) requires external provider credentials.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                        )
                    }
                    TextButton(onClick = { showOAuthGuide = true }) {
                        Text("Setup Guide", color = GoldAccent)
                    }
                }
            }
        }
    }

    if (showOAuthGuide) {
        AlertDialog(
            onDismissRequest = { showOAuthGuide = false },
            containerColor = DeepNavySurface,
            title = { Text("Cloud Sync & OAuth Setup", color = TextPrimary) },
            text = {
                Text(
                    "To connect external Google or GitHub OAuth and cloud storage:\n\n" +
                        "1. Enable Firebase Authentication + Firestore in AI Studio or configure a Supabase project.\n" +
                        "2. Register your app's SHA-1 / SHA-256 fingerprints and OAuth client IDs in your provider console.\n" +
                        "3. Keep OAuth client secrets exclusively on the backend/provider console—never in client code.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                )
            },
            confirmButton = {
                TextButton(onClick = { showOAuthGuide = false }) {
                    Text("Understood", color = ElectricCyan)
                }
            },
        )
    }
}
