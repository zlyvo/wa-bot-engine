# WA Bot Engine • rencana pengembangan

Baseline d843a12 adalah aplikasi Android Kotlin yang sudah mempunyai balasan lokal, Room v1, DataStore dan workflow APK. Pertahankan applicationId, aturan, tema dan jeda. Jangan mereset database saat upgrade.

1. Fondasi. Tambahkan Hilt, ViewModel, navigasi Compose dan dasbor status izin. Jalankan unit test dan assembleDebug.
2. Teks. Pisahkan parser, antrean, pemilih aturan, pencatatan dan pengirim. Migrasikan Room, cegah pengulangan sebelum efek eksternal, uji filter dan prioritas. Pertahankan template lokal.
3. MVP API. Gunakan mesin HTTP bersama untuk Fetch dan bot, kredensial Keystore, pohon JSON, aturan bertaut profil serta urutan tindakan teks. Uji MockWebServer, escaping, path, autentikasi, kegagalan dan lint. Terbitkan APK lewat CI.
4. Modul media terpisah setelah verifikasi MVP di HP. Gunakan unduhan streaming terbatas, pemeriksaan MIME dan signature, FileProvider dan konfirmasi penerima lewat ACTION_SEND. Jangan membuka WhatsApp dari latar belakang secara paksa. Accessibility hanya untuk eksperimen opt-in dengan verifikasi identitas dan timeout.
5. Lanjutan. Uji fallback audio dan gambar untuk PTT/stiker, pengelolaan cache dan transfer konfigurasi tanpa rahasia. Jangan ulang pengiriman yang statusnya ambigu.
6. Validasi. Uji Compose, upgrade dengan tanda tangan sama, pemutusan listener, penghentian proses, pesan bertumpuk, layar terkunci serta WhatsApp reguler dan Business di HP. Ulangi pengujian setiap rilis.

Risiko utama meliputi metadata WhatsApp yang berbeda antarversi, notifikasi yang tidak muncul, PendingIntent kedaluwarsa, batas latar belakang, dan sertifikat debug CI yang berubah. API yang dikonfigurasi pengguna dapat menerima isi pesan. Batasi tujuan, minta izin, lindungi log, dan jangan mengikuti redirect otomatis.
