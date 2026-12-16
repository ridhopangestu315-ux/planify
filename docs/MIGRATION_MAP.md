# Peta Migrasi Package

Package lama dan baru untuk pekerjaan inti:

| Berkas | Package lama | Package baru | Status |
|---|---|---|---|
| ApiError.kt, ApiModels.kt, ApiResponse.kt, ApiService.kt, AuthInterceptor.kt, RetrofitClient.kt | `com.example.planify.network` | `com.example.planify.inti.jaringan` | Selesai |
| BuildTypeNetworkConfig.kt (debug dan release) | `com.example.planify.network` | `com.example.planify.inti.jaringan` | Selesai; kedua varian tetap punya satu implementasi masing-masing |
| ApiConnectivityTest.kt | `com.example.planify.network` | `com.example.planify.inti.jaringan` | Selesai |
| AuthRepository.kt, LoginResult, SessionCheckResult | `com.example.planify.network` | `com.example.planify.data.autentikasi` | Selesai; import DTO dan client dari package jaringan |
| SessionManager.kt | `com.example.planify.session` | `com.example.planify.inti.sesi` | Selesai |

Referensi diperbarui di `AktivitasMasuk`, `AktivitasPembuka`, `AuthRepository`, `RetrofitClient`, `AuthInterceptor`, `ApiConnectivityTest`, dan semua pemakai yang mengimpor SessionManager. Tidak ada referensi package lama network/session yang tersisa di source Kotlin. Nama endpoint, field JSON, Firebase, mekanisme token, manifest Activity, Intent, XML dan Gradle tidak diubah.

## File fitur yang belum dipindah
Semua Activity, layar, adapter, model bisnis, dan `PengelolaAutentikasi` masih berada di `com.example.planify`. Target penempatan berikutnya:
- Activity auth → `tampilan.autentikasi`; PengelolaAutentikasi tetap di `data.autentikasi` bila logikanya bukan UI.
- Activity/layar/adapter catatan, jadwal, kegiatan, kalender, profil, pengaturan/notifikasi → package `tampilan` per fitur.
- ModelCatatan, ModelKegiatan, ModelTanggal → `model` setelah perubahan import dipetakan.
- Data fitur lainnya tetap di Activity karena belum ada repository/sumber data terpisah; jangan membuat class duplikat.

Paket kosong belum perlu dipertahankan di VCS. Verifikasi backend berhasil: register/login, GET `/api/me`, logout, pencabutan token, dan password salah telah diuji. Hasil Gradle final ada di `ANDROID_CHANGELOG.md`; uji UI emulator masih belum dilakukan.


## Package autentikasi terkini
AuthRepository.kt berada di com.example.planify.data.autentikasi; AktivitasMasuk, AktivitasPembuka, dan AktivitasProfil mengimpor package ini. Tidak ada salinan data.auth yang tersisa.
