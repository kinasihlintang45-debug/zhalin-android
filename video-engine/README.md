# ZHALIN AI Video Engine (MVP)

Backend awal untuk merender MP4 dari daftar adegan, gambar opsional, dan narasi Bahasa Indonesia.

## Kemampuan tahap ini
- Endpoint pemeriksaan `/health`.
- Endpoint `/render` menghasilkan MP4 H.264/AAC.
- Narasi Bahasa Indonesia melalui Edge TTS (`id-ID-GadisNeural` sebagai default; dapat diganti).
- Jika gambar adegan tidak diunggah, engine membuat kartu adegan bergaya sinematik dan memberi gerak zoom ringan.

## Batasan yang harus jelas
Versi 0.1 ini **belum** merupakan model text-to-video generatif. Ia merender video bergerak dari gambar/kartu adegan dan menambahkan suara. Untuk animasi AI sungguhan dari prompt, tahap berikutnya perlu menghubungkan model image/video open-source yang berjalan pada server GPU; model tersebut tidak realistis dijalankan langsung pada Galaxy A52. Kualitas TTS dan ketersediaan Edge TTS bergantung pada koneksi internet dan layanan pihak ketiga.

## Menjalankan pada server
Python 3.11+, FFmpeg, lalu:

```bash
pip install -r requirements.txt
uvicorn main:app --host 0.0.0.0 --port 8000
```

Uji `GET /health`. Kirim `POST /render` sebagai `multipart/form-data` dengan `story` (setiap adegan satu baris), opsional `dialogue`, `voice`, dan file `scene_images`.

## Keamanan produksi
- Jangan menaruh API key atau kredensial di APK.
- Gunakan HTTPS, autentikasi, batas ukuran/durasi, pembatasan penggunaan, dan penghapusan file hasil secara otomatis.
- Jangan membuka server tanpa autentikasi ke internet publik.
- Belum ada integrasi Android pada commit ini; aplikasi Android versi lama tetap tidak berubah.
