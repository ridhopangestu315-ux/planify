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

class ApiHttpFailure(val statusCode: Int) : Exception()
class ApiInvalidResponse : Exception()

class PlanifyRepository(sessionManager: SessionManager) {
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

    suspend fun getKegiatan(): List<KegiatanDto> = data(api.getKegiatan()).kegiatan
    suspend fun getKegiatan(id: Long): KegiatanDto = data(api.getKegiatan(id)).kegiatan
    suspend fun createKegiatan(request: KegiatanRequest): KegiatanDto = data(api.createKegiatan(request)).kegiatan
    suspend fun updateKegiatan(id: Long, request: KegiatanRequest): KegiatanDto = data(api.updateKegiatan(id, request)).kegiatan
    suspend fun updateKegiatanStatus(id: Long, status: String): KegiatanDto =
        data(api.updateKegiatanStatus(id, KegiatanStatusRequest(status))).kegiatan
    suspend fun deleteKegiatan(id: Long) { data(api.deleteKegiatan(id)) }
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

    suspend fun getJadwal(hari: String? = null): List<JadwalDto> = data(api.getJadwal(hari)).jadwal
    suspend fun getJadwal(id: Long): JadwalDto = data(api.getJadwal(id)).jadwal
    suspend fun createJadwal(request: JadwalRequest): JadwalDto = data(api.createJadwal(request)).jadwal
    suspend fun updateJadwal(id: Long, request: JadwalRequest): JadwalDto = data(api.updateJadwal(id, request)).jadwal
    suspend fun deleteJadwal(id: Long) { data(api.deleteJadwal(id)) }
}
