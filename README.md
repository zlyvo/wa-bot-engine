# WA Bot Engine

Bot teks native Android 8+ untuk WhatsApp dan WhatsApp Business. Tidak memerlukan root, QR, server penghubung atau Android Studio. Aplikasi independen ini tidak berafiliasi dengan WhatsApp.

## Instalasi

Masuk GitHub dan buka [Actions](https://github.com/zlyvo/whatsapp-response/actions/workflows/android.yml). Pilih run sukses pada main, unduh artifact debug dan ekstrak APK. Pasang hanya dari sumber tepercaya. Jika kunci debug berubah, Android dapat meminta uninstall yang menghapus data. Migrasi data memerlukan tanda tangan yang sama.

Aktifkan notifikasi WhatsApp dengan isi pesan dan aksi balas. Buka Dashboard, beri akses notifikasi dan buat aturan sebelum mengaktifkan bot. Android memberi listener akses luas. Bot hanya memproses dua paket WhatsApp. Gunakan izin dan API sesuai persetujuan peserta chat dan ketentuan layanan.

## Pengembangan

JDK 17, SDK dan build tools 35, Gradle Wrapper. Jalankan `bash gradlew testDebugUnitTest lintDebug assembleDebug`. Hasil berada di `app/build/outputs/apk/debug/app-debug.apk`. Push ke main, PR dan pemicu manual menjalankan CI. Lihat [arsitektur](ARCHITECTURE.md) dan [rencana](DEVELOPMENT_PLAN.md).

## Membuat bot teks

1. Buka **API → Profil API baru**. Isi nama dan Base URL HTTPS. Host harus tetap. Pisahkan endpoint dan query. Contoh format untuk layanan milikmu adalah `https://api.example.org` dengan endpoint `/api/chat`. Alamat ini hanya ilustrasi.
2. Untuk POST pilih JSON dan isi `{"prompt":"{{args}}","user":"{{sender}}"}`. Untuk GET masukkan query seperti `q={{args}}`. Parameter path `id={{args.0}}` mengisi `/produk/{id}`. Header, query, path, form, multipart teks dan autentikasi CUSTOM memakai satu pasangan nama=nilai per baris. BASIC memakai pengguna:kata_sandi.
3. Masukkan token hanya lewat Autentikasi. Profil dan rahasia disimpan secara terpisah dan dienkripsi dengan Android Keystore. Salinan profil dinonaktifkan dan tidak menyalin kolom autentikasi. Hindari kredensial dalam URL, body atau header biasa.
4. Di **Uji API**, masukkan perintah `.ai` dan pesan contoh `.ai Halo`. **Fetch API** mengirim permintaan nyata yang mungkin berbayar atau mengubah data. Jangan gunakan pesan pribadi saat menguji. Respons mentah dapat berisi informasi sensitif. Header nonstandar disamarkan. Tes tidak mengirim WhatsApp.
5. Untuk respons `{"data":{"answer":"Halo!"}}`, buka data dan pilih answer. Tab **Balasan** akan berisi `$.data.answer`. Pilihan mendukung array seperti `$.data.items[0].url`. Gunakan TEMPLATE untuk `Halo {{sender}}, {{response.data.answer}}`, STATIC_TEXT untuk teks biasa dan PLAIN_TEXT untuk respons mentah. Maksimal 10 tindakan, 4096 karakter per teks. Pilih aksi awal, urutan, jeda dan perilaku jika gagal. Tindakan awal selalu berjalan sebelum Fetch.
6. Simpan, lalu tekan **Hubungkan perintah** pada profil. Pilih Awalan dan isi `.ai`. Atur chat, daftar kontak, prioritas dan jeda. Aturan yang mengirim data ke API memerlukan persetujuan. **Aturan → Tambah aturan** juga mendukung balasan lokal tanpa jaringan.
7. Aktifkan bot pada Beranda. Kirim dari HP lain dan lihat Log. INCOMING menandai pesan baru, MATCH adalah aturan terpilih, HTTP menunjukkan kode respons. DISPATCHED berarti tindakan Android dijalankan. Tidak ada bukti bahwa penerima menerima balasan. NO_REPLY berarti tidak ada tindakan balas. Matikan bot untuk membatalkan antrean otomatis. Fetch manual punya tombol pembatalan sendiri.

## Batas dan privasi

- Prioritas terbesar dahulu, kemudian urutan pembuatan. Regex memakai RE2. Blokir mengalahkan izin. Nama tampilan tidak unik. Nomor hanya tersedia jika diberikan WhatsApp. Variabel nomor dan grup yang tidak tersedia menjadi kosong.
- Listener memerlukan notifikasi baru dan izin Android. Ringkasan dan pesan lama dilewati. Pesan pada obrolan terbuka atau dibisukan dapat tidak muncul. Fallback notifikasi lama memiliki informasi grup dan identitas terbatas.
- Templating hanya mengisi nilai, termasuk segmen path pada base URL. URL harus HTTPS tanpa query tertanam. Permintaan tidak mengikuti redirect. Timeout 1–120 detik. Respons maksimum 1 MiB. Hindari API yang mengembalikan kredensial dalam respons.
- Antrean berupa 1–5 jalur FIFO. Maksimum 30 pemicu per menit per layanan. Jeda per chat berlaku mulai percobaan dan bisa diganti tiap aturan. Pembatalan tidak bisa menarik kembali permintaan yang sudah diterima API. Mesin tidak memutar ulang pekerjaan setelah proses mati.
- Log lokal mencatat waktu, nama aturan, status dan hash untuk deduplikasi. Pembersihan terjadi saat ada aktivitas listener. Pesan dan respons tidak diarsipkan. Hindari nama aturan berisi informasi pribadi. Setelan menyediakan penghapusan semua data.
- Versi ini berfokus pada MVP teks. Media, PTT, stiker, Accessibility dan transfer konfigurasi belum tersedia. Belum ada pengujian penerimaan di WhatsApp asli. Gunakan layanan yang diizinkan dan hormati privasi penerima.

## Uji perangkat

CI menjalankan tes JVM termasuk MockWebServer, Android Lint, dan job emulator Android 13 dengan notifikasi sintetis, Compose dan Keystore. Untuk menjalankan tes instrumentasi sendiri gunakan `bash gradlew connectedDebugAndroidTest` pada emulator kosong.

Di perangkat asli uji chat pribadi dan grup di kedua paket, pesan bersamaan, notifikasi diperbarui, balasan sendiri, izin dicabut, HP terkunci, pemutusan jaringan, sakelar mati selama Fetch, serta membuka ulang setelah proses dihentikan. Pastikan hanya pesan yang disetujui diteruskan dan tidak ada balasan ganda.
