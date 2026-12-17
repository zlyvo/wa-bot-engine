# Rencana rilis 4.2

1. Pertahankan aturan lokal, filter, antrean, pilihan bahasa, dan ekspor. Putuskan tautan API lama serta bersihkan kredensial dan cache lama.
2. Gunakan satu koneksi OpenAI-compatible. Batasi input konfigurasi pada endpoint HTTPS, API key, model, effort, dan instruksi sistem opsional. Terima hanya teks.
3. Gunakan balasan teks langsung, pilihan grup per aturan, memori AI opsional, dan sertifikat rilis tetap. Terapkan jeda awal tiga detik.
4. Jalankan uji parser, keamanan endpoint, format request, ekspor, jeda, antrean, lint, build APK, dan tes Android pada emulator.
5. Verifikasi manual pada perangkat nyata dengan kedua aplikasi WhatsApp, chat pribadi dan grup, notifikasi tersenyap, pencabutan akses, serta penyedia API yang dipilih pengguna. Periksa biaya dan persetujuan sebelum pengujian langsung.
