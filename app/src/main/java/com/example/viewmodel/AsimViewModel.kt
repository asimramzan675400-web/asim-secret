package com.example.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.*
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

data class AsimUiState(
    val activeUser: UserAccountEntity? = null,
    val isVaultUnlocked: Boolean = false,
    val vaultUnlockRemainingSeconds: Long = 0L,
    val studentRecord: StudentRecordEntity? = null,
    val teacherRecord: TeacherRecordEntity? = null,
    val employeeRecord: EmployeeRecordEntity? = null,
    val folders: List<VaultFolderEntity> = emptyList(),
    val records: List<DecryptedVaultRecord> = emptyList(),
    val documents: List<VaultDocumentEntity> = emptyList(),
    val userStorageBytes: Long = 0L,
    val securitySettings: SecuritySettingsEntity? = null,
    val biometricEnrollment: BiometricEnrollmentEntity? = null,
    val trustedDevices: List<TrustedDeviceEntity> = emptyList(),
    val sessions: List<UserSessionEntity> = emptyList(),
    val securityEvents: List<SecurityEventEntity> = emptyList(),
    val auditLogs: List<AuditLogEntity> = emptyList(),
    val notifications: List<AppNotificationEntity> = emptyList(),
    val consentRecords: List<ConsentRecordEntity> = emptyList(),
    val organizationMembers: List<UserAccountEntity> = emptyList(),
    val allUsersMetadata: List<UserAccountEntity> = emptyList(),
    val totalPlatformStorageBytes: Long = 0L,
    val platformSecurityEvents: List<SecurityEventEntity> = emptyList(),
    val platformAuditLogs: List<AuditLogEntity> = emptyList(),
    val pendingRecoveryKey: String? = null,
    val statusMessage: String? = null,
    val isErrorStatus: Boolean = false,
    val isBusy: Boolean = false,
) {
    val activeCategory: AccountCategory
        get() = enumValues<AccountCategory>().firstOrNull { it.name == activeUser?.category }
            ?: AccountCategory.PERSONAL_USER

    val securityScore: Int
        get() {
            var score = 35 // Baseline PBKDF2 + AES-256-GCM vault
            if (securitySettings?.passkeyEnabled == true) score += 20
            if (securitySettings?.mfaEnabled == true) score += 20
            if (biometricEnrollment?.consentGranted == true) score += 25
            return score.coerceIn(0, 100)
        }

    val unreadNotificationCount: Int
        get() = notifications.count { !it.isRead }
}

@OptIn(ExperimentalCoroutinesApi::class)
class AsimViewModel(
    private val repository: AsimRepository,
) : ViewModel() {

    private val _transientState = MutableStateFlow(TransientUi())

    private data class TransientUi(
        val pendingRecoveryKey: String? = null,
        val statusMessage: String? = null,
        val isErrorStatus: Boolean = false,
        val isBusy: Boolean = false,
        val nowMs: Long = System.currentTimeMillis(),
    )

    init {
        viewModelScope.launch {
            while (true) {
                delay(1000L)
                _transientState.update { it.copy(nowMs = System.currentTimeMillis()) }
            }
        }
    }

    private val activeAccountFlow: Flow<UserAccountEntity?> = repository.activeUserIdFlow
        .flatMapLatest { uid ->
            if (uid.isNullOrBlank()) flowOf(null) else repository.observeAccount(uid)
        }

    private val vaultCoreFlow = combine(
        activeAccountFlow,
        repository.vaultUnlockedUntilFlow,
        _transientState,
    ) { account, unlockedUntil, transient ->
        Triple(account, unlockedUntil, transient)
    }

    private val userVaultDataFlow = activeAccountFlow.flatMapLatest { account ->
        if (account == null) {
            flowOf(UserVaultBundle())
        } else {
            val uid = account.id
            val baseA = combine(
                repository.observeFolders(uid),
                repository.observeRecords(uid),
                repository.observeDocuments(uid),
                repository.observeUserStorageBytes(uid),
            ) { folders, records, docs, bytes ->
                Quad(folders, records, docs, bytes)
            }
            val baseB = combine(
                repository.observeSecuritySettings(uid),
                repository.observeBiometricEnrollment(uid),
                repository.observeTrustedDevices(uid),
                repository.observeSessions(uid),
            ) { sec, bio, devices, sessions ->
                Quad(sec, bio, devices, sessions)
            }
            val baseC = combine(
                repository.observeSecurityEvents(uid),
                repository.observeAuditLogsForUser(uid),
                repository.observeNotifications(uid),
                repository.observeConsentRecords(uid),
            ) { events, audits, notifs, consents ->
                Quad(events, audits, notifs, consents)
            }
            val roleRecordsFlow = combine(
                repository.observeStudentRecord(uid),
                repository.observeTeacherRecord(uid),
                repository.observeEmployeeRecord(uid),
                repository.observeOrganizationMembers(account.organizationName),
            ) { stu, tea, emp, members ->
                Quad(stu, tea, emp, members)
            }
            val adminFlow = if (account.category == AccountCategory.SUPER_ADMIN.name) {
                combine(
                    repository.observeAllAccountMetadata(),
                    repository.observeTotalPlatformStorageBytes(),
                    repository.observeAllPlatformSecurityEvents(),
                    repository.observeAllAuditLogs(),
                ) { users, totalBytes, pEvents, pAudits ->
                    Quad(users, totalBytes, pEvents, pAudits)
                }
            } else {
                flowOf(Quad(emptyList(), 0L, emptyList(), emptyList()))
            }

            combine(baseA, baseB, baseC, roleRecordsFlow, adminFlow) { a, b, c, r, adm ->
                UserVaultBundle(
                    folders = a.first,
                    rawRecords = a.second,
                    documents = a.third,
                    storageBytes = a.fourth,
                    securitySettings = b.first,
                    biometricEnrollment = b.second,
                    trustedDevices = b.third,
                    sessions = b.fourth,
                    securityEvents = c.first,
                    auditLogs = c.second,
                    notifications = c.third,
                    consents = c.fourth,
                    studentRecord = r.first,
                    teacherRecord = r.second,
                    employeeRecord = r.third,
                    orgMembers = r.fourth,
                    allUsers = adm.first,
                    totalPlatformStorageBytes = adm.second,
                    platformSecurityEvents = adm.third,
                    platformAuditLogs = adm.fourth,
                )
            }
        }
    }

    val uiState: StateFlow<AsimUiState> = combine(vaultCoreFlow, userVaultDataFlow) { core, bundle ->
        val (account, unlockedUntil, transient) = core
        val remainingMs = (unlockedUntil - transient.nowMs).coerceAtLeast(0L)
        val unlocked = account != null && remainingMs > 0L
        val folderLockMap = bundle.folders.associate { it.id to it.isLocked }
        val decryptedRecords = bundle.rawRecords.map { rec ->
            val folderLocked = rec.folderId?.let { folderLockMap[it] == true } ?: false
            val canReveal = unlocked && (!folderLocked || !rec.isSensitive)
            val content = if (canReveal) {
                repository.decryptRecord(rec)
            } else {
                "Encrypted AES-256-GCM payload — verify identity to view"
            }
            DecryptedVaultRecord(rec, content)
        }

        AsimUiState(
            activeUser = account,
            isVaultUnlocked = unlocked,
            vaultUnlockRemainingSeconds = remainingMs / 1000L,
            studentRecord = bundle.studentRecord,
            teacherRecord = bundle.teacherRecord,
            employeeRecord = bundle.employeeRecord,
            folders = bundle.folders,
            records = decryptedRecords,
            documents = bundle.documents,
            userStorageBytes = bundle.storageBytes,
            securitySettings = bundle.securitySettings,
            biometricEnrollment = bundle.biometricEnrollment,
            trustedDevices = bundle.trustedDevices,
            sessions = bundle.sessions,
            securityEvents = bundle.securityEvents,
            auditLogs = bundle.auditLogs,
            notifications = bundle.notifications,
            consentRecords = bundle.consents,
            organizationMembers = bundle.orgMembers,
            allUsersMetadata = bundle.allUsers,
            totalPlatformStorageBytes = bundle.totalPlatformStorageBytes,
            platformSecurityEvents = bundle.platformSecurityEvents,
            platformAuditLogs = bundle.platformAuditLogs,
            pendingRecoveryKey = transient.pendingRecoveryKey,
            statusMessage = transient.statusMessage,
            isErrorStatus = transient.isErrorStatus,
            isBusy = transient.isBusy,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = AsimUiState(),
    )

    private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

    private data class UserVaultBundle(
        val folders: List<VaultFolderEntity> = emptyList(),
        val rawRecords: List<VaultRecordEntity> = emptyList(),
        val documents: List<VaultDocumentEntity> = emptyList(),
        val storageBytes: Long = 0L,
        val securitySettings: SecuritySettingsEntity? = null,
        val biometricEnrollment: BiometricEnrollmentEntity? = null,
        val trustedDevices: List<TrustedDeviceEntity> = emptyList(),
        val sessions: List<UserSessionEntity> = emptyList(),
        val securityEvents: List<SecurityEventEntity> = emptyList(),
        val auditLogs: List<AuditLogEntity> = emptyList(),
        val notifications: List<AppNotificationEntity> = emptyList(),
        val consents: List<ConsentRecordEntity> = emptyList(),
        val studentRecord: StudentRecordEntity? = null,
        val teacherRecord: TeacherRecordEntity? = null,
        val employeeRecord: EmployeeRecordEntity? = null,
        val orgMembers: List<UserAccountEntity> = emptyList(),
        val allUsers: List<UserAccountEntity> = emptyList(),
        val totalPlatformStorageBytes: Long = 0L,
        val platformSecurityEvents: List<SecurityEventEntity> = emptyList(),
        val platformAuditLogs: List<AuditLogEntity> = emptyList(),
    )

    fun clearStatusMessage() {
        _transientState.update { it.copy(statusMessage = null, isErrorStatus = false) }
    }

    fun dismissRecoveryKey() {
        _transientState.update { it.copy(pendingRecoveryKey = null) }
    }

    private fun setStatus(message: String, isError: Boolean = false) {
        _transientState.update { it.copy(statusMessage = message, isErrorStatus = isError, isBusy = false) }
    }

    // --- Auth Actions ---

    fun register(
        fullName: String,
        email: String,
        mobile: String,
        category: AccountCategory,
        organizationName: String,
        city: String,
        avatarUri: String?,
        password: String,
        onSuccess: () -> Unit,
    ) {
        viewModelScope.launch {
            _transientState.update { it.copy(isBusy = true) }
            val result = repository.registerAccount(
                fullName, email, mobile, category, organizationName, city, avatarUri, password
            )
            result.onSuccess { reg ->
                _transientState.update {
                    it.copy(
                        pendingRecoveryKey = reg.recoveryKey,
                        statusMessage = "Account created and vault encrypted.",
                        isErrorStatus = false,
                        isBusy = false,
                    )
                }
                onSuccess()
            }.onFailure { err ->
                setStatus(err.message ?: "Registration failed.", isError = true)
            }
        }
    }

    fun login(email: String, password: String, onSuccess: () -> Unit) {
        viewModelScope.launch {
            _transientState.update { it.copy(isBusy = true) }
            repository.login(email, password)
                .onSuccess {
                    setStatus("Welcome back to ASIM SECRET.")
                    onSuccess()
                }
                .onFailure { err ->
                    setStatus(err.message ?: "Authentication failed.", isError = true)
                }
        }
    }

    fun loginWithHardwareBiometric(email: String, onSuccess: () -> Unit) {
        viewModelScope.launch {
            _transientState.update { it.copy(isBusy = true) }
            repository.quickSignInWithHardwareBiometric(email)
                .onSuccess {
                    setStatus("Biometric passkey verified.")
                    onSuccess()
                }
                .onFailure { err ->
                    setStatus(err.message ?: "Passkey login failed.", isError = true)
                }
        }
    }

    fun recoverAccount(email: String, recoveryKey: String, newPassword: String, onSuccess: () -> Unit) {
        viewModelScope.launch {
            _transientState.update { it.copy(isBusy = true) }
            repository.recoverAccount(email, recoveryKey, newPassword)
                .onSuccess {
                    setStatus("Password updated using recovery key. Sign in now.")
                    onSuccess()
                }
                .onFailure { err ->
                    setStatus(err.message ?: "Recovery failed.", isError = true)
                }
        }
    }

    fun logout(onDone: () -> Unit) {
        val uid = uiState.value.activeUser?.id ?: return
        viewModelScope.launch {
            repository.logout(uid)
            setStatus("Vault locked and signed out.")
            onDone()
        }
    }

    fun lockVaultNow() {
        viewModelScope.launch {
            repository.lockVaultNow()
            setStatus("Protected vault locked.")
        }
    }

    // --- Vault Actions ---

    fun createFolder(name: String, category: VaultCategory, locked: Boolean) {
        val uid = uiState.value.activeUser?.id ?: return
        viewModelScope.launch {
            repository.createFolder(uid, name, category, locked)
                .onSuccess { setStatus("Private folder '$name' created.") }
                .onFailure { setStatus(it.message ?: "Failed to create folder.", isError = true) }
        }
    }

    fun toggleFolderLock(folder: VaultFolderEntity) {
        val uid = uiState.value.activeUser?.id ?: return
        viewModelScope.launch {
            repository.toggleFolderLock(uid, folder)
            setStatus(if (folder.isLocked) "Folder '${folder.name}' unlocked." else "Folder '${folder.name}' locked.")
        }
    }

    fun deleteFolder(folderId: String) {
        val uid = uiState.value.activeUser?.id ?: return
        viewModelScope.launch {
            repository.deleteFolder(uid, folderId)
            setStatus("Folder removed.")
        }
    }

    fun saveRecord(
        recordId: String?,
        folderId: String?,
        category: VaultCategory,
        title: String,
        content: String,
        isSensitive: Boolean,
    ) {
        val uid = uiState.value.activeUser?.id ?: return
        viewModelScope.launch {
            repository.saveEncryptedRecord(uid, recordId, folderId, category, title, content, isSensitive)
                .onSuccess { setStatus("Record encrypted with AES-256-GCM.") }
                .onFailure { setStatus(it.message ?: "Unable to encrypt record.", isError = true) }
        }
    }

    fun deleteRecord(recordId: String) {
        val uid = uiState.value.activeUser?.id ?: return
        viewModelScope.launch {
            repository.deleteRecord(uid, recordId)
            setStatus("Record permanently deleted.")
        }
    }

    fun importDocument(uri: Uri, folderId: String?, category: VaultCategory, isSensitive: Boolean) {
        val uid = uiState.value.activeUser?.id ?: return
        viewModelScope.launch {
            _transientState.update { it.copy(isBusy = true) }
            repository.importAndEncryptDocument(uid, uri, folderId, category, isSensitive)
                .onSuccess { doc -> setStatus("Encrypted '${doc.displayName}' in private storage.") }
                .onFailure { setStatus(it.message ?: "File encryption failed.", isError = true) }
        }
    }

    fun exportDocument(doc: VaultDocumentEntity, targetUri: Uri) {
        val uid = uiState.value.activeUser?.id ?: return
        viewModelScope.launch {
            repository.exportDecryptedDocument(uid, doc, targetUri)
                .onSuccess { setStatus("Verified SHA-256 & exported '${doc.displayName}'.") }
                .onFailure { setStatus(it.message ?: "Export failed.", isError = true) }
        }
    }

    fun renameDocument(doc: VaultDocumentEntity, newName: String) {
        val uid = uiState.value.activeUser?.id ?: return
        viewModelScope.launch {
            repository.renameDocument(uid, doc, newName)
                .onSuccess { setStatus("Document renamed.") }
                .onFailure { setStatus(it.message ?: "Rename failed.", isError = true) }
        }
    }

    fun toggleDocumentSensitivity(doc: VaultDocumentEntity) {
        val uid = uiState.value.activeUser?.id ?: return
        viewModelScope.launch {
            repository.toggleDocumentSensitivity(uid, doc)
        }
    }

    fun deleteDocument(doc: VaultDocumentEntity) {
        val uid = uiState.value.activeUser?.id ?: return
        viewModelScope.launch {
            repository.deleteDocument(uid, doc)
            setStatus("Encrypted document permanently erased.")
        }
    }

    // --- Face Verification & Biometrics ---

    fun enrollFaceIdentity(faceSignature: String, consentGranted: Boolean, onDone: () -> Unit) {
        val uid = uiState.value.activeUser?.id ?: return
        viewModelScope.launch {
            repository.enrollFaceIdentity(uid, faceSignature, consentGranted)
                .onSuccess {
                    setStatus("Biometric face template enrolled securely.")
                    onDone()
                }
                .onFailure { setStatus(it.message ?: "Enrollment failed.", isError = true) }
        }
    }

    fun completeVerificationCheck(
        livenessPassed: Boolean,
        hardwareOrPassphraseConfirmed: Boolean,
        onResult: (Boolean, String) -> Unit,
    ) {
        val uid = uiState.value.activeUser?.id ?: return
        viewModelScope.launch {
            repository.recordFaceVerificationAttempt(uid, livenessPassed, hardwareOrPassphraseConfirmed)
                .onSuccess { passed ->
                    if (passed) {
                        onResult(true, "IDENTITY VERIFIED. YOUR DATA VAULT IS UNLOCKED.")
                    } else {
                        onResult(false, "VERIFICATION FAILED. YOUR PROTECTED DATA REMAINS LOCKED.")
                    }
                }
                .onFailure { err ->
                    onResult(false, err.message ?: "VERIFICATION FAILED. YOUR PROTECTED DATA REMAINS LOCKED.")
                }
        }
    }

    suspend fun verifyPassphrase(password: String): Boolean {
        val uid = uiState.value.activeUser?.id ?: return false
        return repository.verifyVaultPassphrase(uid, password)
    }

    fun removeBiometricEnrollment() {
        val uid = uiState.value.activeUser?.id ?: return
        viewModelScope.launch {
            repository.removeBiometricEnrollment(uid)
            setStatus("Biometric enrollment removed.")
        }
    }

    // --- Security Center & Profile ---

    fun updateSecuritySettings(settings: SecuritySettingsEntity) {
        viewModelScope.launch {
            repository.updateSecuritySettings(settings)
            setStatus("Security configuration updated.")
        }
    }

    fun changePassword(currentPassword: String, newPassword: String) {
        val uid = uiState.value.activeUser?.id ?: return
        viewModelScope.launch {
            repository.changePassword(uid, currentPassword, newPassword)
                .onSuccess { setStatus("Vault password changed.") }
                .onFailure { setStatus(it.message ?: "Password change failed.", isError = true) }
        }
    }

    fun regenerateRecoveryKey() {
        val uid = uiState.value.activeUser?.id ?: return
        viewModelScope.launch {
            repository.regenerateRecoveryKey(uid)
                .onSuccess { newKey ->
                    _transientState.update {
                        it.copy(
                            pendingRecoveryKey = newKey,
                            statusMessage = "New recovery key generated.",
                            isErrorStatus = false,
                        )
                    }
                }
                .onFailure { setStatus(it.message ?: "Unable to rotate recovery key.", isError = true) }
        }
    }

    fun revokeOtherSessions() {
        val uid = uiState.value.activeUser?.id ?: return
        val currentId = uiState.value.sessions.firstOrNull { it.isActive }?.id ?: ""
        viewModelScope.launch {
            repository.revokeOtherSessions(uid, currentId)
            setStatus("Other active sessions signed out.")
        }
    }

    fun removeTrustedDevice(deviceId: String) {
        val uid = uiState.value.activeUser?.id ?: return
        viewModelScope.launch {
            repository.removeTrustedDevice(uid, deviceId)
            setStatus("Trusted device removed.")
        }
    }

    fun markNotificationsRead() {
        val uid = uiState.value.activeUser?.id ?: return
        viewModelScope.launch { repository.markAllNotificationsRead(uid) }
    }

    fun updateProfile(
        fullName: String,
        mobile: String,
        orgName: String,
        city: String,
        avatarUri: String?,
    ) {
        val uid = uiState.value.activeUser?.id ?: return
        viewModelScope.launch {
            repository.updateProfile(uid, fullName, mobile, orgName, city, avatarUri)
                .onSuccess { setStatus("Profile updated.") }
                .onFailure { setStatus(it.message ?: "Profile update failed.", isError = true) }
        }
    }

    fun saveStudentRecord(record: StudentRecordEntity) {
        viewModelScope.launch {
            repository.saveStudentRecord(record)
            setStatus("Academic profile saved.")
        }
    }

    fun saveTeacherRecord(record: TeacherRecordEntity) {
        viewModelScope.launch {
            repository.saveTeacherRecord(record)
            setStatus("Faculty profile saved.")
        }
    }

    fun saveEmployeeRecord(record: EmployeeRecordEntity) {
        viewModelScope.launch {
            repository.saveEmployeeRecord(record)
            setStatus("Employment profile saved.")
        }
    }

    fun exportAllUserData(targetUri: Uri) {
        val state = uiState.value
        val uid = state.activeUser?.id ?: return
        viewModelScope.launch {
            repository.exportUserDataJson(uid, state.isVaultUnlocked, targetUri)
                .onSuccess { setStatus("Personal data archive exported.") }
                .onFailure { setStatus(it.message ?: "Export failed.", isError = true) }
        }
    }

    fun deleteAccount(onDeleted: () -> Unit) {
        val uid = uiState.value.activeUser?.id ?: return
        viewModelScope.launch {
            repository.deleteAccountAndWipeVault(uid)
                .onSuccess {
                    setStatus("Account and encrypted files permanently erased.")
                    onDeleted()
                }
                .onFailure { setStatus(it.message ?: "Deletion failed.", isError = true) }
        }
    }

    // --- Super Admin Governance ---

    fun adminSetAccountStatus(targetUserId: String, status: AccountStatus) {
        val adminId = uiState.value.activeUser?.id ?: return
        viewModelScope.launch {
            repository.adminUpdateAccountStatus(adminId, targetUserId, status)
                .onSuccess { setStatus("Account updated to ${status.label}.") }
                .onFailure { setStatus(it.message ?: "Admin action failed.", isError = true) }
        }
    }

    fun adminSetUserRole(targetUserId: String, role: AccountCategory) {
        val adminId = uiState.value.activeUser?.id ?: return
        viewModelScope.launch {
            repository.adminUpdateUserRole(adminId, targetUserId, role)
                .onSuccess { setStatus("Role updated to ${role.label}.") }
                .onFailure { setStatus(it.message ?: "Role change failed.", isError = true) }
        }
    }

    fun adminRequestEmergencyAudit(targetUserId: String, justification: String) {
        val adminId = uiState.value.activeUser?.id ?: return
        viewModelScope.launch {
            repository.adminLogEmergencyAccessRequest(adminId, targetUserId, justification)
                .onSuccess { setStatus("Emergency audit request logged and user notified.") }
                .onFailure { setStatus(it.message ?: "Request failed.", isError = true) }
        }
    }
}
