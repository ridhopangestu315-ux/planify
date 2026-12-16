# Changelog Android

## Finalisasi login lokal — 2026-12-16
- Memindahkan `AuthRepository.kt` dari `com.example.planify.data.auth` ke `com.example.planify.data.autentikasi`; memperbarui import tiga Activity. Tidak ada file duplikat dan logika login dipertahankan.
- Memperbarui `C:\laragon\www\planify_api\.env.example` agar contoh `DB_NAME=planify_test_db` sesuai validasi lokal backend. `.env` aktual tidak diubah.
- PDO berhasil terhubung ke database `planify_test_db`. Tabel `users`, `api_tokens`, `api_rate_limits`, `password_reset_otps`, `catatan`, `jadwal`, dan `kegiatan` ada. Kolom users id/email/password_hash serta api_tokens user_id/token_hash/expires_at ada; FK api_tokens.user_id → users.id ada.
- Apache menjawab di port 80; MySQL listen di 3306; PHP CLI 8.3.30 menyediakan PDO/pdo_mysql. GET `/api/me` tanpa token memberi 401.
- Uji pertama menemukan Authorization tidak tersedia bagi middleware PHP. Menambahkan pass-through `HTTP_AUTHORIZATION` pada `C:\laragon\www\planify_api\api\.htaccess` menggunakan mod_rewrite.
- Uji backend setelah perbaikan: register sukses; login sukses; GET `/api/me` 200 dan identitas cocok; logout sukses; token setelah logout mendapat 401; password salah mendapat 401. Token tidak dicetak. Akun uji dibuat dengan email acak dan tidak dihapus.
- Kontrak Android-PHP diperiksa dan cocok. SessionManager AES-GCM/Keystore tidak diubah. Tombol profil logout memanggil endpoint PHP dan selalu menghapus sesi lokal.
- Android Emulator tidak tersambung (`adb devices` kosong); login UI, splash relaunch, dan logout UI belum diuji pada emulator.
- `assembleDebug`: BUILD SUCCESSFUL. `testDebugUnitTest`: BUILD SUCCESSFUL; Gradle task selesai tanpa kegagalan.
