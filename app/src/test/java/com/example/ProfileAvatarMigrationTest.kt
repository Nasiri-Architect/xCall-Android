// app/src/test/java/com/example/ProfileAvatarMigrationTest.kt
package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.data.db.ContactEntity
import com.example.core.data.db.ContactRequestEntity
import com.example.core.data.db.HamAvaDatabase
import com.example.core.util.FormatUtils
import com.example.ui.i18n.EnglishStrings
import com.example.ui.i18n.PersianStrings
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ProfileAvatarMigrationTest {

    private lateinit var db: HamAvaDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, HamAvaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `contact and request avatar paths persist and clear cleanly`() = runTest {
        val contactDao = db.contactDao()
        val requestDao = db.contactRequestDao()

        contactDao.upsert(ContactEntity(code = "R9T4W", remoteName = "Sara"))
        assertNull(contactDao.getByCode("R9T4W")?.remoteAvatarPath)

        contactDao.updateRemoteAvatar("R9T4W", "/data/user/0/app/files/avatars/peer_R9T4W_1.jpg")
        assertEquals(
            "/data/user/0/app/files/avatars/peer_R9T4W_1.jpg",
            contactDao.getByCode("R9T4W")?.remoteAvatarPath,
        )

        contactDao.updateRemoteAvatar("R9T4W", null)
        assertNull(contactDao.getByCode("R9T4W")?.remoteAvatarPath)

        requestDao.upsert(
            ContactRequestEntity(
                code = "K7M2Q",
                direction = "incoming",
                createdAt = 1_000L,
                senderName = "Ali",
                senderAvatarPath = "/data/user/0/app/files/avatars/peer_K7M2Q_2.jpg",
            ),
        )
        assertEquals(
            "/data/user/0/app/files/avatars/peer_K7M2Q_2.jpg",
            requestDao.getByCode("K7M2Q")?.senderAvatarPath,
        )
        requestDao.updateSenderAvatar("K7M2Q", null)
        assertNull(requestDao.getByCode("K7M2Q")?.senderAvatarPath)
    }

    @Test
    fun `app strings include avatar labels in both languages`() {
        assertTrue(EnglishStrings.changePhoto.isNotBlank())
        assertTrue(EnglishStrings.removePhoto.isNotBlank())
        assertTrue(PersianStrings.changePhoto.isNotBlank())
        assertTrue(PersianStrings.removePhoto.isNotBlank())
        assertTrue(EnglishStrings.aboutBody.contains("0.11.0"))
        assertTrue(PersianStrings.aboutBody.contains("۰.۱۱.۰"))
    }

    @Test
    fun `extractInitials uses first and last name letters with fallback`() {
        assertEquals("AR", FormatUtils.extractInitials("Ali Rezaei", "R9T4W"))
        assertEquals("AM", FormatUtils.extractInitials("  alice   middle  moradi ", "R9T4W"))
        assertEquals("س\u200Cم", FormatUtils.extractInitials("سارا محمدی", "R9T4W"))
        assertEquals("AL", FormatUtils.extractInitials("Ali", "R9T4W"))
        assertEquals("R9", FormatUtils.extractInitials("", "R9T4W"))
        assertEquals("K7", FormatUtils.extractInitials("   ", "k7m2q"))
    }
}
