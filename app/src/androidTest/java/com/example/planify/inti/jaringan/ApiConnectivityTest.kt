package com.example.planify.inti.jaringan

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.planify.inti.sesi.SessionManager
import com.google.gson.Gson
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ApiConnectivityTest {
    @Test
    fun getMeWithoutTokenReturnsUnauthorizedJson() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val sessionManager = SessionManager(context)

        // Jangan menghapus sesi yang mungkin sudah ada; gagal sebelum request jika token tersedia.
        assertTrue(
            "Test ini mensyaratkan sesi tanpa token.",
            sessionManager.getToken() == null
        )

        val response = try {
            RetrofitClient.apiService(sessionManager).getMe()
        } catch (error: UnknownHostException) {
            throw AssertionError("DNS gagal menemukan host API.", error)
        } catch (error: SocketTimeoutException) {
            throw AssertionError("Request API timeout.", error)
        } catch (error: IOException) {
            throw AssertionError("Koneksi HTTP ke API gagal.", error)
        }

        // 401 adalah respons konektivitas yang diharapkan untuk request tanpa Bearer token.
        assertEquals(401, response.code())
        assertTrue("Respons harus berupa HTTP error, bukan sukses.", !response.isSuccessful)

        val errorBody = response.errorBody()
        assertNotNull("Backend tidak mengirim body error JSON.", errorBody)
        val body = errorBody!!
        assertEquals("application", body.contentType()?.type)
        assertEquals("json", body.contentType()?.subtype)

        val parsedError = try {
            Gson().fromJson(body.string(), ApiErrorEnvelope::class.java)
        } catch (error: Exception) {
            throw AssertionError("Body HTTP 401 gagal diparsing sebagai ApiErrorEnvelope.", error)
        }
        assertNotNull("Objek error JSON tidak ditemukan.", parsedError.error)
        assertEquals("unauthorized", parsedError.error?.code)
        assertEquals("Bearer token diperlukan.", parsedError.error?.message)
    }
}
