# Struktur Android Planify

## Kondisi saat audit
Proyek saat ini berupa satu modul Gradle `:app` dengan namespace dan applicationId `com.example.planify`. Sebanyak 40 file Kotlin produksi berada di `com.example.planify`, `com.example.planify.network` (7 file), dan `com.example.planify.session` (1 file). Karena itu rancangan di dokumen ini adalah struktur package dalam modul tunggal, bukan pemecahan modul Gradle.

## Struktur target package
```text
com.example.planify/
├── core/{network,session,common,notifications}/
├── data/{auth,catatan,jadwal,kegiatan,profile}/
├── domain/{model,repository,usecase}/
└── ui/{auth,home,catatan,jadwal,kegiatan,calendar,profile,settings,notifications}/
```
Package kosong tidak perlu dibuat sebagai placeholder. Buat package ketika ada kelas yang benar-benar menjadi tanggung jawabnya. `core/common`, domain usecase, dan repository baru hanya ditambahkan jika ada abstraksi/use case konkret; jangan duplikasi model yang sudah dipakai.

## Rencana penempatan
- Infrastruktur Retrofit, interceptor, konfigurasi build network: `core.network`.
- `SessionManager`: `core.session`.
- API/data-source autentikasi: `data.auth`; `PengelolaAutentikasi` dan layar/Activity login: `ui.auth`.
- Adapter, layar, dan Activity catatan: `ui.catatan`; model data catatan: `domain.model` atau `data.catatan` setelah peran aktual dikonfirmasi.
- Jadwal dan kegiatan mengikuti package UI dan data masing-masing.
- Kalender: `ui.calendar`; model tanggal lintas fitur diletakkan di `domain.model` bila memang dipakai lintas fitur.
- Profil: `ui.profile`, `data.profile`; preferensi tampilan/bahasa di `ui.settings`.
- Pengaturan notifikasi UI di `ui.notifications`/`ui.settings`; mekanisme pengiriman di `core.notifications`.
- Beranda dan Activity utama: `ui.home`.

Pemindahan produksi ditahan saat audit. Semua Activity eksplisit memakai banyak referensi di package root; nama Activity di manifest juga relatif terhadap namespace. Pindahkan via Refactor > Move pada IDE, bukan pemindahan filesystem terpisah, dan verifikasi dependensi per kelompok sebelum melanjutkan.
