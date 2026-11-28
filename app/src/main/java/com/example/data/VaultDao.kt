package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface VaultDao {
    // --- Accounts & Profiles ---
    @Query("SELECT * FROM profiles WHERE email = :email LIMIT 1")
    suspend fun getAccountByEmail(email: String): UserAccountEntity?

    @Query("SELECT * FROM profiles WHERE id = :userId LIMIT 1")
    fun observeAccount(userId: String): Flow<UserAccountEntity?>

    @Query("SELECT * FROM profiles WHERE id = :userId LIMIT 1")
    suspend fun getAccountById(userId: String): UserAccountEntity?

    @Query("SELECT COUNT(*) FROM profiles")
    suspend fun countAccounts(): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAccount(account: UserAccountEntity)

    @Update
    suspend fun updateAccount(account: UserAccountEntity)

    @Query("DELETE FROM profiles WHERE id = :userId")
    suspend fun deleteAccount(userId: String)

    // Admin directory (metadata only - never exposes private vault records or documents)
    @Query("SELECT * FROM profiles ORDER BY createdAt DESC")
    fun observeAllAccountMetadata(): Flow<List<UserAccountEntity>>

    @Query("SELECT * FROM profiles WHERE organizationName = :orgName ORDER BY fullName ASC")
    fun observeOrganizationMembers(orgName: String): Flow<List<UserAccountEntity>>

    // --- Organizations ---
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertOrganization(org: OrganizationEntity)

    @Query("SELECT * FROM organizations ORDER BY createdAt DESC")
    fun observeOrganizations(): Flow<List<OrganizationEntity>>

    // --- Role-Specific Records ---
    @Query("SELECT * FROM student_records WHERE userId = :userId LIMIT 1")
    fun observeStudentRecord(userId: String): Flow<StudentRecordEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertStudentRecord(record: StudentRecordEntity)

    @Query("SELECT * FROM teacher_records WHERE userId = :userId LIMIT 1")
    fun observeTeacherRecord(userId: String): Flow<TeacherRecordEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTeacherRecord(record: TeacherRecordEntity)

    @Query("SELECT * FROM employee_records WHERE userId = :userId LIMIT 1")
    fun observeEmployeeRecord(userId: String): Flow<EmployeeRecordEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertEmployeeRecord(record: EmployeeRecordEntity)

    // --- Private Folders ---
    @Query("SELECT * FROM private_folders WHERE ownerId = :ownerId ORDER BY createdAt DESC")
    fun observeFolders(ownerId: String): Flow<List<VaultFolderEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFolder(folder: VaultFolderEntity)

    @Update
    suspend fun updateFolder(folder: VaultFolderEntity)

    @Query("DELETE FROM private_folders WHERE id = :folderId AND ownerId = :ownerId")
    suspend fun deleteFolder(folderId: String, ownerId: String)

    // --- Private Encrypted Records ---
    @Query("SELECT * FROM private_records WHERE ownerId = :ownerId ORDER BY updatedAt DESC")
    fun observeRecords(ownerId: String): Flow<List<VaultRecordEntity>>

    @Query("SELECT * FROM private_records WHERE ownerId = :ownerId")
    suspend fun getRecordsOnce(ownerId: String): List<VaultRecordEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRecord(record: VaultRecordEntity)

    @Update
    suspend fun updateRecord(record: VaultRecordEntity)

    @Query("DELETE FROM private_records WHERE id = :recordId AND ownerId = :ownerId")
    suspend fun deleteRecord(recordId: String, ownerId: String)

    // --- Private Encrypted Documents ---
    @Query("SELECT * FROM private_documents WHERE ownerId = :ownerId ORDER BY createdAt DESC")
    fun observeDocuments(ownerId: String): Flow<List<VaultDocumentEntity>>

    @Query("SELECT * FROM private_documents WHERE ownerId = :ownerId")
    suspend fun getDocumentsOnce(ownerId: String): List<VaultDocumentEntity>

    @Query("SELECT COALESCE(SUM(sizeBytes), 0) FROM private_documents WHERE ownerId = :ownerId")
    fun observeUserStorageBytes(ownerId: String): Flow<Long>

    @Query("SELECT COALESCE(SUM(sizeBytes), 0) FROM private_documents")
    fun observeTotalPlatformStorageBytes(): Flow<Long>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDocument(doc: VaultDocumentEntity)

    @Update
    suspend fun updateDocument(doc: VaultDocumentEntity)

    @Query("DELETE FROM private_documents WHERE id = :docId AND ownerId = :ownerId")
    suspend fun deleteDocument(docId: String, ownerId: String)

    // --- Security Settings ---
    @Query("SELECT * FROM security_settings WHERE userId = :userId LIMIT 1")
    fun observeSecuritySettings(userId: String): Flow<SecuritySettingsEntity?>

    @Query("SELECT * FROM security_settings WHERE userId = :userId LIMIT 1")
    suspend fun getSecuritySettings(userId: String): SecuritySettingsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSecuritySettings(settings: SecuritySettingsEntity)

    // --- Biometric Enrollment (Isolated Table) ---
    @Query("SELECT * FROM biometric_enrollment_metadata WHERE userId = :userId LIMIT 1")
    fun observeBiometricEnrollment(userId: String): Flow<BiometricEnrollmentEntity?>

    @Query("SELECT * FROM biometric_enrollment_metadata WHERE userId = :userId LIMIT 1")
    suspend fun getBiometricEnrollment(userId: String): BiometricEnrollmentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBiometricEnrollment(enrollment: BiometricEnrollmentEntity)

    @Query("DELETE FROM biometric_enrollment_metadata WHERE userId = :userId")
    suspend fun deleteBiometricEnrollment(userId: String)

    // --- Devices & Sessions ---
    @Query("SELECT * FROM trusted_devices WHERE userId = :userId ORDER BY lastSeenAt DESC")
    fun observeTrustedDevices(userId: String): Flow<List<TrustedDeviceEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTrustedDevice(device: TrustedDeviceEntity)

    @Query("DELETE FROM trusted_devices WHERE id = :deviceId AND userId = :userId")
    suspend fun removeTrustedDevice(deviceId: String, userId: String)

    @Query("SELECT * FROM user_sessions WHERE userId = :userId ORDER BY startedAt DESC")
    fun observeSessions(userId: String): Flow<List<UserSessionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: UserSessionEntity)

    @Query("UPDATE user_sessions SET isActive = 0 WHERE userId = :userId AND id != :currentSessionId")
    suspend fun revokeOtherSessions(userId: String, currentSessionId: String)

    @Query("UPDATE user_sessions SET isActive = 0 WHERE userId = :userId")
    suspend fun deactivateAllSessions(userId: String)

    // --- Security Events, Audit Logs, Notifications, Consents ---
    @Query("SELECT * FROM security_events WHERE userId = :userId ORDER BY timestamp DESC LIMIT 100")
    fun observeSecurityEvents(userId: String): Flow<List<SecurityEventEntity>>

    @Query("SELECT * FROM security_events ORDER BY timestamp DESC LIMIT 150")
    fun observeAllPlatformSecurityEvents(): Flow<List<SecurityEventEntity>>

    @Insert
    suspend fun insertSecurityEvent(event: SecurityEventEntity)

    @Query("SELECT * FROM audit_logs WHERE actorId = :userId OR targetUserId = :userId ORDER BY timestamp DESC LIMIT 100")
    fun observeAuditLogsForUser(userId: String): Flow<List<AuditLogEntity>>

    @Query("SELECT * FROM audit_logs ORDER BY timestamp DESC LIMIT 150")
    fun observeAllAuditLogs(): Flow<List<AuditLogEntity>>

    @Insert
    suspend fun insertAuditLog(log: AuditLogEntity)

    @Query("SELECT * FROM notifications WHERE userId = :userId ORDER BY timestamp DESC")
    fun observeNotifications(userId: String): Flow<List<AppNotificationEntity>>

    @Insert
    suspend fun insertNotification(notification: AppNotificationEntity)

    @Query("UPDATE notifications SET isRead = 1 WHERE userId = :userId")
    suspend fun markAllNotificationsRead(userId: String)

    @Query("SELECT * FROM consent_records WHERE userId = :userId ORDER BY timestamp DESC")
    fun observeConsentRecords(userId: String): Flow<List<ConsentRecordEntity>>

    @Insert
    suspend fun insertConsentRecord(consent: ConsentRecordEntity)
}
