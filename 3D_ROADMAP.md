# ZHALIN AI 3D — Rancangan Pengembangan

Status: tahap rancangan teknis, belum menjadi fitur APK.
Pilihan produk: stylized 3D family animation (karakter orisinal, ekspresif, warna hangat), prioritas seimbang antara kualitas visual dan kelancaran di ponsel.

## Prinsip utama
- Pertahankan generator 2D v1.9 sebagai fitur yang tetap tersedia.
- Tidak menambahkan izin SMS, telepon, kontak, galeri, notifikasi, atau akses penyimpanan luas.
- Tidak membutuhkan akun layanan video, kartu kredit, API key, atau server GPU berbayar.
- Jangan mengunduh model/aset sebelum lisensi, ukuran, dan kebutuhan memorinya diperiksa.
- Target perangkat uji awal: Samsung Galaxy A52; performa nyata harus diuji di perangkat, bukan diasumsikan.

## Karakter orisinal
- Zhafran: anak laki-laki 10 tahun, aktif dan suka bersepeda.
- Lintang: anak perempuan 7 tahun, ceria dan ekspresif.
- Ayah: 35 tahun, tinggi, rambut hitam medium bergelombang, tato di kedua lengan; hangat dan humoris.
- Proporsi, wajah, warna pakaian, dan aksesori dibuat konsisten antarscene. Desain berupa animasi keluarga 3D stylized yang orisinal, bukan tiruan karakter atau film tertentu.

## Arsitektur yang dievaluasi
- Android/Java tetap menjadi aplikasi utama dan menjaga alur proyek yang sudah berfungsi.
- Godot 4 dipertimbangkan sebagai runtime 3D untuk scene, kamera, material, rig, dan animasi.
- Blender dipakai pada tahap produksi aset 3D (model, rig, animasi); bukan dependensi yang harus dipasang pengguna di ponsel.
- Pertukaran aset menggunakan glTF/GLB setelah kompatibilitas versi dan lisensi diperiksa.
- Integrasi Godot ke aplikasi Android harus dibuat sebagai modul terpisah dan diuji sebelum mengubah alur utama. Jika integrasi native terlalu berat, tahap awal dapat berupa prototipe 3D terpisah yang dibuka dari aplikasi.

## Tahapan
1. **Desain aset**: lembar model dan palet warna tiga tokoh; daftar ekspresi dan pakaian tetap.
2. **Prototipe 3D**: satu lingkungan sederhana, tiga karakter low/medium-poly, pencahayaan baked bila sesuai, rig dasar, idle/walk/talk.
3. **Dialog dan akting**: timeline per pembicara, ekspresi, gerak tubuh, dan sinkronisasi mulut sederhana dengan audio.
4. **Integrasi Android**: tombol/halaman 3D terpisah, aset opsional diunduh hanya dengan persetujuan pengguna, tanpa izin sensitif.
5. **Video**: uji ekspor pendek 720p/24fps; ukur waktu render, RAM, suhu, ukuran berkas, dan kestabilan.
6. **Rilis bertahap**: APK hanya setelah workflow berhasil; pengguna menguji di A52 sebelum 3D dijadikan fitur utama.

## Anggaran ukuran aplikasi dan aset (preferensi pengguna: sekitar 200 MB)
- Sasaran awal: ukuran total instalasi aplikasi beserta paket aset opsional sekitar 200 MB, bukan kewajiban membuat APK dasar sebesar itu.
- APK dasar dijaga sekecil mungkin agar pemasangan dan pembaruan lebih mudah; model karakter, animasi tambahan, lingkungan, dan paket suara dapat dipisah sebagai aset opsional yang diunduh hanya saat diminta.
- Sediakan pilihan paket ringan dan paket kualitas lebih tinggi; tampilkan ukuran unduhan dan ruang kosong yang dibutuhkan sebelum mengunduh.
- Prioritaskan tekstur terkompresi, mesh low/medium-poly, animasi yang dapat dipakai ulang, dan audio yang efisien. Hindari menggandakan aset yang sama di setiap proyek.
- Draft, naskah, dan referensi foto tetap disimpan lokal secara privat. Paket aset tambahan tidak boleh mengunggah foto pengguna ke server.
- Batas 200 MB adalah anggaran awal yang dapat disesuaikan setelah mengukur kualitas visual, RAM, suhu, waktu render, dan ruang penyimpanan nyata pada Galaxy A52. Tidak boleh mengorbankan stabilitas demi memenuhi angka ukuran.
- Model AI video generatif besar tidak realistis untuk dimasukkan seluruhnya ke dalam anggaran ini; fokus awal adalah runtime 3D, aset karakter/lingkungan, animasi, serta audio lokal yang legal dan teruji.

## Batas performa dan kualitas
- Mulai dari preview 3D real-time yang ringan; kualitas akhir dan ekspor video ditingkatkan bertahap.
- Gunakan model low/medium-poly, tekstur terkompresi, batas jumlah lampu/shadow, dan scene kecil.
- Jangan menjanjikan film generatif sinematik penuh atau render real-time 3D berat sebelum diuji di perangkat.
- Jika A52 tidak sanggup mengekspor dengan stabil, pertahankan preview 3D dan ekspor 2D sebagai pilihan yang aman.

## Kriteria selesai prototipe
- Aplikasi 2D lama tetap dapat dibuka dan membuat video.
- Scene 3D tampil stabil tanpa crash pada A52.
- Tiga karakter memiliki siluet/warna yang dapat dibedakan.
- Dialog berpindah antar tokoh; mulut dan ekspresi berubah pada giliran yang benar.
- Tidak ada izin sensitif baru, kunci API, layanan berbayar, atau pembayaran tersembunyi.
- Hasil build dan pengujian dilaporkan apa adanya; build sukses tidak dianggap bukti bahwa perangkat telah lulus uji.

## Catatan kompatibilitas teknis (dokumentasi Godot)
- Godot menyediakan Android library berbentuk AAR yang dapat ditanamkan ke aplikasi Android yang sudah ada; karena itu jalur integrasi bertahap layak diuji tanpa menulis ulang aplikasi Java.
- Dokumentasi embedding menyebut batas satu instance Godot per proses dan memperingatkan bahwa perubahan orientasi/ukuran otomatis dapat menyebabkan crash; Activity dan lifecycle harus dirancang serta diuji khusus.
- Format pertukaran aset utama dipilih glTF 2.0/GLB. Godot merekomendasikan glTF dan mendukung GLB biner.
- Referensi teknis: Godot Android library dan embedding Android projects; Godot available 3D formats.
- Sebelum integrasi, pin versi Godot yang stabil dan cocok dengan AAR, lalu lakukan build minimal terpisah. Jangan menambahkan dependency ke aplikasi produksi sebelum prototipe lulus.
