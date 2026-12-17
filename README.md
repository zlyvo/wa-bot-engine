# WA Bot Engine 4.0

Balasan WhatsApp dan WhatsApp Business berupa teks lokal atau teks dari satu layanan kompatibel OpenAI. Android 8 ke atas. Bahasa bawaan Inggris, tersedia Bahasa Indonesia di Settings → Language.

## Instalasi

Unduh **WA-Bot-Engine-v4.0-debug** dari [GitHub Actions](https://github.com/zlyvo/whatsapp-response/actions/workflows/android.yml), ekstrak ZIP lalu pasang APK. Setiap runner dapat memakai sertifikat debug berbeda. Ekspor konfigurasi lewat Settings di versi lama sebelum mencopot aplikasi jika Android menolak pembaruan.

1. Di Home, izinkan akses notifikasi. Pastikan notifikasi WhatsApp aktif dan menampilkan isi pesan serta tombol balas.
2. Untuk balasan tetap, pilih Rules → Add rule → Local text. Untuk AI, buka API → Configure API.
3. Isi endpoint HTTPS dari penyedia tepercaya, misalnya `https://api.openai.com/v1/responses` atau `https://api.openai.com/v1/chat/completions`. Isi API key dan ID model yang tersedia di akun. Pilih effort **auto** untuk memakai bawaan model. Test connection mengirim permintaan berbayar bila penyedia mengenakan biaya. Simpan.
4. Pilih API → Create rule. Contoh bawaan memakai awalan `.ai`. Pilih chat pribadi, grup, dan filter kontak. Setujui pengiriman teks yang cocok lalu simpan aturan.
5. Aktifkan Auto reply di Home. Titik berdenyut menunjukkan listener aktif. Coba kirim `.ai Apa itu Kotlin?` dari HP lain. Hanya pertanyaannya dikirim ke API. Jeda bawaan per chat 3 detik.

## Batasan dan privasi

- Balasan diawali kutipan teks dengan tanda `>` (hingga 180 karakter). Android RemoteInput tidak memberikan ID pesan untuk membuat kutipan WhatsApp yang dapat diketuk. Balasan dibatasi 4096 karakter. Aplikasi tidak mengunduh atau mengirim lampiran.
- Tanpa notifikasi yang bisa dibalas, bot melewati pesan. DISPATCHED hanya berarti aksi telah diteruskan ke Android. Periksa kompatibilitas WhatsApp pada HP sendiri.
- API key disimpan terenkripsi. Hindari memasukkan rahasia ke URL atau aturan. Ekspor menyertakan endpoint, model, effort, aturan, dan filter kontak. Simpan berkas secara pribadi. Kunci, riwayat, dan persetujuan tidak disertakan.
- Impor membuat salinan aturan nonaktif. Konfigurasi koneksi diimpor jika belum ada koneksi. Masukkan kembali kunci dan periksa persetujuan. Aturan API versi lama perlu dihubungkan ulang. Pengaturan jeda yang sudah disimpan tetap berlaku.

## Build

GitHub Actions membuat APK pada push ke main. Untuk build lokal gunakan JDK 17 dan Android SDK 35.

```sh
bash gradlew testDebugUnitTest lintDebug assembleDebug
bash gradlew connectedDebugAndroidTest
```

Perintah kedua memerlukan emulator atau perangkat Android.
