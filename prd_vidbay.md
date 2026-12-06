# Product Requirements Document (PRD): LitePlay (Working Title)

| Atribut | Detail |
| :--- | :--- |
| **Nama Produk** | LitePlay (Working Title) |
| **Platform** | Android (Minimal Android 8.0 / API 26) |
| **Versi Dokumen** | v1.0 (MVP Draft) |
| **Target Utama** | Pemutar video lokal ultra-ringan, cepat, dan 100% bebas iklan |
| **Status** | Tahap Perencanaan Awal |

---

## 1. Latar Belakang & Pernyataan Masalah

Pemutar video bawaan pada banyak perangkat Android—terutama di ekosistem MIUI/HyperOS (Xiaomi)—sering mengalami *bloat* karena digabungkan dengan fitur *streaming* online, rekomendasi konten, dan iklan (*pop-up*, *banner*, hingga *splash ads*). Dampaknya, membuka file video lokal dari penyimpanan internal terasa lambat, memakan RAM berlebih, dan mengganggu kenyamanan menonton.

**Solusi:** Membangun aplikasi pemutar video Android khusus konten lokal (*offline-first*) yang didesain seminimalis mungkin. Fokus utamanya adalah waktu buka instan, konsumsi memori rendah, dukungan gestur modern, serta nol iklan dan nol pelacakan.

---

## 2. Tujuan & Metrik Keberhasilan

| Aspek | Target Metrik |
| :--- | :--- |
| **Kecepatan Buka (*Cold Start*)** | Kurang dari 800 ms hingga daftar video tampil |
| **Waktu Mulai Putar (*Time to First Frame*)** | Kurang dari 400 ms saat membuka video dari Galeri atau File Manager |
| **Ukuran Aplikasi (APK)** | Maksimal 10–15 MB |
| **Konsumsi RAM** | Di bawah 100 MB saat memutar video 1080p |
| **Gangguan & Privasi** | 0 iklan, 0 *tracker*, dan 0 permintaan izin internet di versi MVP |
| **Stabilitas** | *Crash-free sessions* minimal 99,5% |

---

## 3. Target Pengguna

* **Pengguna HP Xiaomi / OEM dengan *bloatware*:** Ingin mengganti pemutar video bawaan sebagai aplikasi *default* agar bebas iklan dan tidak berat.
* **Pengguna perangkat spesifikasi menengah ke bawah (*entry-level / mid-range*):** Membutuhkan pemutar video yang hemat RAM dan tidak memicu *thermal throttling* atau baterai cepat habis.
* **Pengguna utilitas murni:** Sering memutar rekaman layar, video materi belajar, film lokal, atau video kiriman WhatsApp/Telegram secara cepat tanpa distraksi.

---

## 4. Ruang Lingkup Fitur (Feature Scope)

### A. Fase 1 — MVP (Wajib Ada)

| Modul | Fitur | Deskripsi Fungsional |
| :--- | :--- | :--- |
| **Integrasi Sistem** | *Default Video Handler* | Menangkap *Android Intent* (`ACTION_VIEW`) sehingga video dari Galeri, File Manager, atau aplikasi chat bisa langsung diputar di LitePlay tanpa membuka menu utama. |
| **Perpustakaan Lokal** | Pemindaian Folder & Daftar Video | Membaca video lokal via *MediaStore* tanpa *scanning* manual yang berat. Mendukung tampilan per folder atau semua video, serta pengurutan (terbaru, nama, ukuran, durasi). |
| **Pemutar Inti** | Kontrol Pemutaran Dasar | *Play/Pause*, *seekbar* responsif dengan pratinjau waktu, *double tap* kiri/kanan untuk maju/mundur 10 detik, pengatur kecepatan putar (0.5x hingga 2.0x), dan tombol kunci layar (*screen lock*). |
| **Kontrol Gestur** | Gestur Layar | Geser vertikal sisi kiri untuk kecerahan layar, sisi kanan untuk volume, serta geser horizontal di tengah untuk *seeking* halus. |
| **Tampilan** | Orientasi & Rasio Layar | Otomatis menyesuaikan orientasi video (potret/lanskap), tombol rotasi manual, dan mode skala (*Fit*, *Fill/Crop*, *Stretch*). |
| **Dukungan Media** | Format & Subtitle | Mendukung kontainer umum (MP4, MKV, WebM, 3GP) dengan *Hardware Decoding* sebagai prioritas utama. Mendukung *subtitle* bawaan maupun file eksternal (`.srt`, `.vtt`). |
| **Kenyamanan** | *Resume Playback* | Menyimpan posisi waktu terakhir secara lokal sehingga video berdurasi panjang bisa dilanjutkan otomatis. |

### B. Fase 2 — Pengembangan Lanjutan (Post-MVP)
* **Picture-in-Picture (PiP):** Menonton video sambil membuka aplikasi lain.
* **Background Audio Play:** Memutar suara video saat layar dimatikan.
* **Pemilihan Track Audio:** Mengganti bahasa audio pada file MKV multi-track.
* **Tema Gelap Murni (AMOLED Black):** Menghemat baterai di layar OLED dan nyaman di mata.

### C. Di Luar Ruang Lingkup (*Anti-Goals*)
Untuk menjaga aplikasi tetap ringan, fitur berikut **sengaja tidak dimasukkan**:
* Tab rekomendasi, *feed* video pendek, atau integrasi *streaming* online.
* Fitur login, sinkronisasi *cloud*, atau akun pengguna.
* SDK iklan, *analytics* pihak ketiga, dan notifikasi promosi.

---

## 5. Alur Pengguna Utama (*Core User Flows*)

1. **Alur Buka Langsung (Paling Sering Digunakan):**
   Pengguna mengetuk video di File Manager / Galeri / WhatsApp → Sistem memanggil LitePlay via *Intent* → Video langsung terbuka dalam mode *fullscreen* dan mulai diputar → Pengguna menekan tombol *Back* → Kembali langsung ke aplikasi asal.
2. **Alur Jelajah dari Dalam Aplikasi:**
   Pengguna membuka ikon LitePlay → Tampil daftar folder video lokal (dimuat dari *cache* MediaStore) → Pilih folder → Pilih video → Masuk ke layar pemutar.

---

## 6. Persyaratan Non-Fungsional (NFR)

* **Efisiensi Baterai & Performa:** Wajib memprioritaskan *Hardware Acceleration* (MediaCodec bawaan Android) untuk mengurangi beban CPU dan menjaga suhu perangkat tetap rendah.
* **Privasi Ketat (*Zero Network*):** Aplikasi tidak mendeklarasikan izin `android.permission.INTERNET` di `AndroidManifest.xml` pada tahap MVP. Secara arsitektural, aplikasi tidak mungkin menarik iklan atau mengirim data keluar.
* **Kompatibilitas Penyimpanan:** Mengikuti standar *Scoped Storage* Android 11 ke atas (`READ_MEDIA_VIDEO` untuk Android 13 ke atas, dan `READ_EXTERNAL_STORAGE` untuk versi di bawahnya).
* **Desain UI Minimalis:** Menggunakan prinsip Material Design 3 yang bersih, minim animasi berat, dengan kontras tinggi agar kontrol mudah dijangkau satu tangan.

---

## 7. Arah Teknis Awal (*Technical Direction*)

* **Bahasa & Framework:** **Kotlin (Native Android)**. Dipilih dibanding *cross-platform* (Flutter/React Native) demi ukuran APK sekecil mungkin, *startup* paling cepat, dan kontrol penuh atas *lifecycle* media.
* **Media Engine:** **AndroidX Media3 (ExoPlayer)**. Modular, resmi didukung Google, ringan, mendukung *hardware decoding*, kontrol kecepatan, dan *subtitle* secara bawaan.
* **UI Toolkit:** **XML + ViewBinding** atau **Jetpack Compose** (dengan R8 *minification* dan *resource shrinking* aktif untuk memangkas ukuran APK).
* **Penyimpanan Lokal:** **Jetpack DataStore** untuk preferensi pengguna dan **Room** (opsional/ringan) untuk menyimpan posisi *resume playback*.

---

## 8. Risiko & Mitigasi

| Risiko | Dampak | Mitigasi |
| :--- | :--- | :--- |
| **Codec Audio/Video Tidak Didukung HW Decoder** (misal audio AC3/DTS pada file MKV) | Video tampil tanpa suara atau gagal putar | Tambahkan ekstensi *software decoder* ringan (seperti modul FFmpeg khusus audio di Media3) hanya untuk format yang tidak didukung perangkat, agar ukuran APK tetap terjaga. |
| **Manajemen Memori Agresif di MIUI/HyperOS** | Aplikasi mudah tertutup paksa saat berpindah aplikasi sebentar | Simpan *state* posisi video secara persisten di *callback* `onPause()` / `onStop()` agar video langsung lanjut mulus saat dibuka kembali. |
| **Perbedaan Perizinan Antar Versi Android** | Daftar video gagal dimuat di HP Android versi lama atau terbaru | Buat lapisan abstraksi izin yang mengecek level API secara dinamis, plus sediakan *file picker* sistem (SAF) sebagai cadangan. |