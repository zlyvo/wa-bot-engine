# WA Bot Engine

Bot teks native Android 8+ untuk WhatsApp dan WhatsApp Business. Tidak memerlukan root, QR, server penghubung atau Android Studio. Aplikasi independen ini tidak berafiliasi dengan WhatsApp.

## Instalasi

Masuk GitHub dan buka [Actions](https://github.com/zlyvo/whatsapp-response/actions/workflows/android.yml). Pilih run sukses pada main, unduh artifact debug dan ekstrak APK. Pasang hanya dari sumber tepercaya. Jika kunci debug berubah, Android dapat meminta uninstall yang menghapus data. Migrasi data memerlukan tanda tangan yang sama.

Aktifkan notifikasi WhatsApp dengan isi pesan dan aksi balas. Buka Dashboard, beri akses notifikasi dan buat aturan sebelum mengaktifkan bot. Android memberi listener akses luas. Bot hanya memproses dua paket WhatsApp. Gunakan izin dan API sesuai persetujuan peserta chat dan ketentuan layanan.

## Pengembangan

JDK 17, SDK dan build tools 35, Gradle Wrapper. Jalankan `bash gradlew testDebugUnitTest lintDebug assembleDebug`. Hasil berada di `app/build/outputs/apk/debug/app-debug.apk`. Push ke main, PR dan pemicu manual menjalankan CI. Lihat [arsitektur](ARCHITECTURE.md) dan [rencana](DEVELOPMENT_PLAN.md).
