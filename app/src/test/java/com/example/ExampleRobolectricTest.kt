package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.*
import com.example.security.CryptoVaultManager
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `app_name matches Asim Secret`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("Asim Secret", context.getString(R.string.app_name))
    }

    @Test
    fun `crypto vault encrypts and hashes securely`() {
        val secret = "Confidential Passport #9988"
        val encrypted = CryptoVaultManager.encryptString(secret)
        assertNotEquals(secret, encrypted)
        assertEquals(secret, CryptoVaultManager.decryptString(encrypted))

        val salt = CryptoVaultManager.generateSaltBase64()
        val hash = CryptoVaultManager.hashSecret("StrongPass!23", salt)
        assertTrue(CryptoVaultManager.verifySecret("StrongPass!23", salt, hash))
        assertFalse(CryptoVaultManager.verifySecret("WrongPass", salt, hash))
    }

    @Test
    fun `register login recovery and biometric rate limiting work end to end`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AsimDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val prefs = SessionPreferences(context)
        val repo = AsimRepository(context, db.vaultDao(), prefs)

        // 1. Register Student account
        val reg = repo.registerAccount(
            fullName = "Asim Student",
            email = "student@asim.test",
            mobileNumber = "+15550100",
            category = AccountCategory.STUDENT,
            organizationName = "Tech University",
            city = "Lahore",
            avatarUri = null,
            password = "VaultPassword#99",
        ).getOrThrow()

        assertTrue(reg.recoveryKey.startsWith("ASIM-"))
        assertNotNull(repo.observeStudentRecord(reg.user.id).first())

        // 2. Encrypt private record & verify owner isolation
        repo.saveEncryptedRecord(
            ownerId = reg.user.id,
            recordId = null,
            folderId = null,
            category = VaultCategory.PERSONAL,
            title = "National ID",
            plainContent = "ID-4422-8899",
            isSensitive = true,
        ).getOrThrow()

        val studentRecords = repo.observeRecords(reg.user.id).first()
        assertEquals(1, studentRecords.size)
        assertEquals("ID-4422-8899", repo.decryptRecord(studentRecords.first()))

        // 3. Recovery key password reset
        repo.recoverAccount("student@asim.test", reg.recoveryKey, "NewVaultPass!88").getOrThrow()
        assertTrue(repo.login("student@asim.test", "VaultPassword#99").isFailure)
        assertTrue(repo.login("student@asim.test", "NewVaultPass!88").isSuccess)

        // 4. Biometric enrollment + 3-attempt rate-limit lockout
        repo.enrollFaceIdentity(reg.user.id, "ratio:120x140:0", consentGranted = true).getOrThrow()
        repeat(3) {
            val attempt = repo.recordFaceVerificationAttempt(reg.user.id, livenessPassed = false, hardwareOrPassphraseConfirmed = false).getOrThrow()
            assertFalse(attempt)
        }
        val lockedOut = repo.recordFaceVerificationAttempt(reg.user.id, livenessPassed = true, hardwareOrPassphraseConfirmed = true)
        assertTrue(lockedOut.isFailure)

        db.close()
    }
}
