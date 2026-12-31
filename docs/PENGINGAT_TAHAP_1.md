# Planify — pengingat tahap 1

## Temuan dan perubahan

| Masalah | Penyebab | Perbaikan |
|---|---|---|
| Alarm baru muncul setelah membuka daftar dan dipasang berulang | Penjadwalan tersebar di Activity | Repository memproses respons CRUD, detail, dan daftar. Mutex terpisah mengurutkan operasi kegiatan dan jadwal. Indeks lokal membandingkan isi dan hanya menghapus entri yatim setelah daftar lengkap berhasil dimuat. |
| Durasi berubah saat edit | Form jadwal memaksakan aktif dan nol menit. Kegiatan belum memiliki kolom menit | Kedua formulir membaca serta mengirim pilihan. Form kegiatan memvalidasi jam. Form jadwal mempertahankan jam selesai dari API saat edit. |
| Pengingat tidak muncul jika jeda terlewat | Pemicu yang sudah lewat dibuang | Hitung waktu mulai lokal. Jika acara masih akan berlangsung, pasang pemicu segera. Catat kejadian yang sudah dikirim. Untuk jadwal, hitung hari berikutnya per hari terpilih. |
| Waktu alarm bisa bergeser | Alarm fleksibel dipakai pada semua perangkat | Gunakan setExactAndAllowWhileIdle saat diizinkan dan setAndAllowWhileIdle saat akses khusus tidak tersedia. |
| Membuka Beranda dari notifikasi | Tujuan dan identitas notifikasi kurang spesifik | URI unik per versi pengingat dan aksi. Detail memakai ID kegiatan. Jadwal memilih hari dan menggulir ke ID yang sesuai. Aksi selesai memakai API status. Tunda memakai alarm terpisah. |
| Pengaturan kegiatan memerlukan koneksi | Saat menyimpan, aplikasi memuat ulang daftar | Hitung ulang dari indeks lokal. Preferensi perangkat menyimpan sakelar, durasi awal, getaran dan nada. Kanal suara dibedakan berdasarkan nada dan getaran, kanal lama sejenis dibersihkan saat pembuatan kanal baru. |
| Alarm lama berisiko tampil setelah berganti akun | Data alarm sebelumnya tidak terikat sesi | Identitas acak per sesi, pembatalan saat keluar atau login baru, pemeriksaan versi sebelum menampilkan dan membuka notifikasi. Status sesi dan indeks dikecualikan dari cadangan. |
| Gangguan jaringan dan restart | Pemulihan sebelumnya bergantung pada kelengkapan data lokal | Receiver memulihkan dari indeks setelah boot, perubahan waktu, zona, izin alarm dan pembaruan aplikasi. WorkManager mencoba sinkronisasi tertunda setelah kegagalan Beranda atau pembaruan aplikasi, maksimal lima upaya dengan syarat jaringan tersedia. |

## Database dan API

Migrasi 005 sudah diterapkan pada MySQL lokal melalui koneksi bawaan API. Jumlah kegiatan tetap 8 sebelum dan setelah migrasi. Kolom pengingat_menit bertipe SMALLINT UNSIGNED, boleh NULL. NULL memakai preferensi lama perangkat. Nilai eksplisit 0–1440 disimpan per item. Durasi awal berlaku untuk item baru dan kegiatan lama yang belum memiliki nilai eksplisit. Preferensi suara dan sakelar global digunakan bersama pada perangkat. Data alarm dibersihkan setiap pergantian sesi.

Untuk instalasi Laragon lain, buka phpMyAdmin, pilih database Planify, periksa migrasi 001–004 dan pastikan kolom kegiatan.pengingat_menit belum ada. Pilih Import, jalankan migrations/005_add_kegiatan_pengingat_menit.sql sekali sebelum menggunakan aplikasi baru. Periksa hasil melalui SHOW COLUMNS FROM kegiatan LIKE 'pengingat_menit'. Endpoint jadwal dan router sudah mendukung operasi yang dibutuhkan. Base URL sumber dan .env tetap.

## Berkas

Berkas Android yang diedit dalam tahap ini

- app/build.gradle.kts dan app/src/main/AndroidManifest.xml
- AktivitasUtama.kt, AktivitasKegiatan.kt, AktivitasJadwal.kt, AktivitasDetailKegiatan.kt
- AktivitasFormTambahKegiatan.kt, AktivitasFormTambahJadwal.kt
- AktivitasNotifikasiKegiatan.kt dan AktivitasPengaturanNotifikasi.kt
- data/PlanifyRepository.kt dan data/autentikasi/AuthRepository.kt
- inti/jaringan/ApiModels.kt, inti/sesi/SessionManager.kt
- inti/notifikasi/ReminderScheduler.kt dan inti/notifikasi/ReminderReceiver.kt
- res/layout/aktivitas_form_tambah_kegiatan.xml, aktivitas_form_tambah_jadwal.xml, aktivitas_pengaturan_notifikasi.xml
- res/xml/backup_rules.xml dan data_extraction_rules.xml

Berkas Android baru mencakup inti/notifikasi/ReminderTime.kt, app/src/test/java/com/example/planify/ReminderTimeTest.kt, app/src/androidTest/java/com/example/planify/ReminderUiTest.kt dan laporan ini. Perubahan lokal yang sudah ada pada ActivityToneSettings.kt dan aktivitas_notifikasi_kegiatan.xml dipertahankan. Perubahan AktivitasNotifikasiKegiatan.kt dilanjutkan dari versi lokal.

Backend yang diedit berada di C:\laragon\www\planify_api\kegiatan\kegiatan.php. Berkas baru berada di migrations\005_add_kegiatan_pengingat_menit.sql. Gambar lokal yang belum dilacak Git tetap ada.

## Panduan uji manual

Gunakan akun uji dan koneksi ke Laragon. Pastikan jam dan zona waktu HP sesuai. Daftar ini berisi langkah verifikasi, bukan klaim bahwa semua skenario sudah dijalankan.

1. Tambah kegiatan dari Beranda, pilih jam beberapa menit ke depan dan cek alarm tanpa membuka daftar.
2. Ulangi dari Kalender dan cocokkan tanggal.
3. Ulangi dari Kegiatan. Coba simpan dengan pengingat aktif tanpa jam dan periksa validasi.
4. Tambah jadwal dari Beranda. Pilih dua hari dan waktu mulai.
5. Geser tanggal dan waktu kegiatan. Pastikan waktu lama tidak menghasilkan notifikasi.
6. Hapus salah satu hari jadwal lalu ganti jam. Hanya hari tersisa yang boleh berbunyi.
7. Hapus kegiatan dan jadwal uji. Cek notifikasi aktif dan alarm tunda ikut hilang.
8. Tandai selesai dari Beranda, daftar dan teks status detail. Pastikan tidak ada alarm berikutnya.
9. Tandai selesai dari notifikasi lalu periksa status di server. Ulangi saat offline dan periksa pesan kegagalan.
10. Kembalikan menjadi Pending sebelum waktu mulai. Periksa pengingat terpasang lagi.
11. Buat kegiatan lima menit lagi dengan jeda sepuluh menit. Buka ulang beberapa kali. Harus muncul sekali.
12. Periksa jadwal beberapa hari setelah pemicu pertama dan pada minggu berikutnya.
13. Gunakan waktu 00.05 dengan jeda 15 menit. Pengingat semestinya muncul 23.50 hari sebelumnya.
14. Pratinjau dan simpan nada kustom. Buka ulang, uji suara lalu coba setelah sumber audio tidak tersedia.
15. Ubah getaran tiap jenis dan gunakan kedua tombol uji di Profil → Pengaturan Notifikasi.
16. Tolak izin notifikasi. Periksa status, lalu aktifkan kembali melalui pengaturan sistem.
17. Tolak akses alarm tepat waktu. Periksa status dan toleransi keterlambatan.
18. Restart, buka kunci, lalu uji tanpa membuka Planify. Ulangi setelah mengubah zona waktu.
19. Setelah sinkronisasi berhasil, putuskan jaringan, tutup dari recent apps dan matikan layar. Cek alarm lokal.
20. Keluar dan gunakan akun lain. Pastikan notifikasi akun lama hilang.
21. Buka halaman berbeda berulang kali. Bandingkan alarm Planify melalui adb shell dumpsys alarm.
22. Uji Ingatkan Lagi selama 5, 10, dan 15 menit. Pastikan pengulangan mingguan tetap ada.
23. Ketuk isi dan tombol detail. Cocokkan judul, ID, hari dan navigasi kembali.
24. Ubah sakelar dan waktu awal, tutup aplikasi, buka ulang lalu periksa hasil di formulir baru.

## Batas dan langkah berikutnya

- Android dapat menunda alarm fleksibel dan membatasi frekuensi saat Doze. Penghemat baterai vendor, kanal yang dibisukan dan mode Jangan Ganggu dapat memengaruhi hasil. Force stop bisa membatalkan alarm dan menahan broadcast hingga aplikasi dibuka kembali. Membuka dari recent apps berbeda dengan force stop.
- Perubahan dari perangkat lain baru terlihat setelah sinkronisasi berhasil. Penyelesaian memerlukan server. Jadwal yang ditunda secara eksplisit dapat berbunyi sesudah jam mulai.
- Saat memperbarui dari versi lama, buka aplikasi dengan koneksi tersedia satu kali. Alarm lama tidak memiliki identitas sesi yang terverifikasi dan diganti dari data server. Data yang sudah masuk indeks baru bisa dipulihkan secara lokal.
- Tahap berikutnya perlu pengujian instrumentasi untuk alarm, rotasi, izin dan pergantian sesi pada API 24, 31, 33 dan 37. Pertimbangkan sinkronisasi perubahan dari server bila penggunaan lintas perangkat dibutuhkan.

## Verifikasi

- PowerShell menjalankan Gradle Wrapper dengan assembleDebug, testDebugUnitTest dan lintDebug. Build dan tes berhasil. Karena folder keluaran lama tidak bisa dibersihkan Gradle di Windows, direktori app/build sebelumnya dipindah ke build/app-before-reminder-rebuild. APK yang baru untuk emulator berada di app/build/outputs/apk/debug/app-debug.apk.
- Total 11 tes JVM lulus tanpa kegagalan atau tes yang dilewati. Tujuh tes waktu mencakup pengiriman segera satu kali, tepat saat mulai, masukan tidak valid dan waktu lampau, lintas tahun, beberapa hari dan minggu berikutnya, perubahan zona dan jeda satu hari.
- Lint gagal dengan 1 error GestureBackNavigation di AktivitasInformasiPribadi.kt baris 171 dan 799 peringatan seluruh proyek. Error terdapat pada override onBackPressed yang sudah ada. Halaman di luar cakupan ini tidak diubah. Laporan ada di build/planify-device/reports/lint-results-debug.html.
- PHP Laragon 8.3.30 menerima sintaks kegiatan.php, jadwal.php dan router.php. Pemeriksaan kolom MySQL dan migrasi pada tabel sementara berhasil sebelum migrasi lokal.
- APK untuk HP ada di build/planify-device/outputs/apk/debug/app-debug.apk. Dibuat dengan target device dan URL Wi-Fi laptop http://192.168.0.8/planify_api/ sesuai pola start-planify.ps1. Jalankan ulang alur proyek saat alamat laptop berubah. APK dipasang dengan adb install -r tanpa menghapus data. HP API 37 membuka Beranda. Pemeriksaan awal menghitung tag termasuk riwayat. Setelah difilter khusus alarm aktif, ditemukan 22 entri untuk 11 waktu. Identitas alarm versi sebelumnya berbeda dari format URI baru. Pembersihan sekali saat migrasi memakai AlarmManager.cancelAll pada API 34 ke atas dan pencocokan ID lama pada API 24–33, kemudian memulihkan indeks.

- Setelah pembaruan APK di HP yang sama, ada 11 alarm aktif untuk 11 waktu yang berbeda. Setelah mengulang tes dan membuka kembali Beranda, tetap ada 11 alarm untuk 11 waktu. Hasil ini khusus data di perangkat tersebut.
- Injeksi ketukan ADB ditolak oleh Android. Tes instrumentasi ReminderUiTest dijalankan melalui AndroidJUnitRunner tanpa mengubah izin. Satu tes lulus sebelum dan sesudah perbaikan migrasi alarm. Tes membuka tiga Activity pengaturan dan memeriksa bahwa kedua tombol uji menghasilkan notifikasi aktif di NotificationManager. Notifikasi uji dibersihkan sesudah tes. Tes tidak memverifikasi bunyi, getaran fisik, susunan piksel, atau pemicu alarm terjadwal.
- Tidak ada perubahan data akun untuk pengujian CRUD. Skenario manual lain termasuk reboot, mode hemat daya, logout, perubahan izin, tunda dan penyelesaian melalui notifikasi belum diuji menyeluruh. Tidak ada commit atau push.


## Tahap 1.1 — Stabilisasi dan validasi

Tanggal: 31 Desember 2026. Pengujian perangkat memakai satu HP fisik V2026 / Android 11 (API 30) melalui USB ADB. Tidak ada emulator, reboot, perubahan izin aplikasi, perubahan zona waktu, atau penghapusan data aplikasi utama. Pengujian Doze dan mode hemat daya sementara sudah dipulihkan; low_power kembali 0 dan Doze tidak dipaksa aktif.

### Perubahan yang diterapkan

- Callback kembali pada halaman informasi pribadi memakai API modern AndroidX. Error lint GestureBackNavigation hilang.
- Pengambilan data Activity informasi pribadi memakai lifecycle terikat Activity.
- Daftar memakai DiffUtil untuk menerapkan perubahan item, dan filter hari pada jadwal memakai data lokal yang sudah dimuat. Navigasi kembali memicu pemuatan ulang; perubahan filter tidak memicu request API. Ini tidak membuat data lintas perangkat selalu real-time: perubahan di server/perangkat lain baru tampak sesudah sinkronisasi atau layar dimuat ulang.
- Worker sinkronisasi dibatasi oleh sesi pemilik dan revisi, memakai retry terbatas serta syarat jaringan.
- Indeks alarm membedakan item/waktu pemicu dan hanya membersihkan alarm yatim sesudah daftar lengkap berhasil dimuat.
- Jalur snooze menyimpan keadaan snooze yang sudah dibersihkan sebelum membuat notifikasi ulang. Ini mencegah tindakan pada notifikasi baru memakai state snooze lama.

### Lint

Perbandingan laporan sebelum dan sesudah Tahap 1.1:

| Tingkat/dampak | Kategori | Sebelum | Sesudah | Penilaian |
|---|---|---:|---:|---|
| Error | GestureBackNavigation | 1 | 0 | Diperbaiki dengan callback Android modern. |
| Rendah–menengah | UnusedAttribute, DiscouragedApi, ObsoleteSdkInt, UseCompatLoadingForDrawables | 39 | 6 | Sisa perlu ditinjau sesuai versi minimum dan API yang benar-benar dipakai. |
| Menengah | DisableBaselineAlignment, NotifyDataSetChanged, NestedWeights, Overdraw, TooManyViews, UseCompoundDrawables, VectorRaster | 76 | 63 | Potensi biaya render/layout atau pembaruan daftar. Belum ada bukti crash; prioritaskan item yang sering tampil di layar utama. |
| Aksesibilitas/kompatibilitas | Autofill, ContentDescription, LabelFor, RtlSymmetry | 34 | 34 | Perbaikan aksesibilitas dan layout RTL tetap diperlukan; umumnya bukan crash. |
| Teks/UI | HardcodedText, SetTextI18n, ButtonStyle | 563 | 563 | Mayoritas konsistensi lokalisasi dan gaya, risiko runtime rendah. |
| Pemeliharaan build | UseKtx, UnusedResources, GradleDependency, NewerVersionAvailable, UseTomlInstead, AndroidGradlePluginVersion | 87 | 88 | Risiko langsung rendah. Tinjau pembaruan secara terpisah agar kompatibilitas tidak berubah tanpa tes. |
| **Total warning** |  | **799** | **754** | Turun 45 warning; **0 error**. |

Satu peringatan tambahan pada grup pemeliharaan berasal dari hasil build baru; tidak ada error lint. Tidak dilakukan suppress atau menonaktifkan lint. Laporan final: `build/final11-usb/reports/lint-results-debug.html`.

### Hasil pengujian terverifikasi

| Pengujian | Hasil |
|---|---|
| assembleDebug, assembleDebugAndroidTest, testDebugUnitTest, lintDebug | Build sukses. 18 tes JVM lulus, 0 gagal, 0 dilewati. |
| ReminderUiTest di USB | Lulus; halaman pengaturan notifikasi dan notifikasi uji diperiksa. |
| CRUD kegiatan/jadwal melalui akun aktif dengan item sementara yang disetujui | Lulus pada rangkaian uji sebelumnya; item uji dibersihkan dan tidak ada perubahan pada data lama. |
| Snooze 5 menit | Lulus di USB: aksi “Ingatkan Lagi” memilih 5 menit, pengingat dijadwalkan, lalu notifikasi baru terdeteksi setelah kira-kira 304,6 detik. | Hasil diulang pada APK audit yang dibangun dari perubahan scheduler terakhir (1 tes lulus, 304,624 detik).
| Notifikasi ketika aplikasi di depan/belakang dan penghapusan dari recent apps | Instrumentasi pada paket audit lulus untuk skenario yang tersedia. Ini tidak sama dengan force-stop dari Settings. |
| Penghemat baterai | Pengujian sementara lulus; low_power dikembalikan ke 0. |
| Jaringan putus dan tersambung | Pemeriksaan sebelumnya menunjukkan indeks alarm tidak berubah selama koneksi API terputus; setelah koneksi dipulihkan aplikasi kembali memuat Beranda. Tidak menghapus atau mengubah item akun. |
| Regresi JVM terakhir | 3 DeadlineClassifier + 1 Example + 14 ReminderTime = 18 lulus. |

### Investigasi Doze dan AlarmManager

Kode menggunakan AlarmManager dengan PendingIntent eksplisit dan identitas per item/waktu. Pada Android API 30, jalur aplikasi tidak bergantung pada izin khusus SCHEDULE_EXACT_ALARM (izin tersebut menjadi syarat khusus mulai Android 12/API 31). Receiver melakukan validasi sesi/revisi sebelum menampilkan, dan pemulihan alarm dijalankan pada boot, perubahan waktu/zona, izin terkait, serta pembaruan aplikasi. Tidak ditemukan indikasi bahwa PendingIntent identik dipakai untuk dua kegiatan berbeda atau bahwa filter hari lokal memutasi jadwal server.

Tes notifikasi segera saat Doze lulus. Tes waktu mendatang saat Doze **tidak membuktikan notifikasi muncul**: observasi sistem menunjukkan expectedWhenElapsed alarm sekitar 5 menit 18 detik lebih lambat dari waktu pemicu ketika idle dipaksa. Ini selaras dengan penundaan/throttling AlarmManager ketika idle dan kemungkinan kebijakan vendor; pemanggilan exact-and-allow-while-idle bukan jaminan bahwa semua alarm berulang dapat dieksekusi tanpa batas selama Doze.

Ada faktor terpisah pada tes instrumentasi: Android melaporkan paket audit telah mencapai batas frekuensi notifikasi dan semua 5/5 notifikasinya dibisukan. Karena itu tidak munculnya notifikasi masa depan tidak dapat dipakai sendirian untuk menyimpulkan Receiver gagal. Temuan penundaan jadwal tetap nyata, tetapi akar sebab final antara kuota idle Android dan kebijakan OEM belum terisolasi. Tes ini tidak mengubah pengaturan notifikasi untuk menghindari batasan pengguna.

Pemeriksaan kode tidak menunjukkan proses polling alarm berulang. Receiver memakai kerja singkat dan sinkronisasi tertunda memakai WorkManager dengan batas retry. Sisa risiko baterai adalah jumlah alarm terpisah untuk banyak item dan batas OEM; indeks mencegah pemasangan ulang jika daftar tidak berubah. Alarm tepat waktu yang diizinkan pun tetap harus diuji pada API 31+ dan perangkat OEM sasaran.

### Belum diverifikasi / pekerjaan berikut

- Alarm masa depan melewati Doze dengan layar terkunci pada durasi yang representatif; hasil saat ini menunjukkan penundaan dan notifikasi dibisukan paket audit.
- Restart/boot dan pemulihan alarm sesudah reboot.
- Perubahan izin notifikasi/alarm tepat waktu, zona waktu/tanggal, dan pergantian akun penuh pada perangkat fisik.
- CRUD lengkap dengan alarm lama/duplikat untuk semua jalur UI; penghapusan item uji sebelumnya lulus, tetapi semua kombinasi tindakan notifikasi belum tervalidasi.
- Snooze 10/15 menit, aksi selesai dari notifikasi, jadwal mingguan yang melintasi tengah malam/minggu, dan beberapa reminder serentak di layar terkunci.
- Pemeriksaan manual sisa warning layout, aksesibilitas, serta inspeksi visual perangkat.

### Penilaian kesiapan

Layak melanjutkan **pekerjaan Tahap 2 secara terbatas** karena build, unit test, lint, CRUD yang diizinkan, dan snooze 5 menit telah terverifikasi. Belum layak menyatakan Tahap 1.1 selesai untuk rilis atau menganggap notifikasi Doze waktu mendatang andal: tunda alarm terlihat dan hasil tampilan notifikasi tercemar oleh pembisuan paket audit. Sebelum rilis, lakukan uji Doze bersih pada perangkat/API target tanpa mengubah izin pengguna, catat waktu Receiver benar-benar berjalan dan status kanal, lalu putuskan apakah perlu penyesuaian perilaku/edukasi pengguna.
