# Panduan Login Lokal Planify dengan Laragon

Backend aktual ditemukan di `C:\laragon\www\planify_api`. Kontrak yang diperiksa: `POST /api/auth/login`, `POST /api/auth/register`, `POST /api/auth/logout`, dan `GET /api/me`; login mengambil `users.password_hash` dan memvalidasi dengan `password_verify()`. Android debug memakai `http://10.0.2.2/planify_api/`; URL release tetap kosong.

## Menyalakan layanan dan mengecek backend
1. Buka Laragon, klik **Start All**, pastikan Apache dan MySQL aktif.
2. Pastikan folder backend berada di `C:\laragon\www\planify_api`.
3. File yang diperiksa: `.htaccess`, `api/.htaccess`, `api/index.php`, `api/router.php`, `api/bootstrap.php`, `auth/login.php`, `auth/me.php`, `auth/logout.php`, `config/environment.php`, `config/database.php`, dan `auth/common.php`. Rewrite Apache meneruskan route ke `api/index.php`, lalu router memetakan endpoint yang disebutkan.
4. Jangan membagikan `.env`. Konfigurasi aktual terverifikasi `APP_ENV=local`, `DB_NAME=planify_test_db`, `DB_HOST=127.0.0.1`, `DB_PORT=3306`, `APP_TOKEN_TTL_HOURS=168`. `config/database.php` menolak nama DB selain `planify_test_db` pada local.
5. PHP CLI 8.3.30 dan ekstensi PDO/pdo_mysql tersedia. Apache port 80 dan MySQL port 3306 terdeteksi listen. GET `/api/me` tanpa token memberi HTTP 401, berarti router/PHP menjawab.

Di PowerShell, uji:
```powershell
curl.exe -i http://localhost/planify_api/api/me
```
HTTP 401 JSON adalah hasil yang diharapkan tanpa Bearer token. Untuk port Apache bukan 80, sesuaikan debug URL, misalnya `http://10.0.2.2:8080/planify_api/`.

## Database dan akun uji
Jangan mengubah atau menghapus database/tabel/data. Backend mengharuskan DB `planify_test_db`. PDO telah diuji berhasil terhadap `planify_test_db`. Tujuh tabel yang diminta (`users`, `api_tokens`, `api_rate_limits`, `password_reset_otps`, `catatan`, `jadwal`, `kegiatan`) semuanya ada; kolom login/token dan foreign key token ke users juga telah diperiksa. Tidak ada SQL yang diimpor atau data yang dihapus.

Buat akun uji melalui endpoint backend yang tersedia (bukan Firebase), pilih password lokal sementara:
```powershell
$body = @{ nama = "Uji Planify"; email = "uji-planify@example.test"; password = "PasswordUjiLokal123" } | ConvertTo-Json -Compress
Invoke-RestMethod -Method Post -Uri "http://localhost/planify_api/api/auth/register" -ContentType "application/json" -Body $body
Remove-Variable body
```
Respons register mengandung token; jangan mencetak atau membagikannya. Backend menyimpan password hash dan token hash. Jika endpoint gagal karena schema/database, hentikan pengujian dan cek schema resmi.

Uji kredensial salah secara langsung dengan body JSON valid:
```powershell
$body = @{ email = "tidak-ada@example.invalid"; password = "salah" } | ConvertTo-Json -Compress
try { Invoke-RestMethod -Method Post -Uri "http://localhost/planify_api/api/auth/login" -ContentType "application/json" -Body $body } catch { "HTTP_STATUS=$([int]$_.Exception.Response.StatusCode)" }
Remove-Variable body
```
Harapannya HTTP 401 dengan `error.code=invalid_credentials`. Upaya melalui tool sebelumnya justru menerima 400 `invalid_json`, jadi kasus 401 belum terkonfirmasi.

Login benar dapat diuji memakai Invoke-RestMethod dengan akun uji. Respons harus berisi `data.token`, `data.token_type`, `data.expires_at`, dan `data.user`. Simpan token hanya di variabel sementara; kirim ke `/api/me` sebagai header `Authorization: Bearer <token>` dan pastikan hasil memuat `data.user`. Jangan mencetak token atau password ke log/berkas.

## Android Emulator
1. Jalankan emulator Android Studio dan Laragon bersamaan.
2. Pilih build variant `debug`, lalu Run aplikasi.
3. Dari emulator, host komputer adalah `10.0.2.2`, bukan `localhost` atau `127.0.0.1`.
4. Manifest utama tetap `usesCleartextTraffic=false`; hanya manifest `src/debug` menggantinya menjadi `true`. Build release tetap menolak HTTP. Debug logging menggunakan BASIC dan Authorization disamarkan.
5. Masuk dengan akun backend uji. Login sukses harus membuka `AktivitasUtama`, menyimpan token terenkripsi melalui Android Keystore/AES-GCM, lalu splash memvalidasi `GET /api/me`. 401 menghapus token; gangguan jaringan tidak menghapus token.

## Logout dan pemecahan masalah
Tombol keluar profil kini memanggil `POST /api/auth/logout` dengan token dari interceptor. Token lokal selalu dihapus setelah request; bila server tidak terjangkau UI memberi pesan bahwa hanya sesi lokal yang diakhiri lalu kembali ke login. Endpoint logout backend menghapus token hash pemakai.

- Cleartext error: gunakan debug variant, bukan release.
- Refused/timeout: cek Apache, port, URL `10.0.2.2`, dan tes curl komputer.
- 404: cek `.htaccess`, `mod_rewrite`, dan document root.
- 500: cek log Apache/PHP dan koneksi DB tanpa mempublikasikan kredensial.
- 401: pastikan akun ada, password tepat, dan Authorization header terkirim.
- Jangan menyalin bearer token dari Logcat.

## Status verifikasi aktual
- Apache port 80 berjalan dan `/api/me` tanpa token menjawab 401.
- MySQL port 3306 berjalan; PDO berhasil terhubung ke `planify_test_db`; tabel yang diminta, kolom auth/token, dan FK `api_tokens.user_id` tersedia.
- Uji awal memperlihatkan Apache tidak meneruskan Authorization. `api/.htaccess` sekarang mengekspor header sebagai `HTTP_AUTHORIZATION` melalui mod_rewrite.
- Setelah perbaikan: register akun uji unik berhasil; login berhasil; `/api/me` dengan Bearer token mengembalikan 200 dan user yang sesuai; logout berhasil; token setelah logout mendapat 401; password salah mendapat 401.
- Token tidak dicetak/disimpan. `.env` aktual tidak diubah. `.env.example` diselaraskan ke DB lokal yang diwajibkan.
- Belum ada perangkat Android pada `adb devices`; pengujian tombol login, splash relaunch, dan logout dari UI emulator masih perlu dilakukan manual. Build Android bukan bukti pengujian UI.