# Panduan Belajar Planify

## Mulai membaca project
1. Buka `app/src/main/AndroidManifest.xml` untuk menemukan launcher dan Activity yang didaftarkan.
2. Cari Activity dengan nama fitur, misalnya `AktivitasCatatan.kt`.
3. Lihat objek Binding yang di-inflate untuk mengetahui layout XML pasangan Activity.
4. Cari listener `setOnClickListener` untuk mengikuti aksi tombol.
5. Ikuti `Intent(this, NamaAktivitas::class.java)` untuk menemukan halaman berikutnya.

## Kotlin dan XML
XML di `app/src/main/res/layout` mengatur struktur visual: teks, tombol, input, dan daftar. Kotlin Activity memasang listener, memvalidasi input, memperbarui tampilan, dan membuka Activity lain. ViewBinding menghubungkan ID XML ke properti Kotlin, sehingga perubahan nama ID perlu diikuti regenerate/sinkronisasi build.

## Adapter dan model
Adapter seperti `AdaptorCatatan` mengubah setiap objek menjadi tampilan baris. Model seperti `ModelCatatan` mendeskripsikan nilai yang dipegang item. Layout item (misalnya `item_kartu_catatan.xml`) menentukan tampilan satu baris. Telusuri dari RecyclerView di Activity → adapter → model → layout item.

## Koneksi jaringan
`inti.jaringan.ApiService` mendeskripsikan endpoint Retrofit. `RetrofitClient` membentuk Retrofit/OkHttp, `AuthInterceptor` melampirkan bearer token, model API mendeskripsikan JSON, dan `data.autentikasi.AuthRepository` mengubah respons login/`/me` menjadi hasil yang dipakai UI. Konfigurasi URL ada pada BuildConfig Gradle per build type. Hindari mengubah path/field JSON tanpa koordinasi dengan backend PHP.

`inti.sesi.SessionManager` mengurus simpan/baca/hapus token. Ia tidak mengirim request. Firebase Auth berada di `PengelolaAutentikasi` untuk proses Firebase yang memang digunakan; itu berbeda dari login PHP.

## Contoh menelusuri simpan catatan
Mulai dari tombol simpan pada `AktivitasFormTambahCatatan.kt`; periksa validasi input dan apa yang dilakukan listener. Lanjutkan ke pembuatan `ModelCatatan` atau hasil Intent, lalu lihat bagaimana `AktivitasCatatan` memperbarui daftar dan `AdaptorCatatan` menampilkan item. Periksa apakah data hanya di memori, disimpan lokal, atau dikirim ke API. Saat ini belum ada repository/API catatan khusus, jadi jangan menganggap tombol simpan mengirim ke MySQL; server MySQL diakses oleh backend PHP hanya jika kode Android melakukan request.

## Tips menjaga perubahan
Ubah satu kelompok kecil. Periksa semua pemakaian class dengan pencarian, lakukan Refactor > Move agar package/import tersinkron, lalu build. Jika memindah Activity, cek manifest dan semua Intent. Jika memindah model, cek adapter dan seluruh layar yang memakai model tersebut.
