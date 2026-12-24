// app/src/test/java/com/example/ContactRequestFallbackTest.kt
package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.crypto.SodiumCryptoManager
import com.example.core.data.db.HamAvaDatabase
import com.example.core.data.prefs.AppPreferences
import com.example.core.data.repository.ContactsRepository
import com.example.core.model.BlockedContactsResponse
import com.example.core.model.ContactActionResponse
import com.example.core.model.ContactCodeRequest
import com.example.core.model.ContactRequestsResponse
import com.example.core.model.ContactsListResponse
import com.example.core.model.HealthResponse
import com.example.core.model.RegisterRequest
import com.example.core.model.RegisterResponse
import com.example.core.model.TurnCredentialsResponse
import com.example.core.model.UserKeysResponse
import com.example.core.network.ApiResult
import com.example.core.network.RelayApiService
import com.example.core.util.FormatUtils
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import retrofit2.Response

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ContactRequestFallbackTest {

    private lateinit var db: HamAvaDatabase
    private lateinit var prefs: AppPreferences
    private lateinit var moshi: Moshi
    private lateinit var cryptoManager: SodiumCryptoManager

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, HamAvaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        prefs = AppPreferences(context)
        moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
        cryptoManager = SodiumCryptoManager(moshi)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `code-only ContactCodeRequest omits optional profile fields in JSON`() {
        val adapter = moshi.adapter(ContactCodeRequest::class.java)
        val json = adapter.toJson(ContactCodeRequest(code = "R9T4W"))
        assertEquals("""{"code":"R9T4W"}""", json)
        assertTrue(FormatUtils.formatErrorFa("invalid_json").contains("payload", ignoreCase = true))
    }

    @Test
    fun `sendContactRequest sends sender_name and sender_bio when server supports them`() = runTest {
        prefs.updateProfile("Masoud", "Kamali", "Private contact")
        val fakeApi = RecordingRelayApi { request ->
            assertEquals("Masoud Kamali", request.senderName)
            assertEquals("Private contact", request.senderBio)
            Response.success(ContactActionResponse(status = "pending"))
        }
        val repo = ContactsRepository(
            apiService = fakeApi,
            contactDao = db.contactDao(),
            requestDao = db.contactRequestDao(),
            cryptoManager = cryptoManager,
            appPreferences = prefs,
            moshi = moshi,
        )

        val result = repo.sendContactRequest("R9T4W")

        assertTrue(result is ApiResult.Success)
        assertEquals(1, fakeApi.sentRequests.size)
        assertEquals("Masoud Kamali", fakeApi.sentRequests[0].senderName)
        assertEquals("Private contact", fakeApi.sentRequests[0].senderBio)
        assertEquals("R9T4W", db.contactRequestDao().getByCode("R9T4W")?.code)
    }

    @Test
    fun `sendContactRequest retries code-only when legacy server returns invalid_json with status 422`() = runTest {
        prefs.updateProfile("Masoud", "Kamali", "Hello")
        val fakeApi = RecordingRelayApi { request ->
            if (request.senderName != null || request.senderBio != null) {
                Response.error(
                    422,
                    """{"error":"invalid_json"}""".toResponseBody("application/json".toMediaType()),
                )
            } else {
                Response.success(ContactActionResponse(status = "pending"))
            }
        }
        val repo = ContactsRepository(
            apiService = fakeApi,
            contactDao = db.contactDao(),
            requestDao = db.contactRequestDao(),
            cryptoManager = cryptoManager,
            appPreferences = prefs,
            moshi = moshi,
        )

        val result = repo.sendContactRequest("R9T4W")

        assertTrue(result is ApiResult.Success)
        assertEquals(2, fakeApi.sentRequests.size)
        assertEquals("Masoud Kamali", fakeApi.sentRequests[0].senderName)
        assertNull(fakeApi.sentRequests[1].senderName)
        assertNull(fakeApi.sentRequests[1].senderBio)
        assertEquals("R9T4W", db.contactRequestDao().getByCode("R9T4W")?.code)
    }

    @Test
    fun `sendContactRequest does not retry on invalid_code error`() = runTest {
        prefs.updateProfile("Ali", "Rezaei", "Hello")
        val fakeApi = RecordingRelayApi {
            Response.error(
                400,
                """{"error":"invalid_code"}""".toResponseBody("application/json".toMediaType()),
            )
        }
        val repo = ContactsRepository(
            apiService = fakeApi,
            contactDao = db.contactDao(),
            requestDao = db.contactRequestDao(),
            cryptoManager = cryptoManager,
            appPreferences = prefs,
            moshi = moshi,
        )

        val result = repo.sendContactRequest("R9T4W")

        assertTrue(result is ApiResult.HttpError)
        assertEquals("invalid_code", (result as ApiResult.HttpError).errorCode)
        assertEquals(1, fakeApi.sentRequests.size)
    }

    @Test
    fun `UserCode supports 6-char XXX-XXX format and keeps legacy 5-char compatibility`() {
        assertEquals("R9T4W7", com.example.core.model.UserCode.normalize("r9t-4w7"))
        assertEquals("R9T-4W7", com.example.core.model.UserCode.format("R9T4W7"))
        assertEquals("R9T-4W7", com.example.core.model.UserCode.format("r9t-4w7"))
        assertEquals("R9T4W", com.example.core.model.UserCode.format("r9t4w"))

        assertTrue(com.example.core.model.UserCode.isValid("R9T-4W7"))
        assertTrue(com.example.core.model.UserCode.isValid("r9t4w7"))
        assertTrue(com.example.core.model.UserCode.isValid("R9T4W"))
        assertTrue(!com.example.core.model.UserCode.isValid("R9-T4W7"))
        assertTrue(!com.example.core.model.UserCode.isValid("R9T-4W"))
        assertTrue(!com.example.core.model.UserCode.isValid("R9T-4W0"))
        assertTrue(!com.example.core.model.UserCode.isValid("ABCD"))
    }

    @Test
    fun `sendContactRequest accepts hyphenated 6-char code and stores normalized key`() = runTest {
        prefs.updateProfile("Masoud", "Kamali", "")
        val fakeApi = RecordingRelayApi { request ->
            assertEquals("R9T4W7", request.code)
            assertEquals("Masoud Kamali", request.senderName)
            Response.success(ContactActionResponse(status = "pending"))
        }
        val repo = ContactsRepository(
            apiService = fakeApi,
            contactDao = db.contactDao(),
            requestDao = db.contactRequestDao(),
            cryptoManager = cryptoManager,
            appPreferences = prefs,
            moshi = moshi,
        )

        val result = repo.sendContactRequest("r9t-4w7")

        assertTrue(result is ApiResult.Success)
        assertEquals("R9T4W7", db.contactRequestDao().getByCode("R9T4W7")?.code)
    }

    private class RecordingRelayApi(
        private val onRequest: (ContactCodeRequest) -> Response<ContactActionResponse>,
    ) : RelayApiService {
        val sentRequests = mutableListOf<ContactCodeRequest>()

        override suspend fun requestContact(request: ContactCodeRequest): Response<ContactActionResponse> {
            sentRequests.add(request)
            return onRequest(request)
        }

        override suspend fun getHealth(): Response<HealthResponse> = error("unused")
        override suspend fun register(request: RegisterRequest): Response<RegisterResponse> = error("unused")
        override suspend fun getUserKeys(code: String): Response<UserKeysResponse> = error("unused")
        override suspend fun getContacts(): Response<ContactsListResponse> = error("unused")
        override suspend fun getContactRequests(): Response<ContactRequestsResponse> = error("unused")
        override suspend fun acceptContact(request: ContactCodeRequest): Response<ContactActionResponse> = error("unused")
        override suspend fun rejectContact(request: ContactCodeRequest): Response<ContactActionResponse> = error("unused")
        override suspend fun deleteContact(code: String): Response<ContactActionResponse> = error("unused")
        override suspend fun blockContact(request: ContactCodeRequest): Response<ContactActionResponse> = error("unused")
        override suspend fun unblockContact(code: String): Response<ContactActionResponse> = error("unused")
        override suspend fun getBlockedContacts(): Response<BlockedContactsResponse> = error("unused")
        override suspend fun getTurnCredentials(): Response<TurnCredentialsResponse> = error("unused")
    }
}
