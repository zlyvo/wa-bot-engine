# WA Bot Engine 4.5

Balasan WhatsApp dan WhatsApp Business berupa teks lokal atau teks dari satu layanan kompatibel OpenAI. Android 8 ke atas. Bahasa bawaan Inggris, tersedia Bahasa Indonesia di Settings → Language.

Di beranda, ketuk + untuk membuat aturan. Ketuk angka statistik untuk memfilter log. Setelah menguji koneksi, simpan konfigurasi langsung dari panel hasil.

Di Settings → Appearance, pilih satu dari delapan aksen atau buat warna kustom dengan kode HEX atau penggeser RGB. Bagian About memuat versi dan tautan resmi pembuat. Logs → Clear logs menghapus seluruh aktivitas, riwayat balasan, dan statistik setelah konfirmasi. Aturan, pengaturan, dan memori AI tetap tersimpan.

Di Settings → Reply watermark, ubah atau matikan tanda tangan bawaan `> Response by WA Bot Engine`. Balasan teks lokal dan AI memakai watermark ini. Aplikasi mengubah format Markdown dasar ke format WhatsApp, misalnya `**hai**` menjadi `*hai*`. Teks kode dipertahankan.

Semua layar mengizinkan tangkapan layar dan rekaman. Android dapat menampilkan pratinjau di aplikasi terbaru. Periksa isi layar sebelum membagikannya. Kunci API tetap disamarkan. Sakelar Service memutar dua nada singkat sesuai mode suara perangkat.

## Instalasi

Gunakan APK release yang ditandatangani. Saat pindah dari APK debug 4.0, ekspor konfigurasi di Settings, copot versi lama, instal 4.5, impor, lalu isi kembali kunci dan periksa izin. Mulai 4.1, instal APK berikutnya dengan sertifikat yang sama langsung di atas versi terpasang.

1. Di Home, izinkan akses notifikasi. Pastikan notifikasi WhatsApp aktif dan menampilkan isi pesan serta tombol balas.
2. Untuk balasan tetap, pilih Rules → Add rule → Local text. Untuk AI, buka API → Configure API.
3. Isi endpoint HTTPS dari penyedia tepercaya, misalnya `https://api.openai.com/v1/responses` atau `https://api.openai.com/v1/chat/completions`. Isi API key dan ID model yang tersedia di akun. Pilih effort **auto** untuk memakai bawaan model. Kolom System instruction opsional berlaku untuk semua aturan AI dan uji koneksi. Contoh instruksi adalah “Jawab dengan ramah dalam bahasa Indonesia, maksimal tiga kalimat.” Instruksi disimpan terenkripsi dan tidak ikut diekspor. Test connection mengirim permintaan berbayar bila penyedia mengenakan biaya. Simpan.
4. Pilih API → Create rule. Contoh bawaan memakai awalan `.ai`. Pilih chat pribadi, grup, dan filter kontak. Simpan untuk menghubungkan aturan ke API. Saat aturan aktif, teks yang cocok dikirim ke API tersebut.
5. Aktifkan Service di Home. Titik berdenyut menunjukkan listener aktif. Coba kirim `.ai Apa itu Kotlin?` dari HP lain. Jika memori dan instruksi sistem kosong, hanya pertanyaannya yang dikirim. Jeda bawaan per chat 3 detik.

Untuk mengatur pembatasan latar belakang buka Settings → Disable battery optimization. Pilih Semua aplikasi → WA Bot Engine → Jangan optimalkan. Nama menu berbeda antarperangkat. Status diperbarui saat kembali ke aplikasi. Menonaktifkan optimasi bisa meningkatkan penggunaan baterai.

## Batasan dan privasi

- Balasan langsung berupa teks hingga 4096 karakter.
- Versi 4.2 menghapus daftar pengecualian grup global. Grup yang dulu dikecualikan dapat menerima balasan jika sesuai dengan aturan aktif. Pilihan Groups pada setiap aturan tetap berlaku.
- Settings → AI conversation memory menyimpan konteks terenkripsi jika diaktifkan. Maksimum 6 pasang pertanyaan dan jawaban AI yang diteruskan per percakapan, masing-masing dipotong hingga 2048 karakter, untuk 40 percakapan terbaru. Konteks berusia lebih dari 24 jam tidak digunakan dan dibersihkan saat startup atau penulisan berikutnya. Semua anggota satu grup berbagi konteks. Memori ikut dikirim pada permintaan berikutnya dan dapat menambah biaya. Nonaktifkan untuk menghapusnya. Menyimpan ulang koneksi juga menghapus memori.
- Tanpa identitas percakapan yang cukup jelas, bot bekerja tanpa memori (MEMORY_NO_ID). Memori percakapan tidak ikut diekspor.
- Tanpa notifikasi yang bisa dibalas, bot melewati pesan. DISPATCHED hanya berarti aksi telah diteruskan ke Android. Periksa kompatibilitas WhatsApp pada HP sendiri.
- API key disimpan terenkripsi. Hindari memasukkan rahasia ke URL atau aturan. Ekspor menyertakan endpoint, model, effort, aturan, dan filter kontak. Simpan berkas secara pribadi. Kunci, riwayat, dan persetujuan tidak disertakan.
- Impor membuat salinan aturan nonaktif. Konfigurasi koneksi diimpor jika belum ada koneksi. Masukkan kembali kunci dan tinjau aturan sebelum mengaktifkannya. Aturan API versi lama perlu dihubungkan ulang. Pengaturan jeda yang sudah disimpan tetap berlaku.

## Build

Pemilik repositori perlu menyimpan isi berkas privat WA_BOT_SIGNING.txt satu kali di Settings → Secrets and variables → Actions → New repository secret dengan nama WA_BOT_SIGNING. Jangan unggah berkas ini ke repositori atau bagikan isinya. Simpan cadangan privat. Tanpa secret, CI hanya menghasilkan artefak unsigned yang belum bisa dipasang. Setelah secret terpasang, jalankan ulang workflow Android APK pada main.

Gunakan applicationId yang sama, naikkan versionCode untuk setiap rilis, dan pertahankan kunci privat. Skrip penandatanganan memeriksa sidik sertifikat sebelum publikasi. Untuk build lokal gunakan JDK 17 dan Android SDK 35.

```sh
bash gradlew testDebugUnitTest lintDebug assembleRelease
bash gradlew connectedDebugAndroidTest
```

Perintah kedua memerlukan emulator atau perangkat Android.
