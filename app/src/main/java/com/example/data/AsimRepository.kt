package com.example.data

import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import com.example.security.CryptoVaultManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class DecryptedVaultRecord(
    val entity: VaultRecordEntity,
    val decryptedContent: String,
)

data class RegistrationResult(
    val user: UserAccountEntity,
    val recoveryKey: String,
)

class AsimRepository(
    private val context: Context,
    private val dao: VaultDao,
    private val prefs: SessionPreferences,
) {
    val activeUserIdFlow: Flow<String?> = prefs.activeUserId
    val vaultUnlockedUntilFlow: Flow<Long> = prefs.vaultUnlockedUntilMs

    private val encryptedVaultRoot: File
        get() = File(context.filesDir, "vault_encrypted").apply { if (!exists()) mkdirs() }

    private fun currentDeviceName(): String {
        val manu = Build.MANUFACTURER.orEmpty().replaceFirstChar { it.uppercase() }
        val model = Build.MODEL.orEmpty()
        return "$manu $model".trim().ifBlank { "Android Device" }
    }

    // --- Authentication & Account Lifecycle ---

    suspend fun registerAccount(
        fullName: String,
        email: String,
        mobileNumber: String,
        category: AccountCategory,
        organizationName: String,
        city: String,
        avatarUri: String?,
        password: String,
    ): Result<RegistrationResult> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanEmail = email.trim().lowercase()
            require(fullName.trim().length >= 2) { "Full name must be at least 2 characters." }
            require(cleanEmail.contains("@") && cleanEmail.contains(".")) { "Enter a valid email address." }
            require(mobileNumber.trim().length >= 7) { "Enter a valid mobile number." }
            require(password.length >= 8) { "Password must be at least 8 characters." }

            if (dao.getAccountByEmail(cleanEmail) != null) {
                error("An account with this email already exists.")
            }

            val salt = CryptoVaultManager.generateSaltBase64()
            val passwordHash = CryptoVaultManager.hashSecret(password, salt)
            val recoveryKey = CryptoVaultManager.generateRecoveryKey()
            val recoverySalt = CryptoVaultManager.generateSaltBase64()
            val recoveryHash = CryptoVaultManager.hashSecret(recoveryKey, recoverySalt)

            val initialStatus = if (category in listOf(
                    AccountCategory.SCHOOL_ADMIN,
                    AccountCategory.COLLEGE_ADMIN,
                    AccountCategory.UNIVERSITY_ADMIN,
                )
            ) {
                AccountStatus.ACTIVE.name
            } else {
                AccountStatus.ACTIVE.name
            }

            val account = UserAccountEntity(
                fullName = fullName.trim(),
                email = cleanEmail,
                mobileNumber = mobileNumber.trim(),
                category = category.name,
                organizationName = organizationName.trim().ifBlank { "Independent" },
                city = city.trim().ifBlank { "Unspecified" },
                avatarUri = avatarUri,
                passwordHash = passwordHash,
                passwordSalt = salt,
                recoveryKeyHash = recoveryHash,
                recoveryKeySalt = recoverySalt,
                status = initialStatus,
            )
            dao.insertAccount(account)

            // Initialize isolated security settings
            dao.upsertSecuritySettings(SecuritySettingsEntity(userId = account.id))

            // Initialize role-specific record if applicable
            when (category) {
                AccountCategory.STUDENT -> dao.upsertStudentRecord(
                    StudentRecordEntity(
                        userId = account.id,
                        institutionName = account.organizationName,
                        studentCode = "STU-${account.id.take(6).uppercase()}",
                        program = "Computer & Information Security",
                        semester = "Current Term",
                        gpa = "Pending Entry",
                        enrollmentStatus = "Active",
                    )
                )
                AccountCategory.TEACHER -> dao.upsertTeacherRecord(
                    TeacherRecordEntity(
                        userId = account.id,
                        institutionName = account.organizationName,
                        facultyCode = "FAC-${account.id.take(6).uppercase()}",
                        department = "Faculty Department",
                        academicTitle = "Lecturer / Educator",
                        specialization = "Curriculum & Research",
                    )
                )
                AccountCategory.EMPLOYEE -> dao.upsertEmployeeRecord(
                    EmployeeRecordEntity(
                        userId = account.id,
                        organizationName = account.organizationName,
                        employeeCode = "EMP-${account.id.take(6).uppercase()}",
                        jobTitle = "Staff Member",
                        department = "Operations",
                        clearanceLevel = "Standard Vault",
                    )
                )
                AccountCategory.ORGANIZATION,
                AccountCategory.SCHOOL_ADMIN,
                AccountCategory.COLLEGE_ADMIN,
                AccountCategory.UNIVERSITY_ADMIN -> dao.upsertOrganization(
                    OrganizationEntity(
                        name = account.organizationName,
                        type = category.label,
                        city = account.city,
                        adminUserId = account.id,
                    )
                )
                else -> Unit
            }

            // Default private folders
            listOf(
                VaultFolderEntity(ownerId = account.id, name = "Identity & Personal", category = VaultCategory.PERSONAL.name, isLocked = true),
                VaultFolderEntity(ownerId = account.id, name = "Academic & Certificates", category = VaultCategory.EDUCATION.name, isLocked = false),
                VaultFolderEntity(ownerId = account.id, name = "Work & Organization", category = VaultCategory.PROFESSIONAL.name, isLocked = false),
            ).forEach { dao.insertFolder(it) }

            // Consent, device, session, notification, and audit log
            dao.insertConsentRecord(ConsentRecordEntity(userId = account.id, consentType = "PRIVACY_POLICY_AND_VAULT_ENCRYPTION", granted = true))
            val session = createSessionAndDevice(account.id)
            prefs.saveSession(account.id, session.id)
            prefs.setVaultUnlockedUntil(System.currentTimeMillis() + 5 * 60_000L)

            logSecurityEvent(account.id, "ACCOUNT_CREATED", "INFO", "Encrypted vault initialized for ${category.label}.")
            logAudit(account.id, account.id, "REGISTER_ACCOUNT", "Account registered under ${category.label}.")
            dao.insertNotification(
                AppNotificationEntity(
                    userId = account.id,
                    title = "ASIM SECRET Vault Initialized",
                    message = "Your AES-256-GCM vault is active. Store your recovery key in a safe offline location.",
                    category = "SECURITY",
                )
            )
            RegistrationResult(account, recoveryKey)
        }
    }

    suspend fun login(email: String, password: String): Result<UserAccountEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanEmail = email.trim().lowercase()
            val account = dao.getAccountByEmail(cleanEmail)
                ?: error("Invalid email or password.")

            if (account.status == AccountStatus.SUSPENDED.name) {
                logSecurityEvent(account.id, "LOGIN_BLOCKED", "HIGH", "Login attempted on suspended account.")
                error("This account is suspended. Contact a Super Administrator.")
            }

            val valid = CryptoVaultManager.verifySecret(password, account.passwordSalt, account.passwordHash)
            if (!valid) {
                logSecurityEvent(account.id, "LOGIN_FAILED", "WARN", "Incorrect password entered.")
                error("Invalid email or password.")
            }

            val session = createSessionAndDevice(account.id)
            prefs.saveSession(account.id, session.id)
            prefs.setVaultUnlockedUntil(System.currentTimeMillis() + 5 * 60_000L)
            logSecurityEvent(account.id, "LOGIN_SUCCESS", "INFO", "Signed in from ${currentDeviceName()}.")
            account
        }
    }

    suspend fun quickSignInWithHardwareBiometric(email: String): Result<UserAccountEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanEmail = email.trim().lowercase()
            val account = dao.getAccountByEmail(cleanEmail)
                ?: error("No registered account found for $cleanEmail.")
            if (account.status == AccountStatus.SUSPENDED.name) {
                error("This account is suspended.")
            }
            val settings = dao.getSecuritySettings(account.id)
            require(settings?.passkeyEnabled == true) {
                "Hardware passkey unlock is disabled for this account."
            }
            val session = createSessionAndDevice(account.id)
            prefs.saveSession(account.id, session.id)
            prefs.setVaultUnlockedUntil(System.currentTimeMillis() + 5 * 60_000L)
            logSecurityEvent(account.id, "PASSKEY_LOGIN", "INFO", "Authenticated using Android Biometric Passkey.")
            account
        }
    }

    suspend fun recoverAccount(email: String, recoveryKey: String, newPassword: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanEmail = email.trim().lowercase()
            val account = dao.getAccountByEmail(cleanEmail) ?: error("No account found for that email.")
            require(newPassword.length >= 8) { "New password must be at least 8 characters." }
            val normalizedKey = recoveryKey.trim().uppercase()
            val valid = CryptoVaultManager.verifySecret(normalizedKey, account.recoveryKeySalt, account.recoveryKeyHash)
            if (!valid) {
                logSecurityEvent(account.id, "RECOVERY_FAILED", "HIGH", "Invalid recovery key submitted.")
                error("Recovery key did not match.")
            }
            val newSalt = CryptoVaultManager.generateSaltBase64()
            val newHash = CryptoVaultManager.hashSecret(newPassword, newSalt)
            dao.updateAccount(
                account.copy(
                    passwordHash = newHash,
                    passwordSalt = newSalt,
                    updatedAt = System.currentTimeMillis(),
                )
            )
            dao.deactivateAllSessions(account.id)
            logSecurityEvent(account.id, "PASSWORD_RECOVERED", "INFO", "Password reset via recovery key; prior sessions revoked.")
            logAudit(account.id, account.id, "ACCOUNT_RECOVERY", "Password reset using recovery key.")
        }
    }

    suspend fun logout(userId: String) = withContext(Dispatchers.IO) {
        dao.deactivateAllSessions(userId)
        logSecurityEvent(userId, "LOGOUT", "INFO", "User signed out and locked vault.")
        prefs.clearSession()
    }

    suspend fun lockVaultNow() {
        prefs.setVaultUnlockedUntil(0L)
    }

    suspend fun unlockVaultForDuration(userId: String, minutes: Int = 5) {
        val until = System.currentTimeMillis() + minutes * 60_000L
        prefs.setVaultUnlockedUntil(until)
        logSecurityEvent(userId, "VAULT_UNLOCKED", "INFO", "Protected vault unlocked after verification.")
    }

    // --- Observations ---

    fun observeAccount(userId: String): Flow<UserAccountEntity?> = dao.observeAccount(userId)
    fun observeAllAccountMetadata(): Flow<List<UserAccountEntity>> = dao.observeAllAccountMetadata()
    fun observeOrganizationMembers(orgName: String): Flow<List<UserAccountEntity>> = dao.observeOrganizationMembers(orgName)
    fun observeOrganizations(): Flow<List<OrganizationEntity>> = dao.observeOrganizations()
    fun observeStudentRecord(userId: String): Flow<StudentRecordEntity?> = dao.observeStudentRecord(userId)
    fun observeTeacherRecord(userId: String): Flow<TeacherRecordEntity?> = dao.observeTeacherRecord(userId)
    fun observeEmployeeRecord(userId: String): Flow<EmployeeRecordEntity?> = dao.observeEmployeeRecord(userId)
    fun observeFolders(userId: String): Flow<List<VaultFolderEntity>> = dao.observeFolders(userId)
    fun observeRecords(userId: String): Flow<List<VaultRecordEntity>> = dao.observeRecords(userId)
    fun observeDocuments(userId: String): Flow<List<VaultDocumentEntity>> = dao.observeDocuments(userId)
    fun observeUserStorageBytes(userId: String): Flow<Long> = dao.observeUserStorageBytes(userId)
    fun observeTotalPlatformStorageBytes(): Flow<Long> = dao.observeTotalPlatformStorageBytes()
    fun observeSecuritySettings(userId: String): Flow<SecuritySettingsEntity?> = dao.observeSecuritySettings(userId)
    fun observeBiometricEnrollment(userId: String): Flow<BiometricEnrollmentEntity?> = dao.observeBiometricEnrollment(userId)
    fun observeTrustedDevices(userId: String): Flow<List<TrustedDeviceEntity>> = dao.observeTrustedDevices(userId)
    fun observeSessions(userId: String): Flow<List<UserSessionEntity>> = dao.observeSessions(userId)
    fun observeSecurityEvents(userId: String): Flow<List<SecurityEventEntity>> = dao.observeSecurityEvents(userId)
    fun observeAllPlatformSecurityEvents(): Flow<List<SecurityEventEntity>> = dao.observeAllPlatformSecurityEvents()
    fun observeAuditLogsForUser(userId: String): Flow<List<AuditLogEntity>> = dao.observeAuditLogsForUser(userId)
    fun observeAllAuditLogs(): Flow<List<AuditLogEntity>> = dao.observeAllAuditLogs()
    fun observeNotifications(userId: String): Flow<List<AppNotificationEntity>> = dao.observeNotifications(userId)
    fun observeConsentRecords(userId: String): Flow<List<ConsentRecordEntity>> = dao.observeConsentRecords(userId)

    // --- Profile & Role Records ---

    suspend fun updateProfile(
        userId: String,
        fullName: String,
        mobileNumber: String,
        organizationName: String,
        city: String,
        avatarUri: String?,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val existing = dao.getAccountById(userId) ?: error("Profile not found.")
            require(fullName.trim().length >= 2) { "Full name is too short." }
            dao.updateAccount(
                existing.copy(
                    fullName = fullName.trim(),
                    mobileNumber = mobileNumber.trim(),
                    organizationName = organizationName.trim().ifBlank { "Independent" },
                    city = city.trim().ifBlank { "Unspecified" },
                    avatarUri = avatarUri,
                    updatedAt = System.currentTimeMillis(),
                )
            )
            logAudit(userId, userId, "PROFILE_UPDATED", "Updated personal profile metadata.")
        }
    }

    suspend fun saveStudentRecord(record: StudentRecordEntity) = withContext(Dispatchers.IO) {
        dao.upsertStudentRecord(record.copy(updatedAt = System.currentTimeMillis()))
        logAudit(record.userId, record.userId, "STUDENT_RECORD_UPDATED", "Updated student academic record.")
    }

    suspend fun saveTeacherRecord(record: TeacherRecordEntity) = withContext(Dispatchers.IO) {
        dao.upsertTeacherRecord(record.copy(updatedAt = System.currentTimeMillis()))
        logAudit(record.userId, record.userId, "TEACHER_RECORD_UPDATED", "Updated faculty profile.")
    }

    suspend fun saveEmployeeRecord(record: EmployeeRecordEntity) = withContext(Dispatchers.IO) {
        dao.upsertEmployeeRecord(record.copy(updatedAt = System.currentTimeMillis()))
        logAudit(record.userId, record.userId, "EMPLOYEE_RECORD_UPDATED", "Updated employee profile.")
    }

    // --- Vault Folders & Encrypted Records ---

    suspend fun createFolder(ownerId: String, name: String, category: VaultCategory, locked: Boolean): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(name.trim().isNotBlank()) { "Folder name cannot be empty." }
                dao.insertFolder(
                    VaultFolderEntity(
                        ownerId = ownerId,
                        name = name.trim(),
                        category = category.name,
                        isLocked = locked,
                    )
                )
                logAudit(ownerId, ownerId, "FOLDER_CREATED", "Created folder '${name.trim()}'.")
            }
        }

    suspend fun toggleFolderLock(ownerId: String, folder: VaultFolderEntity) = withContext(Dispatchers.IO) {
        if (folder.ownerId != ownerId) return@withContext
        val updated = folder.copy(isLocked = !folder.isLocked)
        dao.updateFolder(updated)
        logSecurityEvent(
            ownerId,
            if (updated.isLocked) "FOLDER_LOCKED" else "FOLDER_UNLOCKED",
            "INFO",
            "Folder '${folder.name}' lock state changed."
        )
    }

    suspend fun deleteFolder(ownerId: String, folderId: String) = withContext(Dispatchers.IO) {
        dao.deleteFolder(folderId, ownerId)
        logAudit(ownerId, ownerId, "FOLDER_DELETED", "Removed private folder.")
    }

    suspend fun saveEncryptedRecord(
        ownerId: String,
        recordId: String?,
        folderId: String?,
        category: VaultCategory,
        title: String,
        plainContent: String,
        isSensitive: Boolean,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            require(title.trim().isNotBlank()) { "Record title is required." }
            require(plainContent.trim().isNotBlank()) { "Record content cannot be empty." }
            val encrypted = CryptoVaultManager.encryptString(plainContent.trim())
            val now = System.currentTimeMillis()
            val entity = VaultRecordEntity(
                id = recordId ?: UUID.randomUUID().toString(),
                ownerId = ownerId,
                folderId = folderId,
                category = category.name,
                title = title.trim(),
                encryptedPayload = encrypted,
                isSensitive = isSensitive,
                createdAt = now,
                updatedAt = now,
            )
            dao.insertRecord(entity)
            logAudit(ownerId, ownerId, if (recordId == null) "RECORD_ADDED" else "RECORD_UPDATED", "Encrypted '${title.trim()}' (${category.label}).")
        }
    }

    suspend fun deleteRecord(ownerId: String, recordId: String) = withContext(Dispatchers.IO) {
        dao.deleteRecord(recordId, ownerId)
        logAudit(ownerId, ownerId, "RECORD_DELETED", "Deleted encrypted vault record.")
    }

    fun decryptRecord(record: VaultRecordEntity): String {
        return CryptoVaultManager.decryptString(record.encryptedPayload)
    }

    // --- Encrypted Document Manager ---

    suspend fun importAndEncryptDocument(
        ownerId: String,
        uri: Uri,
        folderId: String?,
        category: VaultCategory,
        isSensitive: Boolean,
    ): Result<VaultDocumentEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val mimeType = resolver.getType(uri) ?: "application/octet-stream"
            var displayName = "document_${System.currentTimeMillis()}"
            resolver.query(uri, null, null, null, null)?.use { cursor ->
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (nameIndex >= 0 && cursor.moveToFirst()) {
                    displayName = cursor.getString(nameIndex) ?: displayName
                }
            }

            val rawBytes = resolver.openInputStream(uri)?.use { it.readBytes() }
                ?: error("Unable to read selected file.")
            require(rawBytes.isNotEmpty()) { "Selected file is empty." }
            require(rawBytes.size <= 25 * 1024 * 1024) { "File exceeds 25 MB per-document encryption limit." }

            val checksum = CryptoVaultManager.sha256Hex(rawBytes)
            val encryptedBytes = CryptoVaultManager.encryptBytes(rawBytes)

            val docId = UUID.randomUUID().toString()
            val userDir = File(encryptedVaultRoot, ownerId).apply { if (!exists()) mkdirs() }
            val destFile = File(userDir, "$docId.enc")
            destFile.writeBytes(encryptedBytes)

            val entity = VaultDocumentEntity(
                id = docId,
                ownerId = ownerId,
                folderId = folderId,
                displayName = displayName,
                category = category.name,
                mimeType = mimeType,
                sizeBytes = rawBytes.size.toLong(),
                encryptedFilePath = destFile.absolutePath,
                sha256Checksum = checksum,
                isSensitive = isSensitive,
            )
            dao.insertDocument(entity)
            logAudit(ownerId, ownerId, "DOCUMENT_ENCRYPTED", "Encrypted and stored '$displayName'.")
            entity
        }
    }

    suspend fun exportDecryptedDocument(ownerId: String, doc: VaultDocumentEntity, targetUri: Uri): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(doc.ownerId == ownerId) { "Unauthorized document access." }
                val encFile = File(doc.encryptedFilePath)
                require(encFile.exists()) { "Encrypted file missing on disk." }
                val plainBytes = CryptoVaultManager.decryptBytes(encFile.readBytes())
                val verifiedChecksum = CryptoVaultManager.sha256Hex(plainBytes)
                require(verifiedChecksum == doc.sha256Checksum) { "Integrity check failed for '${doc.displayName}'." }
                context.contentResolver.openOutputStream(targetUri)?.use { out ->
                    out.write(plainBytes)
                } ?: error("Cannot write to export destination.")
                logAudit(ownerId, ownerId, "DOCUMENT_EXPORTED", "Decrypted and exported '${doc.displayName}'.")
            }
        }

    suspend fun renameDocument(ownerId: String, doc: VaultDocumentEntity, newName: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(doc.ownerId == ownerId) { "Unauthorized." }
                require(newName.trim().isNotBlank()) { "Filename cannot be empty." }
                dao.updateDocument(doc.copy(displayName = newName.trim(), updatedAt = System.currentTimeMillis()))
                logAudit(ownerId, ownerId, "DOCUMENT_RENAMED", "Renamed document to '${newName.trim()}'.")
            }
        }

    suspend fun toggleDocumentSensitivity(ownerId: String, doc: VaultDocumentEntity) = withContext(Dispatchers.IO) {
        if (doc.ownerId != ownerId) return@withContext
        dao.updateDocument(doc.copy(isSensitive = !doc.isSensitive, updatedAt = System.currentTimeMillis()))
    }

    suspend fun deleteDocument(ownerId: String, doc: VaultDocumentEntity) = withContext(Dispatchers.IO) {
        if (doc.ownerId != ownerId) return@withContext
        File(doc.encryptedFilePath).delete()
        dao.deleteDocument(doc.id, ownerId)
        logAudit(ownerId, ownerId, "DOCUMENT_DELETED", "Permanently wiped encrypted file '${doc.displayName}'.")
    }

    // --- Biometric Face Verification & Security Center ---

    suspend fun enrollFaceIdentity(
        userId: String,
        faceSignature: String,
        consentGranted: Boolean,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            require(consentGranted) { "Explicit informed biometric consent is required." }
            require(faceSignature.isNotBlank()) { "Valid live face liveness signature is required." }
            val salt = CryptoVaultManager.generateSaltBase64()
            val hash = CryptoVaultManager.hashSecret(faceSignature, salt)
            val encryptedHash = CryptoVaultManager.encryptString(hash)
            val now = System.currentTimeMillis()

            dao.upsertBiometricEnrollment(
                BiometricEnrollmentEntity(
                    userId = userId,
                    encryptedSignatureHash = encryptedHash,
                    signatureSalt = salt,
                    consentGranted = true,
                    consentTimestamp = now,
                    enrolledAt = now,
                    failedAttempts = 0,
                    lockoutUntilMs = 0L,
                    lastVerifiedAt = now,
                )
            )
            val currentSettings = dao.getSecuritySettings(userId) ?: SecuritySettingsEntity(userId = userId)
            dao.upsertSecuritySettings(currentSettings.copy(faceLockEnabled = true, updatedAt = now))
            dao.insertConsentRecord(ConsentRecordEntity(userId = userId, consentType = "BIOMETRIC_FACE_ENROLLMENT", granted = true))
            logSecurityEvent(userId, "BIOMETRIC_ENROLLED", "INFO", "Encrypted face signature enrolled with explicit consent.")
            logAudit(userId, userId, "BIOMETRIC_ENROLLED", "Face biometric template enrolled in isolated store.")
        }
    }

    suspend fun recordFaceVerificationAttempt(
        userId: String,
        livenessPassed: Boolean,
        hardwareOrPassphraseConfirmed: Boolean,
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        runCatching {
            val enrollment = dao.getBiometricEnrollment(userId)
            val now = System.currentTimeMillis()
            if (enrollment != null && enrollment.lockoutUntilMs > now) {
                val secs = ((enrollment.lockoutUntilMs - now) / 1000L).coerceAtLeast(1L)
                error("Rate limit active due to failed attempts. Retry in ${secs}s or use Recovery Key.")
            }

            if (livenessPassed && hardwareOrPassphraseConfirmed) {
                if (enrollment != null) {
                    dao.upsertBiometricEnrollment(
                        enrollment.copy(failedAttempts = 0, lockoutUntilMs = 0L, lastVerifiedAt = now)
                    )
                }
                unlockVaultForDuration(userId, 5)
                logSecurityEvent(userId, "BIOMETRIC_VERIFIED", "INFO", "Face liveness & identity verification succeeded.")
                true
            } else {
                val nextFails = (enrollment?.failedAttempts ?: 0) + 1
                val lockout = if (nextFails >= 3) now + 30_000L else 0L
                if (enrollment != null) {
                    dao.upsertBiometricEnrollment(
                        enrollment.copy(failedAttempts = nextFails, lockoutUntilMs = lockout)
                    )
                }
                logSecurityEvent(
                    userId,
                    "BIOMETRIC_FAILED",
                    if (nextFails >= 3) "HIGH" else "WARN",
                    "Face identity verification failed (attempt $nextFails)."
                )
                false
            }
        }
    }

    suspend fun removeBiometricEnrollment(userId: String) = withContext(Dispatchers.IO) {
        dao.deleteBiometricEnrollment(userId)
        val settings = dao.getSecuritySettings(userId) ?: SecuritySettingsEntity(userId = userId)
        dao.upsertSecuritySettings(settings.copy(faceLockEnabled = false, updatedAt = System.currentTimeMillis()))
        dao.insertConsentRecord(ConsentRecordEntity(userId = userId, consentType = "BIOMETRIC_FACE_ENROLLMENT", granted = false))
        logSecurityEvent(userId, "BIOMETRIC_REMOVED", "INFO", "Biometric enrollment erased by owner.")
        logAudit(userId, userId, "BIOMETRIC_REMOVED", "Deleted isolated biometric enrollment data.")
    }

    suspend fun verifyVaultPassphrase(userId: String, password: String): Boolean = withContext(Dispatchers.IO) {
        val account = dao.getAccountById(userId) ?: return@withContext false
        CryptoVaultManager.verifySecret(password, account.passwordSalt, account.passwordHash)
    }

    suspend fun changePassword(userId: String, currentPassword: String, newPassword: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val account = dao.getAccountById(userId) ?: error("Account not found.")
                require(CryptoVaultManager.verifySecret(currentPassword, account.passwordSalt, account.passwordHash)) {
                    "Current password is incorrect."
                }
                require(newPassword.length >= 8) { "New password must be at least 8 characters." }
                val newSalt = CryptoVaultManager.generateSaltBase64()
                val newHash = CryptoVaultManager.hashSecret(newPassword, newSalt)
                dao.updateAccount(account.copy(passwordHash = newHash, passwordSalt = newSalt, updatedAt = System.currentTimeMillis()))
                logSecurityEvent(userId, "PASSWORD_CHANGED", "INFO", "Account password updated.")
                logAudit(userId, userId, "PASSWORD_CHANGED", "User updated vault password.")
            }
        }

    suspend fun regenerateRecoveryKey(userId: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val account = dao.getAccountById(userId) ?: error("Account not found.")
            val newKey = CryptoVaultManager.generateRecoveryKey()
            val newSalt = CryptoVaultManager.generateSaltBase64()
            val newHash = CryptoVaultManager.hashSecret(newKey, newSalt)
            dao.updateAccount(account.copy(recoveryKeyHash = newHash, recoveryKeySalt = newSalt, updatedAt = System.currentTimeMillis()))
            logSecurityEvent(userId, "RECOVERY_KEY_ROTATED", "INFO", "New recovery key generated.")
            newKey
        }
    }

    suspend fun updateSecuritySettings(settings: SecuritySettingsEntity) = withContext(Dispatchers.IO) {
        dao.upsertSecuritySettings(settings.copy(updatedAt = System.currentTimeMillis()))
        logSecurityEvent(settings.userId, "SECURITY_POLICY_UPDATED", "INFO", "Security preferences updated.")
    }

    suspend fun revokeOtherSessions(userId: String, currentSessionId: String) = withContext(Dispatchers.IO) {
        dao.revokeOtherSessions(userId, currentSessionId)
        logSecurityEvent(userId, "SESSIONS_REVOKED", "INFO", "Signed out all other active sessions.")
    }

    suspend fun removeTrustedDevice(userId: String, deviceId: String) = withContext(Dispatchers.IO) {
        dao.removeTrustedDevice(deviceId, userId)
        logSecurityEvent(userId, "DEVICE_REMOVED", "INFO", "Removed trusted device.")
    }

    suspend fun markAllNotificationsRead(userId: String) = withContext(Dispatchers.IO) {
        dao.markAllNotificationsRead(userId)
    }

    // --- Super Admin Governance (Strict Privacy Separation) ---

    suspend fun adminUpdateAccountStatus(adminId: String, targetUserId: String, newStatus: AccountStatus): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val admin = dao.getAccountById(adminId) ?: error("Admin account not found.")
                require(admin.category == AccountCategory.SUPER_ADMIN.name) { "Super Administrator privileges required." }
                val target = dao.getAccountById(targetUserId) ?: error("Target account not found.")
                dao.updateAccount(target.copy(status = newStatus.name, updatedAt = System.currentTimeMillis()))
                logAudit(adminId, targetUserId, "ADMIN_STATUS_${newStatus.name}", "Admin changed status of ${target.email} to ${newStatus.label}.")
                dao.insertNotification(
                    AppNotificationEntity(
                        userId = targetUserId,
                        title = "Account Status Updated",
                        message = "Your account status was updated to ${newStatus.label} by platform administration.",
                        category = "ADMIN",
                    )
                )
            }
        }

    suspend fun adminUpdateUserRole(adminId: String, targetUserId: String, newRole: AccountCategory): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val admin = dao.getAccountById(adminId) ?: error("Admin account not found.")
                require(admin.category == AccountCategory.SUPER_ADMIN.name) { "Super Administrator privileges required." }
                val target = dao.getAccountById(targetUserId) ?: error("Target account not found.")
                dao.updateAccount(target.copy(category = newRole.name, updatedAt = System.currentTimeMillis()))
                logAudit(adminId, targetUserId, "ADMIN_ROLE_CHANGE", "Changed ${target.email} role to ${newRole.label}.")
            }
        }

    suspend fun adminLogEmergencyAccessRequest(adminId: String, targetUserId: String, legalJustification: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val admin = dao.getAccountById(adminId) ?: error("Admin account not found.")
                require(admin.category == AccountCategory.SUPER_ADMIN.name) { "Super Administrator privileges required." }
                require(legalJustification.trim().length >= 12) { "Provide explicit legal/operational justification (min 12 chars)." }
                logAudit(adminId, targetUserId, "EMERGENCY_ACCESS_REQUESTED", "Justification: ${legalJustification.trim()}")
                logSecurityEvent(targetUserId, "ADMIN_EMERGENCY_NOTICE", "HIGH", "Emergency access request logged by Super Admin: ${legalJustification.trim()}")
                dao.insertNotification(
                    AppNotificationEntity(
                        userId = targetUserId,
                        title = "Emergency Governance Audit Notice",
                        message = "A Super Administrator logged an emergency access authorization request. Private vault keys remain owner-bound.",
                        category = "SECURITY",
                    )
                )
            }
        }

    // --- Privacy Export & Account Deletion ---

    suspend fun exportUserDataJson(userId: String, includeDecryptedRecords: Boolean, targetUri: Uri): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val account = dao.getAccountById(userId) ?: error("Account not found.")
                val records = dao.getRecordsOnce(userId)
                val docs = dao.getDocumentsOnce(userId)
                val root = JSONObject().apply {
                    put("platform", "ASIM SECRET")
                    put("exportedAt", System.currentTimeMillis())
                    put("profile", JSONObject().apply {
                        put("id", account.id)
                        put("fullName", account.fullName)
                        put("email", account.email)
                        put("mobileNumber", account.mobileNumber)
                        put("category", account.category)
                        put("organizationName", account.organizationName)
                        put("city", account.city)
                    })
                    put("records", JSONArray().apply {
                        records.forEach { rec ->
                            put(JSONObject().apply {
                                put("id", rec.id)
                                put("title", rec.title)
                                put("category", rec.category)
                                put("sensitive", rec.isSensitive)
                                put("content", if (includeDecryptedRecords) decryptRecord(rec) else "[LOCKED - UNLOCK VAULT TO EXPORT PLAINTEXT]")
                            })
                        }
                    })
                    put("documents", JSONArray().apply {
                        docs.forEach { doc ->
                            put(JSONObject().apply {
                                put("id", doc.id)
                                put("displayName", doc.displayName)
                                put("mimeType", doc.mimeType)
                                put("sizeBytes", doc.sizeBytes)
                                put("sha256", doc.sha256Checksum)
                            })
                        }
                    })
                }
                context.contentResolver.openOutputStream(targetUri)?.use { out ->
                    out.write(root.toString(2).toByteArray(Charsets.UTF_8))
                } ?: error("Unable to write export file.")
                logAudit(userId, userId, "PRIVACY_DATA_EXPORT", "Exported personal data archive.")
            }
        }

    suspend fun deleteAccountAndWipeVault(userId: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val userDir = File(encryptedVaultRoot, userId)
            if (userDir.exists()) userDir.deleteRecursively()
            dao.deleteAccount(userId)
            prefs.clearSession()
        }
    }

    // --- Internal Helpers ---

    private suspend fun createSessionAndDevice(userId: String): UserSessionEntity {
        val deviceName = currentDeviceName()
        val osVersion = "Android ${Build.VERSION.RELEASE ?: "14+"}"
        dao.upsertTrustedDevice(
            TrustedDeviceEntity(
                userId = userId,
                deviceName = deviceName,
                osVersion = osVersion,
                isCurrentDevice = true,
            )
        )
        val session = UserSessionEntity(
            userId = userId,
            deviceName = deviceName,
            isActive = true,
        )
        dao.insertSession(session)
        return session
    }

    private suspend fun logSecurityEvent(userId: String, type: String, severity: String, description: String) {
        dao.insertSecurityEvent(
            SecurityEventEntity(
                userId = userId,
                eventType = type,
                severity = severity,
                description = description,
            )
        )
    }

    private suspend fun logAudit(actorId: String, targetUserId: String, action: String, details: String) {
        dao.insertAuditLog(
            AuditLogEntity(
                actorId = actorId,
                targetUserId = targetUserId,
                action = action,
                details = details,
            )
        )
    }
}
