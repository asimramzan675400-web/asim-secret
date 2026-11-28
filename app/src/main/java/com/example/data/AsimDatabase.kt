package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        UserAccountEntity::class,
        OrganizationEntity::class,
        StudentRecordEntity::class,
        TeacherRecordEntity::class,
        EmployeeRecordEntity::class,
        VaultFolderEntity::class,
        VaultRecordEntity::class,
        VaultDocumentEntity::class,
        SecuritySettingsEntity::class,
        BiometricEnrollmentEntity::class,
        TrustedDeviceEntity::class,
        UserSessionEntity::class,
        SecurityEventEntity::class,
        AuditLogEntity::class,
        AppNotificationEntity::class,
        ConsentRecordEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class AsimDatabase : RoomDatabase() {
    abstract fun vaultDao(): VaultDao

    companion object {
        @Volatile
        private var INSTANCE: AsimDatabase? = null

        fun getInstance(context: Context): AsimDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AsimDatabase::class.java,
                    "asim_secret_vault.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
