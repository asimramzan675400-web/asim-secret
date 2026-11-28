package com.example.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

enum class AccountCategory(val label: String, val isAdminTier: Boolean = false) {
    PERSONAL_USER("Personal User"),
    STUDENT("Student"),
    TEACHER("Teacher"),
    SCHOOL_ADMIN("School Administrator", isAdminTier = true),
    COLLEGE_ADMIN("College Administrator", isAdminTier = true),
    UNIVERSITY_ADMIN("University Administrator", isAdminTier = true),
    EMPLOYEE("Employee"),
    ORGANIZATION("Organization", isAdminTier = true),
    SUPER_ADMIN("Super Administrator", isAdminTier = true),
}

enum class AccountStatus(val label: String) {
    ACTIVE("Active"),
    PENDING("Pending Approval"),
    SUSPENDED("Suspended"),
}

enum class VaultCategory(val label: String) {
    PERSONAL("Personal"),
    EDUCATION("Education"),
    PROFESSIONAL("Professional"),
    CREDENTIALS("Credentials"),
}

@Entity(
    tableName = "profiles",
    indices = [Index(value = ["email"], unique = true)]
)
data class UserAccountEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val fullName: String,
    val email: String,
    val mobileNumber: String,
    val category: String,
    val organizationName: String,
    val city: String,
    val avatarUri: String? = null,
    val passwordHash: String,
    val passwordSalt: String,
    val recoveryKeyHash: String,
    val recoveryKeySalt: String,
    val status: String = AccountStatus.ACTIVE.name,
    val emailVerified: Boolean = true,
    val storageQuotaBytes: Long = 500L * 1024L * 1024L,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "organizations")
data class OrganizationEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val name: String,
    val type: String,
    val city: String,
    val adminUserId: String,
    val verified: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "student_records",
    foreignKeys = [ForeignKey(
        entity = UserAccountEntity::class,
        parentColumns = ["id"],
        childColumns = ["userId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index(value = ["userId"], unique = true)]
)
data class StudentRecordEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val userId: String,
    val institutionName: String,
    val studentCode: String,
    val program: String,
    val semester: String,
    val gpa: String,
    val enrollmentStatus: String,
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "teacher_records",
    foreignKeys = [ForeignKey(
        entity = UserAccountEntity::class,
        parentColumns = ["id"],
        childColumns = ["userId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index(value = ["userId"], unique = true)]
)
data class TeacherRecordEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val userId: String,
    val institutionName: String,
    val facultyCode: String,
    val department: String,
    val academicTitle: String,
    val specialization: String,
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "employee_records",
    foreignKeys = [ForeignKey(
        entity = UserAccountEntity::class,
        parentColumns = ["id"],
        childColumns = ["userId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index(value = ["userId"], unique = true)]
)
data class EmployeeRecordEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val userId: String,
    val organizationName: String,
    val employeeCode: String,
    val jobTitle: String,
    val department: String,
    val clearanceLevel: String,
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "private_folders",
    foreignKeys = [ForeignKey(
        entity = UserAccountEntity::class,
        parentColumns = ["id"],
        childColumns = ["ownerId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index(value = ["ownerId"])]
)
data class VaultFolderEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val ownerId: String,
    val name: String,
    val category: String,
    val isLocked: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "private_records",
    foreignKeys = [ForeignKey(
        entity = UserAccountEntity::class,
        parentColumns = ["id"],
        childColumns = ["ownerId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index(value = ["ownerId"]), Index(value = ["folderId"])]
)
data class VaultRecordEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val ownerId: String,
    val folderId: String? = null,
    val category: String,
    val title: String,
    val encryptedPayload: String,
    val isSensitive: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "private_documents",
    foreignKeys = [ForeignKey(
        entity = UserAccountEntity::class,
        parentColumns = ["id"],
        childColumns = ["ownerId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index(value = ["ownerId"]), Index(value = ["folderId"])]
)
data class VaultDocumentEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val ownerId: String,
    val folderId: String? = null,
    val displayName: String,
    val category: String,
    val mimeType: String,
    val sizeBytes: Long,
    val encryptedFilePath: String,
    val sha256Checksum: String,
    val isSensitive: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "security_settings",
    foreignKeys = [ForeignKey(
        entity = UserAccountEntity::class,
        parentColumns = ["id"],
        childColumns = ["userId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index(value = ["userId"], unique = true)]
)
data class SecuritySettingsEntity(
    @PrimaryKey val userId: String,
    val mfaEnabled: Boolean = false,
    val passkeyEnabled: Boolean = true,
    val faceLockEnabled: Boolean = false,
    val autoLockMinutes: Int = 5,
    val encryptionStandard: String = "AES-256-GCM (Android Keystore)",
    val updatedAt: Long = System.currentTimeMillis(),
)

/**
 * Biometric enrollment metadata stored strictly separated from user profile tables.
 * Stores encrypted geometric signature hash only; raw camera images are never stored.
 */
@Entity(
    tableName = "biometric_enrollment_metadata",
    foreignKeys = [ForeignKey(
        entity = UserAccountEntity::class,
        parentColumns = ["id"],
        childColumns = ["userId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index(value = ["userId"], unique = true)]
)
data class BiometricEnrollmentEntity(
    @PrimaryKey val userId: String,
    val encryptedSignatureHash: String,
    val signatureSalt: String,
    val consentGranted: Boolean = false,
    val consentTimestamp: Long? = null,
    val enrolledAt: Long = System.currentTimeMillis(),
    val failedAttempts: Int = 0,
    val lockoutUntilMs: Long = 0L,
    val lastVerifiedAt: Long? = null,
)

@Entity(
    tableName = "trusted_devices",
    foreignKeys = [ForeignKey(
        entity = UserAccountEntity::class,
        parentColumns = ["id"],
        childColumns = ["userId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index(value = ["userId"])]
)
data class TrustedDeviceEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val userId: String,
    val deviceName: String,
    val osVersion: String,
    val isCurrentDevice: Boolean = true,
    val lastSeenAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "user_sessions",
    foreignKeys = [ForeignKey(
        entity = UserAccountEntity::class,
        parentColumns = ["id"],
        childColumns = ["userId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index(value = ["userId"])]
)
data class UserSessionEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val userId: String,
    val deviceName: String,
    val isActive: Boolean = true,
    val startedAt: Long = System.currentTimeMillis(),
    val lastActiveAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "security_events",
    foreignKeys = [ForeignKey(
        entity = UserAccountEntity::class,
        parentColumns = ["id"],
        childColumns = ["userId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index(value = ["userId"])]
)
data class SecurityEventEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val userId: String,
    val eventType: String,
    val severity: String,
    val description: String,
    val timestamp: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "audit_logs",
    indices = [Index(value = ["actorId"]), Index(value = ["targetUserId"])]
)
data class AuditLogEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val actorId: String,
    val targetUserId: String,
    val action: String,
    val details: String,
    val timestamp: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "notifications",
    foreignKeys = [ForeignKey(
        entity = UserAccountEntity::class,
        parentColumns = ["id"],
        childColumns = ["userId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index(value = ["userId"])]
)
data class AppNotificationEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val userId: String,
    val title: String,
    val message: String,
    val category: String,
    val isRead: Boolean = false,
    val timestamp: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "consent_records",
    foreignKeys = [ForeignKey(
        entity = UserAccountEntity::class,
        parentColumns = ["id"],
        childColumns = ["userId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index(value = ["userId"])]
)
data class ConsentRecordEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val userId: String,
    val consentType: String,
    val granted: Boolean,
    val policyVersion: String = "v1.0-2026",
    val timestamp: Long = System.currentTimeMillis(),
)
