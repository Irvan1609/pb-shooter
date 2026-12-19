# pb-shooter — AR Tembak

Game Android (Kotlin) tembak-tembakan dunia nyata: kamera HP sebagai senjata, lencana QR di badan sebagai sasaran,
dan semua HP saling terhubung lewat WiFi/hotspot yang sama (tanpa internet, tanpa server).

## Pasang
APK dibuat otomatis oleh GitHub Actions setiap push (tanpa Android Studio):
- Halaman **Releases → "AR Tembak (APK terbaru)"** (`ar-tembak-terbaru`) → unduh `ar-tembak.apk` di HP → pasang
  (izinkan "Instal dari sumber tak dikenal").
- APK baru bisa dipasang menimpa yang lama (kunci tanda tangan tetap).

## Cara main
1. Semua HP di WiFi/hotspot yang sama.
2. Isi nama + nomor pemain (1–99, beda tiap orang).
3. **Lencana saya** → cetak/tampilkan QR (±10 cm), tempel di dada/punggung.
4. **Mulai main** → arahkan bidikan ke lencana lawan (merah = terkunci).
5. Ketuk layar / volume bawah = tembak; volume atas = isi ulang.
6. Nyawa 100, 4 tembakan tumbang, hidup lagi 8 detik.

## Kode
`app/src/main/java/id/agrotik/artembak/`:
- `LanNet.kt` — UDP broadcast port 47800 (tanpa server).
- `Game.kt` — aturan (`Rules`) dan status; tiap HP berwenang atas nyawanya sendiri.
- `Qr.kt` — lencana QR `ARTAG:<nomor>` + deteksi QR di area bidikan (ZXing).
- `HudView.kt` — lapisan AR (bidikan, nyawa, peluru, skor).
- `MainActivity` / `GameActivity` / `BadgeActivity` — layar.

Build lokal: Android SDK (`platforms;android-35`, `build-tools;35.0.0`), lalu
`ANDROID_HOME=... ./gradlew assembleRelease`.
`app/artembak.keystore` = kunci debug standar (sandi `android`, bukan rahasia).
