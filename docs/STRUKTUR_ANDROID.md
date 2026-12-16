# Struktur Android Planify

Aplikasi tetap satu modul Gradle, `:app`. `namespace` dan `applicationId` tetap `com.example.planify`; struktur di bawah adalah package Kotlin, bukan modul baru.

```text
com.example.planify/
├── inti/
│   ├── jaringan/       # Retrofit, ApiService, DTO/API, interceptor, konfigurasi OkHttp
│   ├── sesi/           # SessionManager dan token terenkripsi
│   ├── umum/           # Helper lintas fitur bila ditemukan
│   └── notifikasi/     # Komponen notifikasi bersama bila ditemukan
├── data/
│   ├── autentikasi/    # AuthRepository dan hasil operasi auth API
│   ├── catatan/       # Belum ada sumber data khusus
│   ├── jadwal/        # Belum ada sumber data khusus
│   ├── kegiatan/      # Belum ada sumber data khusus
│   └── profil/        # Belum ada sumber data khusus
├── model/              # ModelCatatan, ModelKegiatan, ModelTanggal (target)
└── tampilan/
    ├── autentikasi/ beranda/ catatan/ jadwal/ kegiatan/
    ├── kalender/ profil/ pengaturan/ notifikasi/
```

### Status implementasi package
- Selesai dipindahkan: `inti.jaringan` (ApiError, ApiModels, ApiResponse, ApiService, AuthInterceptor, RetrofitClient; konfigurasi source-set dan connectivity test ikut pindah), `inti.sesi.SessionManager`, dan `data.autentikasi.AuthRepository`.
- Activity, layar, adapter, dan model lainnya masih di package root `com.example.planify`. Folder target selain tiga package di atas masih rencana penempatan, bukan lokasi file aktual.
- `AuthRepository` berada di `data.autentikasi` karena ia menjalankan operasi autentikasi dan memakai layanan transport dari `inti.jaringan`.
- Package kosong tidak berisi class placeholder. Buat atau pertahankan package saat ada kelas nyata untuk ditempatkan.

Resource XML tetap berada di `app/src/main/res/layout`; pemindahan package Kotlin tidak memindahkan resource Android. ViewBinding tetap dibuat dari nama layout, contoh `aktivitas_catatan.xml` menjadi `AktivitasCatatanBinding`.

Gradle dependency, namespace, applicationId, backend PHP, Firebase, database dan desain UI tidak diubah.
