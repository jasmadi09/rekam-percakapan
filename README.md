# Rekam Percakapan

Aplikasi Android untuk merekam percakapan (mode Wawancara, Podcast, Meeting), lalu membuat
transkrip berlabel pembicara dan mengekspornya sebagai script PDF. Semua proses berjalan offline di HP.

- Transkripsi: Whisper small (int8), bahasa Indonesia, lewat [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx) v2.0.3
- Deteksi pembicara: pyannote segmentation 3.0 + 3D-Speaker ERes2Net embedding
- Audio: WAV 16 kHz mono. Hasil disimpan ke `Download/RekamPercakapan/`

## Build

Setiap push ke `main` menjalankan GitHub Actions: mengunduh native library dan model, menjalankan unit test,
membangun APK, lalu menerbitkannya di halaman **Releases**.

`app/src/main/java/com/k2fsa/sherpa/onnx/` disalin dari sherpa-onnx tag v2.0.3 (lisensi Apache-2.0);
versinya harus sama dengan `SHERPA_VERSION` di workflow.

`release.keystore` sengaja ikut di repo supaya setiap build bisa diinstal menimpa versi lama tanpa
menghapus data. Jangan jadikan repo ini publik.
