package com.zhalin.ai;

import android.app.Activity;
import android.content.Intent;
import android.media.projection.MediaProjectionManager;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.LinearLayout;
import android.graphics.Color;
import androidx.fragment.app.FragmentActivity;
import org.godotengine.godot.Godot;
import org.godotengine.godot.GodotFragment;
import org.godotengine.godot.GodotHost;
import org.godotengine.godot.plugin.GodotPlugin;
import java.util.Collections;
import java.util.Set;

/** Embedded 3D preview with the complete dialogue script below it and silent screen-to-MP4 recording. */
public final class GodotPreviewActivity extends FragmentActivity implements GodotHost {
    private static final int GODOT_CONTAINER_ID = 0x5A410301;
    private static final int SCREEN_RECORD_REQUEST = 7401;
    private GodotFragment godotFragment;
    private Button recordButton;
    private boolean recording;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFF101827);

        LinearLayout toolbar = new LinearLayout(this);
        toolbar.setGravity(android.view.Gravity.CENTER_VERTICAL);
        toolbar.setPadding(12, 4, 12, 4);
        TextView heading = new TextView(this);
        heading.setText("ZHALIN AI • STUDIO VIDEO 3D");
        heading.setTextColor(Color.WHITE);
        heading.setTextSize(16);
        toolbar.addView(heading, new LinearLayout.LayoutParams(0, -2, 1f));
        recordButton = new Button(this);
        recordButton.setText("REKAM MP4");
        toolbar.addView(recordButton);
        Button stopButton = new Button(this);
        stopButton.setText("SELESAI");
        toolbar.addView(stopButton);
        root.addView(toolbar);

        FrameLayout container = new FrameLayout(this);
        container.setId(GODOT_CONTAINER_ID);
        root.addView(container, new LinearLayout.LayoutParams(-1, 0, 2.4f));

        TextView scriptTitle = new TextView(this);
        scriptTitle.setText("NASKAH DUBBING");
        scriptTitle.setTextColor(0xFF8EDBC0);
        scriptTitle.setTextSize(13);
        scriptTitle.setPadding(14, 8, 14, 2);
        root.addView(scriptTitle);
        TextView script = new TextView(this);
        String dialogue = getIntent().getStringExtra("zhalin_dialogue");
        script.setText(dialogue == null || dialogue.trim().isEmpty() ? "Belum ada dialog." : dialogue.trim());
        script.setTextColor(Color.WHITE);
        script.setTextSize(14);
        script.setPadding(14, 4, 14, 10);
        script.setTextIsSelectable(true);
        script.setGravity(android.view.Gravity.TOP);
        android.widget.ScrollView scriptScroll = new android.widget.ScrollView(this);
        scriptScroll.addView(script);
        root.addView(scriptScroll, new LinearLayout.LayoutParams(-1, 0, 1f));
        setContentView(root);

        recordButton.setOnClickListener(v -> requestScreenRecording());
        stopButton.setOnClickListener(v -> stopScreenRecording());

        if (state == null) {
            godotFragment = new GodotFragment();
            getSupportFragmentManager().beginTransaction()
                    .replace(GODOT_CONTAINER_ID, godotFragment, "zhalin_godot").commit();
        } else {
            androidx.fragment.app.Fragment existing = getSupportFragmentManager().findFragmentByTag("zhalin_godot");
            if (existing instanceof GodotFragment) godotFragment = (GodotFragment) existing;
        }
    }

    private void requestScreenRecording() {
        MediaProjectionManager manager = (MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE);
        startActivityForResult(manager.createScreenCaptureIntent(), SCREEN_RECORD_REQUEST);
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != SCREEN_RECORD_REQUEST) return;
        if (resultCode != RESULT_OK || data == null) {
            android.widget.Toast.makeText(this, "Izin perekaman layar dibatalkan.", android.widget.Toast.LENGTH_SHORT).show();
            return;
        }
        Intent service = new Intent(this, ZhalinScreenRecordService.class);
        service.setAction(ZhalinScreenRecordService.ACTION_START);
        service.putExtra(ZhalinScreenRecordService.EXTRA_RESULT_CODE, resultCode);
        service.putExtra(ZhalinScreenRecordService.EXTRA_RESULT_DATA, data);
        if (android.os.Build.VERSION.SDK_INT >= 26) startForegroundService(service); else startService(service);
        recording = true;
        recordButton.setText("MEREKAM…");
        recordButton.setEnabled(false);
        android.widget.Toast.makeText(this, "Perekaman 3D dimulai tanpa audio. Tekan SELESAI untuk menyimpan MP4.", android.widget.Toast.LENGTH_LONG).show();
    }

    private void stopScreenRecording() {
        if (!recording) { finish(); return; }
        Intent stop = new Intent(this, ZhalinScreenRecordService.class);
        stop.setAction(ZhalinScreenRecordService.ACTION_STOP);
        startService(stop);
        recording = false;
        recordButton.setEnabled(true);
        recordButton.setText("REKAM MP4");
        android.widget.Toast.makeText(this, "Perekaman dihentikan. MP4 disimpan di Movies/ZHALIN.", android.widget.Toast.LENGTH_LONG).show();
    }

    @Override public void onBackPressed() {
        if (recording) stopScreenRecording();
        super.onBackPressed();
    }

    @Override public Activity getActivity() { return this; }
    @Override public Godot getGodot() { return godotFragment == null ? null : godotFragment.getGodot(); }
    @Override public Set<GodotPlugin> getHostPlugins(Godot godot) {
        return Collections.singleton(new ZhalinStoryBridge(godot));
    }
}