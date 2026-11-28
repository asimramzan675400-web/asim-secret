package com.example

import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.AsimDatabase
import com.example.data.AsimRepository
import com.example.data.SessionPreferences
import com.example.ui.components.AsimBrandHeader
import com.example.ui.screens.*
import com.example.ui.theme.*
import com.example.viewmodel.AsimViewModel

enum class AppScreen {
    HOME,
    AUTH_LOGIN,
    AUTH_SIGNUP,
    DASHBOARD,
    VAULT,
    SECURITY_CENTER,
    PROFILE_PRIVACY,
    FACE_VERIFY,
    FACE_ENROLL,
}

private data class NavTab(
    val screen: AppScreen,
    val label: String,
    val icon: ImageVector,
)

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val db = AsimDatabase.getInstance(applicationContext)
        val prefs = SessionPreferences(applicationContext)
        val repository = AsimRepository(applicationContext, db.vaultDao(), prefs)

        setContent {
            AsimSecretTheme {
                val viewModel: AsimViewModel = viewModel(
                    factory = viewModelFactory {
                        initializer { AsimViewModel(repository) }
                    }
                )
                AsimSecretApp(viewModel = viewModel)
            }
        }
    }
}

@Composable
fun AsimSecretApp(viewModel: AsimViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var currentScreen by remember { mutableStateOf(AppScreen.HOME) }
    val snackbarHostState = remember { SnackbarHostState() }
    val clipboard = LocalClipboardManager.current

    // Sync screen transitions when session state changes
    LaunchedEffect(state.activeUser?.id) {
        if (state.activeUser != null && currentScreen in listOf(AppScreen.HOME, AppScreen.AUTH_LOGIN, AppScreen.AUTH_SIGNUP)) {
            currentScreen = AppScreen.DASHBOARD
        } else if (state.activeUser == null && currentScreen !in listOf(AppScreen.HOME, AppScreen.AUTH_LOGIN, AppScreen.AUTH_SIGNUP)) {
            currentScreen = AppScreen.HOME
        }
    }

    LaunchedEffect(state.statusMessage) {
        val msg = state.statusMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    // Back handling for secondary screens
    if (currentScreen in listOf(AppScreen.AUTH_LOGIN, AppScreen.AUTH_SIGNUP)) {
        BackHandler { currentScreen = AppScreen.HOME }
    } else if (currentScreen in listOf(AppScreen.FACE_VERIFY, AppScreen.FACE_ENROLL)) {
        BackHandler { currentScreen = AppScreen.DASHBOARD }
    } else if (state.activeUser != null && currentScreen != AppScreen.DASHBOARD) {
        BackHandler { currentScreen = AppScreen.DASHBOARD }
    }

    if (state.activeUser == null) {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            containerColor = ObsidianBlack,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
        ) { padding ->
            Box(modifier = Modifier.padding(padding)) {
                when (currentScreen) {
                    AppScreen.AUTH_LOGIN -> AuthScreen(
                        initialMode = AuthMode.LOGIN,
                        isBusy = state.isBusy,
                        statusMessage = state.statusMessage,
                        isErrorStatus = state.isErrorStatus,
                        onBackHome = { currentScreen = AppScreen.HOME },
                        onLogin = { e, p -> viewModel.login(e, p) { currentScreen = AppScreen.DASHBOARD } },
                        onBiometricPasskeyLogin = { e -> viewModel.loginWithHardwareBiometric(e) { currentScreen = AppScreen.DASHBOARD } },
                        onRegister = { fn, e, m, c, o, ci, av, p ->
                            viewModel.register(fn, e, m, c, o, ci, av, p) { currentScreen = AppScreen.DASHBOARD }
                        },
                        onRecover = { e, rk, np -> viewModel.recoverAccount(e, rk, np) { currentScreen = AppScreen.AUTH_LOGIN } },
                        onDismissStatus = { viewModel.clearStatusMessage() },
                    )

                    AppScreen.AUTH_SIGNUP -> AuthScreen(
                        initialMode = AuthMode.SIGN_UP,
                        isBusy = state.isBusy,
                        statusMessage = state.statusMessage,
                        isErrorStatus = state.isErrorStatus,
                        onBackHome = { currentScreen = AppScreen.HOME },
                        onLogin = { e, p -> viewModel.login(e, p) { currentScreen = AppScreen.DASHBOARD } },
                        onBiometricPasskeyLogin = { e -> viewModel.loginWithHardwareBiometric(e) { currentScreen = AppScreen.DASHBOARD } },
                        onRegister = { fn, e, m, c, o, ci, av, p ->
                            viewModel.register(fn, e, m, c, o, ci, av, p) { currentScreen = AppScreen.DASHBOARD }
                        },
                        onRecover = { e, rk, np -> viewModel.recoverAccount(e, rk, np) { currentScreen = AppScreen.AUTH_LOGIN } },
                        onDismissStatus = { viewModel.clearStatusMessage() },
                    )

                    else -> HomeScreen(
                        onGetStarted = { currentScreen = AppScreen.AUTH_SIGNUP },
                        onSecureLogin = { currentScreen = AppScreen.AUTH_LOGIN },
                    )
                }
            }
        }
    } else if (currentScreen == AppScreen.FACE_VERIFY || currentScreen == AppScreen.FACE_ENROLL) {
        FaceVerificationScreen(
            isEnrollmentMode = currentScreen == AppScreen.FACE_ENROLL,
            enrollment = state.biometricEnrollment,
            onBack = { currentScreen = AppScreen.DASHBOARD },
            onEnrollComplete = { sig, consent ->
                viewModel.enrollFaceIdentity(sig, consent) { currentScreen = AppScreen.SECURITY_CENTER }
            },
            onVerifyPassphrase = { pwd -> viewModel.verifyPassphrase(pwd) },
            onRecordVerificationAttempt = { live, confirm, cb ->
                viewModel.completeVerificationCheck(live, confirm, cb)
            },
            onRemoveEnrollment = {
                viewModel.removeBiometricEnrollment()
                currentScreen = AppScreen.SECURITY_CENTER
            },
        )
    } else {
        val tabs = remember {
            listOf(
                NavTab(AppScreen.DASHBOARD, "Portal", Icons.Rounded.Dashboard),
                NavTab(AppScreen.VAULT, "Vault", Icons.Rounded.FolderSpecial),
                NavTab(AppScreen.SECURITY_CENTER, "Security", Icons.Rounded.Security),
                NavTab(AppScreen.PROFILE_PRIVACY, "Privacy", Icons.Rounded.AdminPanelSettings),
            )
        }

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 680.dp
            Scaffold(
                snackbarHost = { SnackbarHost(snackbarHostState) },
                containerColor = ObsidianBlack,
                topBar = {
                    Surface(color = MidnightNavy.copy(alpha = 0.94f), tonalElevation = 4.dp) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .windowInsetsPadding(WindowInsets.statusBars)
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AsimBrandHeader(subtitle = state.activeCategory.label.uppercase())
                            IconButton(
                                onClick = { currentScreen = AppScreen.FACE_VERIFY },
                                modifier = Modifier.minimumInteractiveComponentSize(),
                            ) {
                                Icon(
                                    Icons.Rounded.FaceRetouchingNatural,
                                    contentDescription = "Verify Identity",
                                    tint = if (state.isVaultUnlocked) EmeraldVerified else GoldAccent,
                                )
                            }
                        }
                    }
                },
                bottomBar = {
                    if (!useRail) {
                        NavigationBar(
                            containerColor = MidnightNavy,
                            windowInsets = WindowInsets.navigationBars,
                        ) {
                            tabs.forEach { tab ->
                                NavigationBarItem(
                                    selected = currentScreen == tab.screen,
                                    onClick = { currentScreen = tab.screen },
                                    icon = {
                                        if (tab.screen == AppScreen.SECURITY_CENTER && state.unreadNotificationCount > 0) {
                                            BadgedBox(badge = { Badge { Text(state.unreadNotificationCount.toString()) } }) {
                                                Icon(tab.icon, contentDescription = tab.label)
                                            }
                                        } else {
                                            Icon(tab.icon, contentDescription = tab.label)
                                        }
                                    },
                                    label = { Text(tab.label) },
                                )
                            }
                        }
                    }
                },
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    if (useRail) {
                        NavigationRail(containerColor = MidnightNavy) {
                            tabs.forEach { tab ->
                                NavigationRailItem(
                                    selected = currentScreen == tab.screen,
                                    onClick = { currentScreen = tab.screen },
                                    icon = { Icon(tab.icon, contentDescription = tab.label) },
                                    label = { Text(tab.label) },
                                )
                            }
                        }
                    }
                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        when (currentScreen) {
                            AppScreen.VAULT -> VaultScreen(
                                state = state,
                                onRequestFaceUnlock = { currentScreen = AppScreen.FACE_VERIFY },
                                onCreateFolder = viewModel::createFolder,
                                onToggleFolderLock = viewModel::toggleFolderLock,
                                onDeleteFolder = viewModel::deleteFolder,
                                onSaveRecord = viewModel::saveRecord,
                                onDeleteRecord = viewModel::deleteRecord,
                                onImportDocument = viewModel::importDocument,
                                onExportDocument = viewModel::exportDocument,
                                onRenameDocument = viewModel::renameDocument,
                                onToggleDocumentSensitive = viewModel::toggleDocumentSensitivity,
                                onDeleteDocument = viewModel::deleteDocument,
                            )

                            AppScreen.SECURITY_CENTER -> SecurityCenterScreen(
                                state = state,
                                onOpenFaceEnrollOrVerify = { enroll ->
                                    currentScreen = if (enroll) AppScreen.FACE_ENROLL else AppScreen.FACE_VERIFY
                                },
                                onRemoveBiometric = viewModel::removeBiometricEnrollment,
                                onUpdateSettings = viewModel::updateSecuritySettings,
                                onChangePassword = viewModel::changePassword,
                                onRegenerateRecoveryKey = viewModel::regenerateRecoveryKey,
                                onRevokeOtherSessions = viewModel::revokeOtherSessions,
                                onRemoveTrustedDevice = viewModel::removeTrustedDevice,
                                onMarkNotificationsRead = viewModel::markNotificationsRead,
                            )

                            AppScreen.PROFILE_PRIVACY -> ProfilePrivacyScreen(
                                state = state,
                                onUpdateProfile = viewModel::updateProfile,
                                onExportAllData = viewModel::exportAllUserData,
                                onDeleteAccount = { viewModel.deleteAccount { currentScreen = AppScreen.HOME } },
                                onLogout = { viewModel.logout { currentScreen = AppScreen.HOME } },
                            )

                            else -> DashboardScreen(
                                state = state,
                                onOpenVault = { currentScreen = AppScreen.VAULT },
                                onOpenFaceVerify = { currentScreen = AppScreen.FACE_VERIFY },
                                onLockVault = viewModel::lockVaultNow,
                                onOpenSecurityCenter = { currentScreen = AppScreen.SECURITY_CENTER },
                                onSaveStudentRecord = viewModel::saveStudentRecord,
                                onSaveTeacherRecord = viewModel::saveTeacherRecord,
                                onSaveEmployeeRecord = viewModel::saveEmployeeRecord,
                                onAdminStatusChange = viewModel::adminSetAccountStatus,
                                onAdminRoleChange = viewModel::adminSetUserRole,
                                onAdminEmergencyAudit = viewModel::adminRequestEmergencyAudit,
                            )
                        }
                    }
                }
            }
        }
    }

    // One-time Recovery Key Display Modal
    if (state.pendingRecoveryKey != null) {
        val recKey = state.pendingRecoveryKey!!
        AlertDialog(
            onDismissRequest = { viewModel.dismissRecoveryKey() },
            containerColor = DeepNavySurface,
            title = { Text("Save Your Offline Recovery Key", color = GoldAccent) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Store this key safely offline. It is the only way to recover your encrypted vault if you forget your password.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                    )
                    Surface(
                        color = ObsidianBlack,
                        shape = MaterialTheme.shapes.small,
                    ) {
                        Text(
                            text = recKey,
                            style = MaterialTheme.typography.titleMedium,
                            color = ElectricCyan,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    clipboard.setText(AnnotatedString(recKey))
                    viewModel.dismissRecoveryKey()
                }) { Text("Copy & Confirm") }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissRecoveryKey() }) { Text("I Saved It") }
            },
        )
    }
}
