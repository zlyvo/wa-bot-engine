# WA Bot Engine 4.6

Balasan WhatsApp dan WhatsApp Business berupa teks lokal atau teks dari OpenAI-compatible, Google Gemini, atau Cloudflare Workers AI. Android 8 ke atas. Bahasa bawaan Inggris, tersedia Bahasa Indonesia di Settings → Language.

Di beranda, ketuk + untuk membuat aturan. Ketuk angka statistik untuk memfilter log. Setelah menguji koneksi, simpan konfigurasi langsung dari panel hasil.

Di Settings → Appearance, pilih satu dari delapan aksen atau buat warna kustom dengan kode HEX atau penggeser RGB. Bagian About memuat versi dan tautan resmi pembuat. Logs → Clear logs menghapus seluruh aktivitas, riwayat balasan, dan statistik setelah konfirmasi. Aturan, pengaturan, dan memori AI tetap tersimpan.

Di Settings → Reply watermark, ubah atau matikan tanda tangan bawaan `> Response by WA Bot Engine`. Balasan teks lokal dan AI memakai watermark ini. Aplikasi mengubah format Markdown dasar ke format WhatsApp, misalnya `**hai**` menjadi `*hai*`. Teks kode dipertahankan.

Semua layar mengizinkan tangkapan layar dan rekaman. Android dapat menampilkan pratinjau di aplikasi terbaru. Periksa isi layar sebelum membagikannya. Kunci API tetap disamarkan. Sakelar Service memutar dua nada singkat sesuai mode suara perangkat.

## Instalasi

Gunakan APK release yang ditandatangani. Saat pindah dari APK debug 4.0, ekspor konfigurasi di Settings, copot versi lama, instal 4.6, impor, lalu isi kembali kunci dan periksa izin. Mulai 4.1, instal APK berikutnya dengan sertifikat yang sama langsung di atas versi terpasang.

1. Di Home, izinkan akses notifikasi. Pastikan notifikasi WhatsApp aktif dan menampilkan isi pesan serta tombol balas.
2. Untuk balasan tetap, pilih Rules → Add rule → Local. Untuk AI, buka API → Add API.
3. Isi endpoint HTTPS dari penyedia tepercaya, misalnya `https://api.openai.com/v1/responses` atau `https://api.openai.com/v1/chat/completions`. Isi API key dan ID model yang tersedia di akun. Pilih effort **auto** untuk memakai bawaan model. Kolom System instruction opsional berlaku untuk semua aturan AI dan uji koneksi. Contoh instruksi adalah “Jawab dengan ramah dalam bahasa Indonesia, maksimal tiga kalimat.” Simpan instruksi bersama di halaman API. Test connection mengirim permintaan berbayar bila penyedia mengenakan biaya. Simpan.
   - Gemini memakai kunci Google AI Studio dan nama model seperti `gemini-2.5-flash`.
   - Cloudflare memakai Account ID 32 karakter, token Workers AI, dan nama model seperti `@cf/meta/llama-3.1-8b-instruct`.
   - Seret ≡ untuk mengurutkan API. Saat ada beberapa API, bot mencoba satu per satu hingga mendapat teks. Batas tiap percobaan 30 detik, umur pesan maksimal 2 menit. Pesan dan memori dapat diteruskan ke beberapa penyedia dan dikenai biaya. Pengiriman WhatsApp hanya dicoba sekali.
4. Pilih API → Create rule. Contoh bawaan memakai awalan `.ai`. Pilih chat pribadi, grup, dan filter kontak. Simpan untuk menghubungkan aturan ke API. Saat aturan aktif, teks yang cocok dikirim ke API tersebut.
5. Aktifkan Service di Home. Titik berdenyut menunjukkan listener aktif. Coba kirim `.ai Apa itu Kotlin?` dari HP lain. Jika memori dan instruksi sistem kosong, hanya pertanyaannya yang dikirim. Jeda bawaan per chat 3 detik.

Untuk mengatur pembatasan latar belakang buka Settings → Disable battery optimization. Pilih Semua aplikasi → WA Bot Engine → Jangan optimalkan. Nama menu berbeda antarperangkat. Status diperbarui saat kembali ke aplikasi. Menonaktifkan optimasi bisa meningkatkan penggunaan baterai.

## Batasan dan privasi

- Balasan langsung berupa teks hingga 4096 karakter.
- Versi 4.2 menghapus daftar pengecualian grup global. Grup yang dulu dikecualikan dapat menerima balasan jika sesuai dengan aturan aktif. Pilihan Groups pada setiap aturan tetap berlaku.
- Settings → AI conversation memory menyimpan konteks terenkripsi jika diaktifkan. Maksimum 6 pasang pertanyaan dan jawaban AI yang diteruskan per percakapan, masing-masing dipotong hingga 2048 karakter, untuk 40 percakapan terbaru. Konteks berusia lebih dari 24 jam tidak digunakan dan dibersihkan saat startup atau penulisan berikutnya. Semua anggota satu grup berbagi konteks. Memori ikut dikirim pada permintaan berikutnya dan dapat menambah biaya. Nonaktifkan untuk menghapusnya. Perubahan daftar penyedia menghapus memori. Mengubah urutan saja mempertahankannya.
- Tanpa identitas percakapan yang cukup jelas, bot bekerja tanpa memori (MEMORY_NO_ID). Memori percakapan tidak ikut diekspor.
- Tanpa notifikasi yang bisa dibalas, bot melewati pesan. DISPATCHED hanya berarti aksi telah diteruskan ke Android. Periksa kompatibilitas WhatsApp pada HP sendiri.
- API key disimpan terenkripsi. Hindari memasukkan rahasia ke URL atau aturan. Ekspor mencakup semua kunci, prioritas API, instruksi, aturan, dan filter. Berkas dienkripsi dengan AES-GCM dan sandi minimal 8 karakter. Sandi tidak bisa dipulihkan. Simpan berkas dan sandi secara terpisah.
- Impor terenkripsi mengganti daftar API dan instruksi, menonaktifkan aturan AI lama, serta menyalin aturan dalam keadaan nonaktif. Periksa sebelum mengaktifkan. Untuk berkas versi lama kosongkan sandi, masukkan kembali kunci dan tautkan aturan AI.

## Build and release

Use JDK 17 and Android SDK 35. The second command requires a device or emulator.

```sh
bash gradlew testDebugUnitTest lintDebug assembleRelease
bash gradlew connectedDebugAndroidTest
```

The Android APK workflow tests pushes to main and pull requests. Increment versionCode and versionName for each release. Configure WA_BOT_SIGNING as a private GitHub Actions secret for signing. Keep a private backup and never commit this secret. Only a signed build with the expected certificate can be published automatically after both test jobs pass. Unsigned artifacts cannot be installed directly.
