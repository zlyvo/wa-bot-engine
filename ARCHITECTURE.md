# WA Bot Engine 4.1

NotificationAdapter memfilter paket dan notifikasi ringkasan. ReplyService mencatat sidik pesan di Room, mengurutkan antrean per percakapan, lalu memeriksa aturan, izin pengguna, prioritas, dan jeda. Perubahan status layanan membatalkan antrean. PendingIntent hanya berada di memori.

Aturan lokal langsung menghasilkan teks. Aturan AI terikat pada hash URL tujuan yang disetujui. HttpEngine mengirim satu permintaan JSON melalui HTTPS dengan Bearer token, tanpa mengikuti redirect. Endpoint /responses menggunakan input dan reasoning.effort. Chat Completions menggunakan messages dan reasoning_effort. Auto menghilangkan parameter effort. Hanya teks asisten yang diambil dari respons hingga 1 MiB. Kegagalan dicatat tanpa isi pesan atau isi respons.

Sebelum dispatch, layanan memeriksa ulang aturan, konfigurasi dan status. RemoteInputTextSender meneruskan jawaban sebagai satu teks melalui aksi balas notifikasi asal.

Vault mengenkripsi satu konfigurasi DataStore dengan AES-GCM dan Android Keystore. Backup mempunyai model terpisah tanpa API key. Migrasi Room 3 ke 4 menonaktifkan tautan API lama. BotApp membersihkan konfigurasi dan cache usang saat startup.

Compose memakai Material 3 dan Navigation. ApiViewModel menangani pengeditan dan uji koneksi. Indikator layanan mengikuti akses notifikasi, koneksi listener, pilihan paket, dan antrean.

Filter nama grup global dijalankan sebelum pencatatan pesan dan pemilihan aturan. Memori opsional menggunakan identitas stabil dari notifikasi, profil Android, paket, jenis chat, dan endpoint. Hanya permintaan AI dengan dispatch berhasil yang masuk riwayat terenkripsi di Vault. Chat Completions menerima messages dan Responses menerima input dengan urutan peran user dan assistant.
