package com.zhalin.ai;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.provider.Settings;
import android.graphics.Color;
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.content.SharedPreferences;

public class MainActivity extends Activity {
    private SharedPreferences prefs;
    private TextView status;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("zhalin", MODE_PRIVATE);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(28, 36, 28, 28);
        root.setBackgroundColor(Color.rgb(12,18,32));

        TextView title = new TextView(this);
        title.setText("ZHALIN AI");
        title.setTextColor(Color.WHITE);
        title.setTextSize(30);
        title.setGravity(Gravity.CENTER);
        root.addView(title);

        TextView intro = new TextView(this);
        intro.setText("\nAsisten pribadi • mode awal\nAtur kata kunci untuk mendapat peringatan dari notifikasi WhatsApp.");
        intro.setTextColor(Color.LTGRAY);
        intro.setTextSize(16);
        root.addView(intro);

        EditText keyword = new EditText(this);
        keyword.setSingleLine(true);
        keyword.setHint("Nama atau kata kunci yang dipantau");
        keyword.setTextColor(Color.WHITE);
        keyword.setHintTextColor(Color.GRAY);
        keyword.setText(prefs.getString("keyword", ""));
        root.addView(keyword);

        Button save = new Button(this);
        save.setText("Simpan kata kunci");
        root.addView(save);
        save.setOnClickListener(v -> {
            prefs.edit().putString("keyword", keyword.getText().toString().trim()).apply();
            status.setText("Kata kunci tersimpan di perangkat.");
        });

        Button permission = new Button(this);
        permission.setText("Atur akses notifikasi Android");
        root.addView(permission);
        permission.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)));

        status = new TextView(this);
        status.setTextColor(Color.rgb(120,220,170));
        status.setTextSize(14);
        status.setPadding(0,20,0,0);
        status.setText("Privasi: aplikasi tidak meminta akses galeri atau kontak. Pemantauan hanya berjalan setelah kamu mengaktifkan akses notifikasi Android.");
        root.addView(status);

        TextView note = new TextView(this);
        note.setTextColor(Color.LTGRAY);
        note.setTextSize(12);
        note.setPadding(0,24,0,0);
        note.setText("Catatan: ZHALIN hanya memeriksa teks yang dikirim aplikasi lain ke panel notifikasi. Notifikasi yang disembunyikan atau isi pesan yang tidak ditampilkan Android tidak dapat dibaca. Fitur percakapan AI online dan peta pekerjaan belum terhubung.");
        root.addView(note);
        setContentView(root);
    }
}