# Alur Aplikasi Planify

Dokumen ini mencatat perilaku yang terlihat di source saat ini. Keberadaan layar tidak selalu berarti alurnya sudah tersambung ke backend.

## Pembukaan, login, dan sesi

```mermaid
flowchart TD
    A[AktivitasPembuka] --> B{Token lokal tersedia?}
    B -- Tidak --> C[AktivitasMasuk]
    B -- Ya --> D[PHP API GET /me]
    D -- sukses --> E[AktivitasUtama]
    D -- 401 --> F[Hapus token] --> C
    D -- jaringan/API tidak tersedia --> C
    C -- Login PHP sukses --> G[Simpan token di SessionManager] --> E
    C --> H[AktivitasDaftar / Lupa sandi]
    H --> I[PengelolaAutentikasi Firebase]
```

`SessionManager` menyimpan bearer token terenkripsi AES-GCM dengan Android Keystore dan SharedPreferences. `AuthInterceptor` menambahkan bearer token hanya untuk origin API yang sama. `AktivitasMasuk` mengirim login melalui `data.autentikasi.AuthRepository`; splash memverifikasi sesi menggunakan `GET /me`. Saat sesi tak dapat diverifikasi karena jaringan/API, token dipertahankan, tetapi pengguna tetap diarahkan ke login.

`PengelolaAutentikasi` memakai Firebase Auth untuk registrasi, reset/kirim email, verifikasi kode OTP, dan pengaturan sandi sesuai fungsi yang ada. Login PHP terpisah dari Firebase. Logout perlu ditelusuri di UI profil; jangan menganggap logout satu sistem otomatis mengakhiri sistem lain.

## Navigasi utama

Manifest mendaftarkan `AktivitasPembuka` sebagai launcher dan Activity lain memakai nama class relatif terhadap namespace. Navigasi menggunakan Intent eksplisit. `AktivitasUtama` adalah host beranda; Activity fitur memiliki handler bottom navigation sendiri untuk berpindah ke beranda, catatan, jadwal, kegiatan, kalender, atau profil. Karena Activity masih berada di package root, nama class Intent dan manifest saat ini tetap valid.

## Fitur dan data

| Fitur | Activity / tampilan / adapter | Model dan sumber data saat ini |
|---|---|---|
| Catatan | `AktivitasCatatan`, `AktivitasFormTambahCatatan`, `AdaptorCatatan`, `LayarCatatan` | `ModelCatatan`; periksa implementasi lokal di Activity/layar. Tidak ditemukan kelas API catatan khusus |
| Jadwal | `AktivitasJadwal`, `AktivitasFormTambahJadwal`, `AktivitasNotifikasiJadwal` | Belum ada repository/API jadwal khusus; konfigurasi pengingat ditangani layar terkait |
| Kegiatan | `AktivitasKegiatan`, `AktivitasFormTambahKegiatan`, `AktivitasNotifikasiKegiatan`, `AdaptorKegiatan`, `LayarKegiatan` | `ModelKegiatan`; belum ada repository/API kegiatan khusus |
| Kalender | `AktivitasKalender`, `AdaptorKalender`, `LayarKalender` | `ModelTanggal`; tampilkan tanggal, tidak ditemukan integrasi API peristiwa |
| Beranda | `AktivitasUtama`, `LayarBeranda` | UI ringkasan/navigasi; belum dipetakan ke repository backend fitur |
| Profil | `AktivitasProfil`, `AktivitasInformasiPribadi`, `LayarProfil` | belum ada profile repository API terpisah |
| Pengaturan | `AktivitasBahasa`, `AktivitasTampilan`, `AktivitasPengaturanNotifikasi` | preferensi lokal/UI; verifikasi penyimpanan per layar sebelum menyebut persisted |

Form catatan/jadwal/kegiatan membuka Activity form masing-masing. Adapter mengikat item ke XML item; model membawa nilai untuk item. Perubahan, hapus, validasi, dan persistence perlu dilihat per handler dan tidak diasumsikan seragam.

## Pemetaan layout utama

Setiap Activity memakai ViewBinding dari layout dengan nama yang sesuai:
`AktivitasMasuk` → `aktivitas_masuk.xml`; `AktivitasDaftar` → `aktivitas_daftar.xml`; `AktivitasPembuka` → `aktivitas_pembuka.xml`; `AktivitasUtama` → `aktivitas_beranda.xml`; Activity catatan/jadwal/kegiatan/kalender/profil → layout bernama `aktivitas_catatan`, `aktivitas_jadwal`, `aktivitas_kegiatan`, `aktivitas_kalender`, `aktivitas_profil`; form tambah memakai tiga layout `aktivitas_form_tambah_*.xml`.

Item daftar terikat melalui layout `item_kartu_catatan.xml`, `item_kartu_kegiatan.xml`, dan `item_tanggal_kalender.xml`; `bottom_sheet_tambah_baru.xml` dipakai sebagai komponen aksi tambah jika dipanggil Activity terkait. XML mengatur susunan dan gaya; Activity mengatur interaksi; adapter mengikat daftar; model/API menyediakan data.
