package com.zhalin.ai;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Color;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.app.KeyguardManager;
import android.content.Intent;
import android.provider.Settings;
import android.view.Gravity;
import android.widget.*;
import android.text.InputType;

public class MainActivity extends Activity {
    private static final int DEVICE_AUTH_REQUEST = 7101;
    private boolean mainUiShown = false;
    private EditText prompt, characters, dialogue;
    private Spinner duration, style, voice;
    private TextView result;

    private EditText field(String hint, int lines) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setTextColor(Color.WHITE);
        e.setHintTextColor(Color.LTGRAY);
        e.setTextSize(15);
        e.setSingleLine(lines == 1);
        e.setMinLines(lines);
        e.setGravity(Gravity.TOP | Gravity.START);
        e.setPadding(18, 14, 18, 14);
        e.setBackgroundColor(Color.rgb(31, 42, 61));
        return e;
    }

    private TextView label(String value) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextColor(Color.rgb(190, 210, 235));
        t.setTextSize(14);
        t.setPadding(0, 18, 0, 6);
        return t;
    }

    private Spinner choices(String[] values) {
        Spinner s = new Spinner(this);
        ArrayAdapter<String> a = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, values);
        a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        s.setAdapter(a);
        return s;
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if (!requestOwnerAuthentication()) return;
        showMainUi();
    }

    private boolean requestOwnerAuthentication() {
        KeyguardManager km = (KeyguardManager) getSystemService(Context.KEYGUARD_SERVICE);
        if (km == null || !km.isDeviceSecure()) {
            new android.app.AlertDialog.Builder(this)
                .setTitle("Kunci perangkat belum aktif")
                .setMessage("Untuk membatasi akses ZHALIN, aktifkan PIN, pola, atau kata sandi layar HP terlebih dahulu. Setelah itu buka kembali ZHALIN.")
                .setCancelable(false)
                .setPositiveButton("Buka pengaturan keamanan", (d, w) ->
                    startActivity(new Intent(Settings.ACTION_SECURITY_SETTINGS)))
                .setNegativeButton("Tutup aplikasi", (d, w) -> finish())
                .show();
            return false;
        }
        Intent auth = km.createConfirmDeviceCredentialIntent(
            "Verifikasi pemilik", "Masukkan kunci layar HP untuk membuka ZHALIN AI");
        if (auth == null) return false;
        startActivityForResult(auth, DEVICE_AUTH_REQUEST);
        return false;
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == DEVICE_AUTH_REQUEST) {
            if (resultCode == RESULT_OK) showMainUi();
            else {
                Toast.makeText(this, "Akses ZHALIN ditolak.", Toast.LENGTH_SHORT).show();
                finish();
            }
        }
    }

    private void showMainUi() {
        if (mainUiShown) return;
        mainUiShown = true;
        ScrollView scroll = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(24, 28, 24, 32);
        root.setBackgroundColor(Color.rgb(12, 18, 32));
        scroll.addView(root);

        TextView title = new TextView(this);
        title.setText("ZHALIN AI");
        title.setTextColor(Color.WHITE);
        title.setTextSize(30);
        title.setGravity(Gravity.CENTER);
        root.addView(title);

        TextView sub = new TextView(this);
        sub.setText("ASISTEN KONSEP VIDEO • CERITA • SUARA");
        sub.setTextColor(Color.rgb(120, 220, 180));
        sub.setTextSize(12);
        sub.setGravity(Gravity.CENTER);
        sub.setPadding(0, 6, 0, 16);
        root.addView(sub);

        root.addView(label("1. Ceritakan video yang ingin dibuat"));
        prompt = field("Contoh: Dua saudara bermain di sawah saat sore hari...", 4);
        root.addView(prompt);

        root.addView(label("2. Tokoh dan karakter"));
        characters = field("Nama tokoh, usia fiksi, penampilan, dan sifat", 2);
        root.addView(characters);

        root.addView(label("3. Dialog yang harus diucapkan"));
        dialogue = field("Tuliskan dialog persisnya, atau jelaskan percakapan yang diinginkan", 3);
        root.addView(dialogue);

        root.addView(label("4. Durasi video"));
        duration = choices(new String[]{"15 detik", "30 detik", "60 detik", "90 detik"});
        root.addView(duration);

        root.addView(label("5. Gaya visual"));
        style = choices(new String[]{"Animasi 3D", "Film realistis", "Anime", "Kartun 2D", "Sinematik"});
        root.addView(style);

        root.addView(label("6. Gaya suara"));
        voice = choices(new String[]{"Suara natural", "Ceria dan ekspresif", "Lembut", "Dramatis", "Narator dokumenter"});
        root.addView(voice);

        Button make = new Button(this);
        make.setText("SUSUN NASKAH & ADEGAN");
        root.addView(make);
        make.setOnClickListener(v -> buildPlan());

        result = new TextView(this);
        result.setTextColor(Color.WHITE);
        result.setTextSize(14);
        result.setPadding(16, 18, 16, 18);
        result.setBackgroundColor(Color.rgb(24, 34, 50));
        root.addView(result);

        Button copy = new Button(this);
        copy.setText("SALIN PROMPT VIDEO");
        root.addView(copy);
        copy.setOnClickListener(v -> {
            if (result.getText().length() == 0) {
                Toast.makeText(this, "Susun naskah terlebih dahulu.", Toast.LENGTH_SHORT).show();
                return;
            }
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            cm.setPrimaryClip(ClipData.newPlainText("Prompt ZHALIN", result.getText()));
            Toast.makeText(this, "Naskah disalin.", Toast.LENGTH_SHORT).show();
        });

        TextView notice = new TextView(this);
        notice.setText("\nStatus: versi ini menyusun rancangan naskah dan prompt. Pembuatan file video, suara, dan sinkronisasi otomatis memerlukan layanan AI video/audio online yang akan dihubungkan pada tahap berikutnya. ZHALIN tidak meminta akses notifikasi, pesan, panggilan, galeri, atau kontak.");
        notice.setTextColor(Color.LTGRAY);
        notice.setTextSize(12);
        root.addView(notice);
        setContentView(scroll);
    }

    private void buildPlan() {
        String idea = prompt.getText().toString().trim();
        if (idea.isEmpty()) {
            prompt.setError("Tuliskan ide video terlebih dahulu");
            return;
        }
        String people = characters.getText().toString().trim();
        String words = dialogue.getText().toString().trim();
        StringBuilder b = new StringBuilder();
        b.append("PROMPT PRODUKSI VIDEO ZHALIN AI\n\n");
        b.append("IDE CERITA: ").append(idea).append("\n");
        b.append("TOKOH: ").append(people.isEmpty() ? "Tentukan tokoh sesuai cerita" : people).append("\n");
        b.append("DURASI: ").append(duration.getSelectedItem()).append("\n");
        b.append("GAYA VISUAL: ").append(style.getSelectedItem()).append("\n");
        b.append("GAYA SUARA: ").append(voice.getSelectedItem()).append("\n\n");
        b.append("ARAHAN VISUAL:\nBuat alur yang konsisten dari awal sampai akhir. Pertahankan wajah, pakaian, proporsi, lokasi, dan pencahayaan setiap tokoh pada seluruh adegan. Gunakan gerakan kamera yang halus dan transisi yang wajar.\n\n");
        b.append("ADEGAN:\n");
        b.append("1. PEMBUKAAN: Perlihatkan lokasi, waktu, suasana, dan semua tokoh dengan jelas.\n");
        b.append("2. PERKEMBANGAN: Tokoh melakukan aksi sesuai ide cerita; tampilkan reaksi dan interaksi yang masuk akal.\n");
        b.append("3. PENUTUP: Akhiri cerita secara utuh dengan ekspresi dan gerakan yang natural.\n\n");
        b.append("DIALOG: ").append(words.isEmpty() ? "Buat dialog bahasa Indonesia yang alami, sesuai karakter dan konteks; jangan mengubah maksud cerita." : words).append("\n\n");
        b.append("AUDIO: Gunakan pengucapan bahasa Indonesia yang jelas, pelafalan nama yang tepat, suara tiap tokoh konsisten dan berbeda, sinkronkan gerak bibir dengan dialog. Tambahkan ambience dan musik latar yang tidak menutupi percakapan. Jangan menambahkan dialog yang bertentangan dengan naskah.\n\n");
        b.append("CATATAN: Ini adalah rancangan prompt produksi, bukan file video hasil render.");
        result.setText(b.toString());
    }
}