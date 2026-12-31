package com.example.planify.data

import com.example.planify.inti.jaringan.ApiResponse
import com.example.planify.inti.jaringan.ApiService
import com.example.planify.inti.jaringan.CatatanData
import com.example.planify.inti.jaringan.CatatanDto
import com.example.planify.inti.jaringan.CatatanListData
import com.example.planify.inti.jaringan.CatatanRequest
import com.example.planify.inti.jaringan.JadwalData
import com.example.planify.inti.jaringan.JadwalDto
import com.example.planify.inti.jaringan.JadwalListData
import com.example.planify.inti.jaringan.JadwalRequest
import com.example.planify.inti.jaringan.KegiatanData
import com.example.planify.inti.jaringan.KegiatanDto
import com.example.planify.inti.jaringan.KegiatanListData
import com.example.planify.inti.jaringan.KegiatanRequest
import com.example.planify.inti.jaringan.KegiatanStatusRequest
import com.example.planify.inti.jaringan.KegiatanLampiranDto
import okhttp3.MultipartBody
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.example.planify.inti.jaringan.RetrofitClient
import com.example.planify.inti.sesi.SessionManager
import retrofit2.Response
import com.example.planify.inti.notifikasi.ReminderScheduler
import com.example.planify.inti.notifikasi.ReminderSync
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class ApiHttpFailure(val statusCode: Int) : Exception()
class ApiInvalidResponse : Exception()

class PlanifyRepository(sessionManager: SessionManager) {
    private val app = sessionManager.app
    private val owner = ReminderScheduler.owner(app)

    private companion object {
        val activities = Mutex()
        val schedules = Mutex()
    }

    // Urutkan respons daftar dan mutasi agar respons lama tidak menimpa perubahan.
    private suspend fun <T> tracked(weekly: Boolean, id: Long?, load: suspend () -> T): T =
        withContext(Dispatchers.IO) {
            (if (weekly) schedules else activities).withLock {
                check(owner != null && owner == ReminderScheduler.owner(app))
                val result = load()
                if (result == null) throw ApiInvalidResponse()
                val rows = when (result) {
                    is List<*> -> result.also { if (it.any { row -> row == null }) throw ApiInvalidResponse() }
                    is Unit -> emptyList<Any>()
                    else -> listOf(result)
                }
                val itemId = when (result) {
                    is KegiatanDto -> result.id
                    is JadwalDto -> result.id
                    else -> id
                }
                ReminderScheduler.sync(app, owner, weekly, itemId, rows)
                result
            }
        }

    private suspend fun <T> fullList(weekly: Boolean, load: suspend () -> List<T>): List<T> =
        try {
            tracked(weekly, null, load)
        } catch (error: Exception) {
            if (owner == ReminderScheduler.owner(app) && ReminderSync.retryable(error)) {
                ReminderSync.enqueue(app, weekly)
            }
            throw error
        }

    // Lewati retry bila daftar lengkap sudah diperbarui sejak pekerjaan dibuat.
    internal suspend fun retryReminders(weekly: Boolean, expected: String, revision: Long) =
        withContext(Dispatchers.IO) {
            (if (weekly) schedules else activities).withLock {
                if (owner != expected || expected != ReminderScheduler.owner(app) ||
                    revision != ReminderScheduler.revision(app, weekly)) return@withLock
                val rows: List<*> = if (weekly) data(api.getJadwal()).jadwal else data(api.getKegiatan()).kegiatan
                if (rows.any { it == null }) throw ApiInvalidResponse()
                ReminderScheduler.sync(app, owner, weekly, null, rows)
            }
        }

    private val api: ApiService = RetrofitClient.apiService(sessionManager)

    private fun <T> data(response: Response<ApiResponse<T>>): T {
        if (!response.isSuccessful) throw ApiHttpFailure(response.code())
        return response.body()?.data ?: throw ApiInvalidResponse()
    }

    suspend fun getCatatan(): List<CatatanDto> = data(api.getCatatan()).catatan
    suspend fun getCatatan(id: Long): CatatanDto = data(api.getCatatan(id)).catatan
    suspend fun createCatatan(request: CatatanRequest): CatatanDto = data(api.createCatatan(request)).catatan
    suspend fun updateCatatan(id: Long, request: CatatanRequest): CatatanDto = data(api.updateCatatan(id, request)).catatan
    suspend fun deleteCatatan(id: Long) { data(api.deleteCatatan(id)) }

    suspend fun getKegiatan(): List<KegiatanDto> =
        fullList(false) { data(api.getKegiatan()).kegiatan }
    suspend fun getKegiatan(id: Long): KegiatanDto =
        tracked(false, id) { data(api.getKegiatan(id)).kegiatan }
    suspend fun createKegiatan(request: KegiatanRequest): KegiatanDto =
        tracked(false, null) { data(api.createKegiatan(request)).kegiatan }
    suspend fun updateKegiatan(id: Long, request: KegiatanRequest): KegiatanDto =
        tracked(false, id) { data(api.updateKegiatan(id, request)).kegiatan }
    suspend fun updateKegiatanStatus(id: Long, status: String): KegiatanDto =
        tracked(false, id) { data(api.updateKegiatanStatus(id, KegiatanStatusRequest(status))).kegiatan }
    suspend fun deleteKegiatan(id: Long) = tracked(false, id) { data(api.deleteKegiatan(id)); Unit }
    suspend fun getLampiranKegiatan(id: Long): List<KegiatanLampiranDto> = data(api.getLampiranKegiatan(id)).lampiran
    suspend fun uploadLampiranKegiatan(id: Long, file: MultipartBody.Part): KegiatanLampiranDto =
        data(api.uploadLampiranKegiatan(id, file)).lampiran
    suspend fun downloadLampiranKegiatan(id: Long, lampiranId: Long): ByteArray {
        val response = api.downloadLampiranKegiatan(id, lampiranId)
        if (!response.isSuccessful) {
            response.errorBody()?.close()
            throw ApiHttpFailure(response.code())
        }
        val body = response.body() ?: throw ApiInvalidResponse()
        return withContext(Dispatchers.IO) {
            body.use { it.bytes() }
        }
    }
    suspend fun deleteLampiranKegiatan(id: Long, lampiranId: Long) {
        data(api.deleteLampiranKegiatan(id, lampiranId))
    }

    suspend fun getJadwal(hari: String? = null): List<JadwalDto> =
        if (hari != null) data(api.getJadwal(hari)).jadwal else fullList(true) { data(api.getJadwal(hari)).jadwal }
    suspend fun getJadwal(id: Long): JadwalDto =
        tracked(true, id) { data(api.getJadwal(id)).jadwal }
    suspend fun createJadwal(request: JadwalRequest): JadwalDto =
        tracked(true, null) { data(api.createJadwal(request)).jadwal }
    suspend fun updateJadwal(id: Long, request: JadwalRequest): JadwalDto =
        tracked(true, id) { data(api.updateJadwal(id, request)).jadwal }
    suspend fun deleteJadwal(id: Long) = tracked(true, id) { data(api.deleteJadwal(id)); Unit }
}
