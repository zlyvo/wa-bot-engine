# WhatsApp Response

Aplikasi Android 8.0 ke atas untuk membalas pesan WhatsApp dan WhatsApp Business dari notifikasi. Aplikasi independen ini berjalan lokal tanpa izin internet.

## Unduh dan pakai

1. Masuk ke GitHub dan buka [Actions → Android APK](https://github.com/zlyvo/whatsapp-response/actions/workflows/android.yml). Pilih proses sukses untuk cabang main.
2. Di bagian Artifacts unduh WhatsApp-Response-debug dan ekstrak ZIP. APK debug ditandatangani untuk pengujian. Kunci dapat berubah antar-run sehingga pembaruan mungkin perlu mencopot versi sebelumnya dan menghapus data lokal.
3. Pasang APK dari sumber yang kamu percaya. Aktifkan notifikasi WhatsApp, termasuk isi pesan dan tindakan balas.
4. Di aplikasi, tambahkan kata kunci dan balasan. Pilih **Persis** untuk seluruh pesan atau **Mengandung** untuk potongan teks. Huruf besar dan kecil diabaikan. Aturan aktif pertama yang cocok dari atas ke bawah akan dipakai.
5. Ketuk **Buka akses notifikasi**. Izin ini memungkinkan Android memberikan notifikasi dari seluruh aplikasi. Aplikasi hanya memproses dua paket WhatsApp. Jika Android membatasi pengaturan ini, periksa informasi aplikasi dan kepercayaan sumber APK sebelum memberi izin.
6. Aktifkan sakelar utama. Aturan berlaku untuk semua chat pribadi dan grup di kedua aplikasi. Hindari kata kunci terlalu umum atau balasan yang memicu bot lain.
7. Atur jeda 1–86400 detik di Setelan. Nilai awal 30 detik per percakapan, termasuk seluruh anggota satu grup. Pesan selama jeda dilewati. Matikan sakelar atau cabut akses notifikasi untuk berhenti.

## Batasan dan privasi

Aplikasi memerlukan notifikasi MessagingStyle dengan identitas pengirim dan tindakan balas teks. Hanya pesan terakhir yang diperiksa. Pesan lama lebih dari dua menit, ringkasan, dan pesan tanpa pengirim dilewati. Chat yang sedang dibuka, dibisukan, atau disembunyikan Android mungkin tidak memunculkan notifikasi yang sesuai. Identitas chat bergantung pada metadata WhatsApp. Chat bernama sama dapat berbagi jeda jika pengenal unik tidak tersedia.

Riwayat menampilkan hingga 200 percobaan terbaru berisi waktu, aplikasi, kata kunci, dan status. Identitas chat dan pesan disimpan sebagai hash untuk pemeriksaan jeda dan duplikasi. Teks pesan masuk tidak disimpan. Catatan lebih dari tujuh hari dibersihkan saat percobaan berikutnya. Status diteruskan berarti tindakan balas sudah dipanggil, tanpa jaminan pesan diterima. Hapus data aplikasi untuk menghapus aturan dan riwayat.

## Build dengan GitHub

Workflow berjalan pada push ke main, pull request atau **Actions → Android APK → Run workflow**. Artifact tersedia 14 hari. Untuk mengunggah proyek dari ZIP, ekstrak dahulu. Melalui github.dev buka repo dengan izin tulis, unggah isi folder proyek langsung ke root termasuk folder tersembunyi .github dan gradle/wrapper, lalu commit dan push ke main. Pastikan .github/workflows/android.yml ikut terunggah. Jika folder tersembunyi tidak terlihat, buat file tersebut melalui **Add file → Create new file** dan salin isi YAML. Mengunggah ZIP saja tidak menjalankan workflow.

Build lokal opsional memakai JDK 17 dan Android SDK 35 dengan build-tools 35.0.0.

    bash gradlew testDebugUnitTest lintDebug assembleDebug

APK berada di app/build/outputs/apk/debug/app-debug.apk.

## Uji perangkat

Buat aturan persis “halo” dan aturan mengandung “harga”. Buka kembali aplikasi untuk memeriksa penyimpanan. Kirim pesan dari HP lain ke chat pribadi dan grup di kedua aplikasi. Pastikan satu balasan, tidak ada balasan untuk pesan sendiri, dan jeda berlaku per chat. Coba lagi setelah jeda, dengan sakelar mati, aturan dinonaktifkan, lalu izin dicabut. Periksa riwayat dan pergantian tema.
