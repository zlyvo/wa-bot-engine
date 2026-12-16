# Arsitektur WA Bot Engine

Aplikasi satu proses, minSdk 26. Hilt menyediakan dependensi ke Activity, ViewModel dan NotificationListenerService. Compose mengamati Flow dari Room dan DataStore. UI tidak diperlukan untuk menjalankan bot.

- Adapter Android menyaring dua paket WhatsApp dan notifikasi ringkasan, mengekstrak pesan serta kapabilitas balas yang hanya valid di memori.
- Domain memeriksa duplikasi, filter, pemicu, prioritas dan jeda sebelum meminta jaringan. Antrean menjaga urutan per percakapan. Pembatalan menghentikan pekerjaan yang belum dikirim.
- Definisi profil dan tindakan bertipe diserialisasi dengan kotlinx.serialization. Kredensial dienkripsi AES-GCM memakai Android Keystore dan terpisah dari definisi. Host dikunci ke konfigurasi. Masukan pesan hanya mengisi nilai.
- Fetch manual memakai klien OkHttp dan pemetaan JSON yang sama dengan bot. Tidak ada evaluasi kode, pengalihan lintas host, atau percobaan ulang otomatis. Balasan dinamis hanya mengambil field yang dipilih atau template eksplisit.
- Pengirim teks membungkus RemoteInput dan PendingIntent. Dispatched berarti Android menerima panggilan. Bukti penerimaan pesan tidak tersedia. Catatan deduplikasi disimpan sebelum efek eksternal. Setelah proses mati, pekerjaan tertunda tidak diputar ulang.
- Log menyimpan kategori, waktu dan pengenal konfigurasi. Jangan menulis isi notifikasi, header, token, URL lengkap atau hasil API ke log. WorkManager tidak dipakai untuk membalas notifikasi real-time.

## Perubahan versi 3

Katalog mengambil GET dari koleksi Neoxr, menyaring entri error dan menyediakan snapshot saat offline. RequestFactory memvalidasi path, menetapkan origin tetap dan menambahkan satu parameter apikey dari Vault. Profil sebelum versi 3 harus diikat ulang. Kunci lama tidak dipindahkan secara otomatis.

MediaQueue menyiapkan file secara serial di cache khusus. Unduhan CDN menggunakan klien terpisah, pembatasan DNS, HTTPS tanpa redirect dan tanpa kunci API. File diperiksa dari signature dan ukuran. Pengguna memulai ACTION_SEND melalui FileProvider dari Beranda. Status READY_TO_SHARE menyatakan file siap, tanpa klaim bahwa file sudah dikirim. Antrean ini berada di memori dan dibatasi 20 item.

Compose menggunakan tema monokrom dan font OFL. Bahasa tersimpan di DataStore. Editor layar penuh memiliki area konten bergulir dan kontrol terpisah agar dapat digunakan dengan keyboard terbuka.
