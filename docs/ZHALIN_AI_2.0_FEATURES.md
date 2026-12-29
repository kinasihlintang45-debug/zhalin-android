# ZHALIN AI 2.0 — Catatan Fitur

## Proyek bebas
ZHALIN AI mendukung cerita baru dengan tokoh, karakteristik, dialog, dan profil suara yang dapat ditentukan untuk tiap proyek. Zhafran, Lintang, dan Ayah hanyalah contoh tokoh dari satu cerita.

## Menu tiga titik
- **Buat Prompt AI**: menyiapkan prompt produksi dan membagikannya ke aplikasi AI yang dipilih (misalnya Gemini atau ChatGPT) melalui Android Sharesheet, atau menyalinnya. Tidak memakai API berbayar, tidak meminta token, dan tidak menyimpan kredensial. Hasil AI dikembalikan dengan cara salin-tempel oleh pengguna.
- **Draft**: menyimpan dan membuka kembali judul, ide cerita, tokoh, dialog, pemetaan suara, durasi, gaya visual, dan URI foto referensi di penyimpanan privat aplikasi.
- **Foto referensi karakter**: memilih, mengganti, atau menghapus foto untuk slot Tokoh 1–6 per proyek. Akses hanya diberikan untuk foto yang dipilih melalui Android Storage Access Framework; tidak meminta akses seluruh galeri.

## Profil suara
Kolom pemetaan suara menerima format Nama=Pria dewasa; Nama2=Wanita dewasa; Nama3=Anak laki-laki; Nama4=Anak perempuan. Mesin lokal menggunakan kategori ini untuk membedakan karakter suara dengan kemampuan TTS yang tersedia di perangkat. Kualitas dan pilihan suara bergantung pada mesin TTS Bahasa Indonesia di HP.

## Batasan yang harus dipahami
- Foto referensi disimpan sebagai referensi privat proyek; versi 2.0 belum mengolah foto menjadi model wajah/karakter 3D atau menjamin kemiripan wajah dalam video yang dirender.
- Menu AI tidak membuat integrasi API Gemini/ChatGPT langsung; alurnya memakai aplikasi yang telah dipasang atau salin-tempel.
- Mesin video Android masih renderer ilustratif 2D lokal. Prototipe Godot 3D tetap terpisah dan belum diintegrasikan ke APK Android.
- Draft menyimpan data proyek dan referensi foto, bukan sesi render video yang sedang berjalan.
- Tidak ada izin SMS, panggilan, kontak, pembaca notifikasi, atau akses galeri menyeluruh yang ditambahkan.

## Versi
Android versionName 2.0, versionCode 11.
