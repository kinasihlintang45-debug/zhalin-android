# ZHALIN AI Video Engine

Backend awal untuk menghasilkan MP4 dari tiga atau lebih deskripsi adegan dan narasi Bahasa Indonesia.

## Kemampuan saat ini
- `GET /health` untuk pemeriksaan server.
- `POST /render` menghasilkan MP4 H.264/AAC berdurasi 15, 30, 60, atau 90 detik.
- Narasi Bahasa Indonesia menggunakan Edge TTS.
- Jika tidak ada gambar adegan, engine membuat kartu adegan sinematik.
- Memerlukan header `X-Zhalin-Token` yang cocok dengan rahasia server.

## Batasan penting
Ini **belum** model text-to-video generatif. Engine merender kartu adegan (teks visual) dan narasi suara; tidak membuat manusia, pemandangan, gerakan tubuh, ekspresi, atau lip-sync AI dari prompt. Suara saat ini adalah narasi tunggal, bukan dialog multi-karakter yang tersinkron dengan gerak bibir. Pilihan gaya visual pada aplikasi menjadi arahan teks saja pada tahap ini.

Untuk video generatif sungguhan diperlukan model image/video open-source pada server GPU dengan kapasitas memori besar. Galaxy A52 tidak realistis menjalankan model video generatif modern secara lokal. Infrastruktur GPU mungkin menimbulkan biaya; jangan menganggap hosting gratis atau selalu tersedia.

## Menjalankan server
Python 3.11+, FFmpeg, dan variabel rahasia:

```bash
export ZHALIN_API_TOKEN="$(python -c 'import secrets; print(secrets.token_urlsafe(32))')"
pip install -r requirements.txt
uvicorn main:app --host 0.0.0.0 --port 8000
```

Jangan menaruh token di repositori publik. Gunakan HTTPS saat server dapat diakses dari internet. Jangan expose port HTTP publik. Uji `GET /health`, lalu kirim `POST /render` sebagai multipart form dengan `story`, `dialogue`, `voice`, dan `duration_seconds`, disertai header `X-Zhalin-Token`.

## Android
Aplikasi menerima alamat server HTTPS dan token akses pada layar. Ia mengirim ide/adegan/dialog, lalu menyimpan MP4 yang dikembalikan ke folder Movies/ZHALIN. Token tidak ditanam dalam APK. Untuk pemakaian nyata, server harus dideploy dan diamankan terlebih dahulu.

## Privasi dan keamanan
- Tidak meminta akses SMS, panggilan, kontak, galeri, atau notifikasi.
- Server memerlukan token acak minimal 24 karakter.
- Gunakan HTTPS, batas penggunaan, dan pemantauan sumber daya.
- File kerja sementara dihapus setelah unduhan selesai; siapkan juga pembersihan berkala jika server berhenti mendadak.
- Edge TTS membutuhkan internet dan bergantung pada layanan pihak ketiga.
