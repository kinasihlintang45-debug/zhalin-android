package com.zhalin.ai;

import android.app.Activity;
import androidx.fragment.app.FragmentActivity;
import org.godotengine.godot.Godot;
import org.godotengine.godot.GodotFragment;
import org.godotengine.godot.GodotHost;
import org.godotengine.godot.plugin.GodotPlugin;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import android.os.Bundle;
import android.os.Environment;
import android.graphics.Color;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.pm.PackageManager;
import android.Manifest;
import android.media.MediaRecorder;
import android.media.MediaPlayer;
import android.app.KeyguardManager;
import android.content.Intent;
import android.provider.Settings;
import android.provider.MediaStore;
import android.content.ContentValues;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.SurfaceView;
import android.widget.*;
import android.view.MenuItem;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

// Character voice recordings are stored in app-private internal storage.
public class MainActivity extends FragmentActivity implements GodotHost {
    private GodotFragment godotFragment;
    private final int godotContainerId = View.generateViewId();
    private static final int DEVICE_AUTH_REQUEST = 7101;
    private boolean mainUiShown = false;
    private EditText prompt, characters, dialogue, projectName, speakerVoices;
    private String pendingPhotoCharacter = "";
    private static final int PHOTO_REQUEST = 7201;
    private static final String PREFS = "zhalin_private_projects";
    private Spinner duration, style, voice;
    private TextView result, status;
    private Button renderButton;
    private SurfaceView godotSurface;
    private Uri lastSavedVideoUri;
    private static final int EXPORT_VIDEO_REQUEST = 7402;
    private Button exportVideoButton;
    private boolean godotReady = false;
    private boolean godotSurfaceCallbackRegistered = false;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private MediaRecorder voiceRecorder;
    private String activeVoiceProfile = "";
    private android.app.AlertDialog recordingDialog;
    private static final int AUDIO_PERMISSION_REQUEST = 7301;
    private static final String[] VOICE_PROFILES = {"Ayah", "Zhafran", "Lintang"};

    private EditText field(String hint, int lines) {
        EditText e = new EditText(this);
        e.setHint(hint); e.setTextColor(Color.WHITE); e.setHintTextColor(Color.LTGRAY);
        e.setTextSize(15); e.setSingleLine(lines == 1); e.setMinLines(lines);
        e.setGravity(Gravity.TOP | Gravity.START); e.setPadding(18,14,18,14);
        e.setBackgroundColor(Color.rgb(31,42,61)); return e;
    }
    private TextView label(String value) {
        TextView t = new TextView(this); t.setText(value); t.setTextColor(Color.rgb(190,210,235));
        t.setTextSize(14); t.setPadding(0,18,0,6); return t;
    }
    private Spinner choices(String[] values) {
        Spinner s = new Spinner(this);
        ArrayAdapter<String> a = new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,values);
        a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item); s.setAdapter(a); return s;
    }
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if (!requestOwnerAuthentication()) return;
        showMainUi();
    }
    private boolean requestOwnerAuthentication() {
        KeyguardManager km=(KeyguardManager)getSystemService(Context.KEYGUARD_SERVICE);
        if(km==null || !km.isDeviceSecure()) {
            new android.app.AlertDialog.Builder(this).setTitle("Kunci perangkat belum aktif")
                .setMessage("Aktifkan PIN, pola, atau kata sandi layar HP terlebih dahulu.")
                .setCancelable(false).setPositiveButton("Buka pengaturan keamanan",(d,w)->
                    startActivity(new Intent(Settings.ACTION_SECURITY_SETTINGS)))
                .setNegativeButton("Tutup aplikasi",(d,w)->finish()).show(); return false;
        }
        Intent auth=km.createConfirmDeviceCredentialIntent("Verifikasi pemilik","Masukkan kunci layar HP untuk membuka ZHALIN AI");
        if(auth==null) return false;
        startActivityForResult(auth,DEVICE_AUTH_REQUEST); return false;
    }
    @Override protected void onActivityResult(int requestCode,int resultCode,Intent data) {
        super.onActivityResult(requestCode,resultCode,data);
        if(requestCode==PHOTO_REQUEST && resultCode==RESULT_OK && data!=null && data.getData()!=null) {
            Uri u=data.getData();
            try { getContentResolver().takePersistableUriPermission(u,Intent.FLAG_GRANT_READ_URI_PERMISSION); } catch(Exception ignored) {}
            getSharedPreferences(PREFS,MODE_PRIVATE).edit().putString(photoKey(pendingPhotoCharacter),u.toString()).apply();
            toast("Foto referensi "+pendingPhotoCharacter+" tersimpan privat di HP. Foto menjadi panduan visual; kemiripan wajah belum dijamin."); return;
        }
        if(requestCode==DEVICE_AUTH_REQUEST) {
            if(resultCode==RESULT_OK) showMainUi();
            else { Toast.makeText(this,"Akses ZHALIN ditolak.",Toast.LENGTH_SHORT).show(); finish(); }
        }
    }
    @Override protected void onActivityResult(int requestCode,int resultCode,Intent data) {
        super.onActivityResult(requestCode,resultCode,data);
        if(requestCode==EXPORT_VIDEO_REQUEST) {
            if(resultCode==RESULT_OK&&data!=null&&data.getData()!=null) copyVideoToUri(data.getData());
            else toast("Penyimpanan video dibatalkan.");
            return;
        }
        if(requestCode==PHOTO_REQUEST && resultCode==RESULT_OK && data!=null && data.getData()!=null) {
            Uri u=data.getData();
            try { getContentResolver().takePersistableUriPermission(u,Intent.FLAG_GRANT_READ_URI_PERMISSION); } catch(Exception ignored) {}
            getSharedPreferences(PREFS,MODE_PRIVATE).edit().putString(photoKey(pendingPhotoCharacter),u.toString()).apply();
            toast("Foto referensi "+pendingPhotoCharacter+" tersimpan privat di HP. Foto menjadi panduan visual; kemiripan wajah belum dijamin."); return;
        }
        if(requestCode==DEVICE_AUTH_REQUEST) {
            if(resultCode==RESULT_OK) showMainUi();
            else { Toast.makeText(this,"Akses ZHALIN ditolak.",Toast.LENGTH_SHORT).show(); finish(); }
        }
    }

    private void showMainUi() {
        if(mainUiShown) return; mainUiShown=true;
        ScrollView scroll=new ScrollView(this);
        LinearLayout root=new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(24,28,24,32); root.setBackgroundColor(Color.rgb(12,18,32)); scroll.addView(root);
        LinearLayout header=new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title=new TextView(this); title.setText("ZHALIN AI"); title.setTextColor(Color.WHITE);
        title.setTextSize(30); title.setGravity(Gravity.CENTER_VERTICAL);
        header.addView(title,new LinearLayout.LayoutParams(0,LinearLayout.LayoutParams.WRAP_CONTENT,1));
        Button menuButton=new Button(this); menuButton.setText("⋮");
        menuButton.setTextSize(24); menuButton.setMinWidth(52);
        menuButton.setContentDescription("Menu proyek ZHALIN AI");
        menuButton.setOnClickListener(v->showProjectMenu(menuButton));
        header.addView(menuButton,new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,LinearLayout.LayoutParams.WRAP_CONTENT));
        root.addView(header);
        TextView sub=new TextView(this); sub.setText("VIDEO • CERITA • DIALOG • SUARA");
        sub.setTextColor(Color.rgb(120,220,180)); sub.setTextSize(12); sub.setGravity(Gravity.CENTER);
        sub.setPadding(0,6,0,16); root.addView(sub);

        // Embed the Godot renderer in the main application UI.
        Button open3D = new Button(this);
        open3D.setText("BUKA PRATINJAU 3D GODOT");
        root.addView(open3D);
        FrameLayout godotContainer = new FrameLayout(this);
        godotContainer.setId(godotContainerId);
        godotContainer.setVisibility(View.GONE);
        LinearLayout.LayoutParams godotParams = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, (int)(420 * getResources().getDisplayMetrics().density));
        root.addView(godotContainer, godotParams);
        open3D.setOnClickListener(v -> {
            if (godotFragment == null) {
                godotFragment = new GodotFragment();
                getSupportFragmentManager().beginTransaction()
                    .replace(godotContainerId, godotFragment, "zhalin_godot_preview")
                    .commitNowAllowingStateLoss();
            }
            godotContainer.setVisibility(View.VISIBLE);
            status.setText("Memulai renderer Godot 3D…");
        });

        root.addView(label("Nama proyek / cerita"));
        projectName=field("Contoh: Petualangan di Hutan",1); root.addView(projectName);
        root.addView(label("1. Ceritakan video yang ingin dibuat"));
        prompt=field("Contoh: Dua saudara bermain di sawah saat sore hari...",4); root.addView(prompt);
        root.addView(label("2. Tokoh dan karakter"));
        characters=field("Nama tokoh, penampilan, pakaian, dan sifat",2); root.addView(characters);
        root.addView(label("3. Dialog yang harus diucapkan"));
        dialogue=field("Satu tokoh per baris, contoh:\\nAyah: Ayo pulang!\\nZhafran: Sebentar, Yah!\\nLintang: Aku lapar!",5); root.addView(dialogue);
        root.addView(label("Suara khusus setiap tokoh (opsional)"));
        speakerVoices=field("Contoh: Raka=Pria dewasa; Sari=Wanita dewasa; Bimo=Anak laki-laki; Nia=Anak perempuan",2); root.addView(speakerVoices);
        root.addView(label("4. Durasi video"));
        duration=choices(new String[]{"15 detik","30 detik","60 detik","90 detik"}); root.addView(duration);
        root.addView(label("5. Gaya visual 3D"));
        style=choices(new String[]{"Animasi 3D","Film 3D bergaya realistis","Anime 3D","Kartun 3D","Sinematik 3D"}); root.addView(style);
        root.addView(label("6. Gaya suara"));
        voice=choices(new String[]{"Suara natural","Ceria dan ekspresif","Lembut","Dramatis","Narator dokumenter"}); root.addView(voice);

        root.addView(label("7. Rekaman suara asli karakter"));
        TextView voiceInfo = new TextView(this);
        voiceInfo.setText("Rekam suara manusia untuk profil Ayah, Zhafran, dan Lintang. File disimpan privat di HP dan dapat diputar ulang.");
        voiceInfo.setTextColor(Color.LTGRAY); voiceInfo.setTextSize(13); root.addView(voiceInfo);
        Button recordVoice = new Button(this); recordVoice.setText("REKAM SUARA KARAKTER"); root.addView(recordVoice);
        recordVoice.setOnClickListener(v -> chooseVoiceProfile(true));
        Button listenVoice = new Button(this); listenVoice.setText("DENGARKAN / KELOLA REKAMAN"); root.addView(listenVoice);
        listenVoice.setOnClickListener(v -> chooseVoiceProfile(false));

        root.addView(label("8. Mesin video lokal"));
        TextView localInfo = new TextView(this);
        localInfo.setText("Video dibuat langsung di HP. Tidak perlu alamat server, token, atau akun hosting.");
        localInfo.setTextColor(Color.LTGRAY); localInfo.setTextSize(13); root.addView(localInfo);

        Button plan=new Button(this); plan.setText("SUSUN NASKAH & ADEGAN"); root.addView(plan);
        plan.setOnClickListener(v->buildPlan());
        result=new TextView(this); result.setTextColor(Color.WHITE); result.setTextSize(14);
        result.setPadding(16,18,16,18); result.setBackgroundColor(Color.rgb(24,34,50)); root.addView(result);
        Button copy=new Button(this); copy.setText("SALIN NASKAH"); root.addView(copy);
        copy.setOnClickListener(v->{
            if(result.length()==0){toast("Susun naskah terlebih dahulu.");return;}
            ClipboardManager cm=(ClipboardManager)getSystemService(Context.CLIPBOARD_SERVICE);
            cm.setPrimaryClip(ClipData.newPlainText("Naskah ZHALIN",result.getText()));toast("Naskah disalin.");
        });
        renderButton=new Button(this); renderButton.setText("MENUNGGU RENDERER 3D"); renderButton.setEnabled(false); root.addView(renderButton);
        exportVideoButton=new Button(this); exportVideoButton.setText("UNDUH / SIMPAN VIDEO MP4"); exportVideoButton.setEnabled(false); root.addView(exportVideoButton);
        exportVideoButton.setOnClickListener(v -> exportLastVideo());
        status=new TextView(this); status.setTextColor(Color.rgb(120,220,180));
        status.setTextSize(13); status.setPadding(4,14,4,14); root.addView(status);
        TextView notice=new TextView(this);
        notice.setText("Render MP4 mengambil frame langsung dari permukaan renderer Godot 3D dan mengenkodenya menjadi H.264. Buka pratinjau 3D terlebih dahulu. Hasil bergantung pada kemampuan encoder perangkat.");
        notice.setTextColor(Color.LTGRAY); notice.setTextSize(12); root.addView(notice);
        renderButton.setOnClickListener(v -> startGodotMp4Render());
        setContentView(scroll);
    }
    @Override public android.app.Activity getActivity() { return this; }

    @Override public Godot getGodot() {
        return godotFragment == null ? null : godotFragment.getGodot();
    }

    @Override public Set<GodotPlugin> getHostPlugins(Godot engine) {
        return Collections.emptySet();
    }

    @Override public List<String> getCommandLine() {
        List<String> args = new ArrayList<>();
        args.add("--");
        args.add("--title"); args.add(projectName == null ? "" : projectName.getText().toString());
        args.add("--story"); args.add(prompt == null ? "" : prompt.getText().toString());
        args.add("--cast"); args.add(characters == null ? "" : characters.getText().toString());
        args.add("--dialogue"); args.add(dialogue == null ? "" : dialogue.getText().toString());
        return args;
    }

    @Override public void onGodotMainLoopStarted() {
        runOnUiThread(() -> {
            godotReady = true;
            if (status != null) status.setText("Godot 3D berjalan. Menyiapkan permukaan video…");
            locateGodotSurface(0);
        });
    }

    private void locateGodotSurface(int attempt) {
        if (godotFragment == null || godotFragment.getView() == null) {
            if (attempt < 60) new android.os.Handler(getMainLooper()).postDelayed(() -> locateGodotSurface(attempt + 1), 500);
            else if (status != null) status.setText("Tampilan Godot belum tersedia. Buka kembali pratinjau 3D.");
            return;
        }
        SurfaceView found = findSurfaceView(godotFragment.getView());
        if (found != null && found != godotSurface) {
            godotSurface = found;
            godotSurfaceCallbackRegistered = false;
        }
        if (godotSurface != null && !godotSurfaceCallbackRegistered) {
            godotSurface.getHolder().addCallback(new android.view.SurfaceHolder.Callback() {
                @Override public void surfaceCreated(android.view.SurfaceHolder holder) { runOnUiThread(() -> updateGodotRenderAvailability()); }
                @Override public void surfaceChanged(android.view.SurfaceHolder holder, int format, int width, int height) { runOnUiThread(() -> updateGodotRenderAvailability()); }
                @Override public void surfaceDestroyed(android.view.SurfaceHolder holder) {
                    runOnUiThread(() -> {
                        if (renderButton != null) {
                            renderButton.setEnabled(false);
                            renderButton.setText("MENUNGGU RENDERER 3D");
                        }
                        if (status != null) status.setText("Permukaan Godot ditutup. Render dinonaktifkan sementara.");
                    });
                }
            });
            godotSurfaceCallbackRegistered = true;
        }
        if (updateGodotRenderAvailability()) return;
        if (attempt < 60) {
            new android.os.Handler(getMainLooper()).postDelayed(() -> locateGodotSurface(attempt + 1), 500);
        } else if (status != null) {
            status.setText("Permukaan video Godot belum siap. Render tetap dinonaktifkan demi mencegah MP4 kosong.");
        }
    }

    private boolean updateGodotRenderAvailability() {
        boolean ready = godotReady && godotSurface != null
                && godotSurface.getHolder().getSurface() != null
                && godotSurface.getHolder().getSurface().isValid();
        if (renderButton != null) {
            renderButton.setEnabled(ready);
            renderButton.setText(ready ? "RENDER VIDEO 3D" : "MENUNGGU RENDERER 3D");
        }
        if (ready && status != null) status.setText("Renderer 3D siap. Video MP4 akan direkam langsung dari tampilan Godot.");
        return ready;
    }

    private SurfaceView findSurfaceView(View view) {
        if (view instanceof SurfaceView) return (SurfaceView)view;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup)view;
            for (int i=0; i<group.getChildCount(); i++) {
                SurfaceView found = findSurfaceView(group.getChildAt(i));
                if (found != null) return found;
            }
        }
        return null;
    }

    private void startGodotMp4Render() {
        if (!godotReady || godotSurface == null || !godotSurface.getHolder().getSurface().isValid()) {
            toast("Buka pratinjau Godot 3D dan tunggu sampai siap.");
            return;
        }
        int[] seconds={15,30,60,90};
        int selected=Math.max(0,Math.min(duration.getSelectedItemPosition(),seconds.length-1));
        int length=seconds[selected];
        renderButton.setEnabled(false);
        renderButton.setText("MERENDER VIDEO 3D…");
        status.setText("Merekam frame 3D Godot dan mengenkode MP4 H.264. Jangan tutup aplikasi.");
        File target=new File(getCacheDir(),"zhalin-godot-"+System.currentTimeMillis()+".mp4");
        GodotMp4Recorder.record(this,godotSurface,length,target,(file,error)->{
            if(error!=null) {
                status.setText("Render gagal: "+error.getMessage());
                toast("Render 3D gagal: "+error.getMessage());
            } else {
                try {
                    Uri saved=saveVideo(new FileInputStream(file));
                    lastSavedVideoUri=saved;
                    if(exportVideoButton!=null) exportVideoButton.setEnabled(true);
                    status.setText("Video MP4 tersimpan di Movies/ZHALIN. Tekan UNDUH / SIMPAN untuk menyalin ke folder pilihan.");
                    Intent view=new Intent(Intent.ACTION_VIEW);
                    view.setDataAndType(saved,"video/mp4");
                    view.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    try { startActivity(view); } catch(Exception ignored) {}
                } catch(Exception ex) {
                    status.setText("MP4 selesai, tetapi gagal disimpan: "+ex.getMessage());
                }
                if(file.exists()) file.delete();
            }
            renderButton.setText("RENDER VIDEO 3D");
            updateGodotRenderAvailability();
        });
    }

    private void exportLastVideo() {
        if(lastSavedVideoUri==null) { toast("Belum ada video yang berhasil dirender."); return; }
        Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("video/mp4");
        intent.putExtra(Intent.EXTRA_TITLE,"ZHALIN-"+System.currentTimeMillis()+".mp4");
        try { startActivityForResult(intent,EXPORT_VIDEO_REQUEST); }
        catch(Exception ex) { shareLastVideo(); }
    }

    private void shareLastVideo() {
        if(lastSavedVideoUri==null) { toast("Belum ada video yang dapat dibagikan."); return; }
        Intent send=new Intent(Intent.ACTION_SEND);
        send.setType("video/mp4");
        send.putExtra(Intent.EXTRA_STREAM,lastSavedVideoUri);
        send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        send.setClipData(ClipData.newUri(getContentResolver(),"Video ZHALIN",lastSavedVideoUri));
        try { startActivity(Intent.createChooser(send,"Simpan atau bagikan video ZHALIN")); }
        catch(Exception ex) { toast("Tidak ada aplikasi untuk menyimpan video."); }
    }

    private void copyVideoToUri(Uri destination) {
        if(lastSavedVideoUri==null||destination==null) { toast("Lokasi video tidak valid."); return; }
        worker.execute(() -> {
            try(InputStream in=getContentResolver().openInputStream(lastSavedVideoUri);
                OutputStream out=getContentResolver().openOutputStream(destination,"w")) {
                if(in==null||out==null) throw new IOException("Folder tujuan tidak dapat dibuka.");
                byte[] buffer=new byte[65536]; int count; long total=0;
                while((count=in.read(buffer))!=-1) { out.write(buffer,0,count); total+=count; }
                out.flush();
                if(total<1024) throw new IOException("File video hasil salinan kosong atau tidak lengkap.");
                runOnUiThread(() -> { status.setText("Video berhasil disalin ke lokasi pilihan. Ukuran "+(total/1024)+" KB."); toast("Video ZHALIN berhasil disimpan."); });
            } catch(Exception ex) {
                runOnUiThread(() -> { status.setText("Gagal menyalin video: "+ex.getMessage()); toast("Penyimpanan video gagal."); });
            }
        });
    }

    @Override protected void onActivityResult(int requestCode,int resultCode,Intent data) {
        super.onActivityResult(requestCode,resultCode,data);
        if(requestCode==EXPORT_VIDEO_REQUEST) {
            if(resultCode==RESULT_OK&&data!=null&&data.getData()!=null) copyVideoToUri(data.getData());
            else toast("Penyimpanan video dibatalkan.");
            return;
        }
        if(requestCode==PHOTO_REQUEST && resultCode==RESULT_OK && data!=null && data.getData()!=null) {
            Uri u=data.getData();
            try { getContentResolver().takePersistableUriPermission(u,Intent.FLAG_GRANT_READ_URI_PERMISSION); } catch(Exception ignored) {}
            getSharedPreferences(PREFS,MODE_PRIVATE).edit().putString(photoKey(pendingPhotoCharacter),u.toString()).apply();
            toast("Foto referensi "+pendingPhotoCharacter+" tersimpan privat di HP. Foto menjadi panduan visual; kemiripan wajah belum dijamin."); return;
        }
        if(requestCode==DEVICE_AUTH_REQUEST) {
            if(resultCode==RESULT_OK) showMainUi();
            else { Toast.makeText(this,"Akses ZHALIN ditolak.",Toast.LENGTH_SHORT).show(); finish(); }
        }
    }

    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}

    private File voiceFile(String profile) {
        File dir = new File(getFilesDir(), "character_voices");
        if (!dir.exists()) dir.mkdirs();
        String key = profile.equals("Ayah") ? "ayah" : profile.equals("Zhafran") ? "zhafran" : "lintang";
        return new File(dir, key + ".m4a");
    }

    private void chooseVoiceProfile(boolean record) {
        new android.app.AlertDialog.Builder(this).setTitle(record ? "Pilih tokoh untuk direkam" : "Pilih rekaman tokoh")
            .setItems(VOICE_PROFILES, (d, which) -> {
                String profile = VOICE_PROFILES[which];
                if (record) {
                    if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                        activeVoiceProfile = profile;
                        requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, AUDIO_PERMISSION_REQUEST);
                    } else startVoiceRecording(profile);
                } else manageVoiceRecording(profile);
            }).setNegativeButton("Batal", null).show();
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == AUDIO_PERMISSION_REQUEST) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) startVoiceRecording(activeVoiceProfile);
            else toast("Izin mikrofon tidak diberikan. Rekaman tidak dibuat.");
        }
    }

    private void startVoiceRecording(String profile) {
        File output = voiceFile(profile);
        if (output.exists()) output.delete();
        try {
            voiceRecorder = new MediaRecorder();
            voiceRecorder.setAudioSource(MediaRecorder.AudioSource.MIC);
            voiceRecorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            voiceRecorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            voiceRecorder.setAudioEncodingBitRate(128000);
            voiceRecorder.setAudioSamplingRate(44100);
            voiceRecorder.setMaxDuration(60000);
            voiceRecorder.setOutputFile(output.getAbsolutePath());
            voiceRecorder.setOnInfoListener((mr, what, extra) -> {
                if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED) {
                    runOnUiThread(() -> {
                        if (recordingDialog != null) recordingDialog.dismiss();
                        stopVoiceRecording(true);
                    });
                }
            });
            voiceRecorder.prepare();
            voiceRecorder.start();
            LinearLayout panel = new LinearLayout(this);
            panel.setOrientation(LinearLayout.VERTICAL);
            TextView instruction = new TextView(this);
            instruction.setText("Sedang merekam suara " + profile + ". Ucapkan beberapa kalimat dengan jelas dan alami. Maksimal 60 detik. Tekan SIMPAN setelah selesai.");
            instruction.setPadding(24, 18, 24, 18);
            panel.addView(instruction);
            recordingDialog = new android.app.AlertDialog.Builder(this).setTitle("Rekam suara " + profile)
                .setView(panel).setPositiveButton("SIMPAN REKAMAN", (d, w) -> stopVoiceRecording(true))
                .setNegativeButton("BATAL", (d, w) -> stopVoiceRecording(false))
                .setOnCancelListener(d -> stopVoiceRecording(false)).create();
            recordingDialog.show();
        } catch (Exception ex) {
            releaseVoiceRecorder();
            if (output.exists()) output.delete();
            toast("Tidak dapat memulai rekaman: " + ex.getMessage());
        }
    }

    private void stopVoiceRecording(boolean save) {
        boolean valid = false;
        try {
            if (voiceRecorder != null) {
                voiceRecorder.stop();
                valid = true;
            }
        } catch (Exception ignored) {
            valid = false;
        } finally {
            releaseVoiceRecorder();
        }
        File file = voiceFile(activeVoiceProfile);
        if (save && valid && file.exists() && file.length() > 2048) {
            toast("Rekaman suara " + activeVoiceProfile + " tersimpan privat di HP.");
        } else {
            if (file.exists()) file.delete();
            toast(save ? "Rekaman terlalu singkat atau gagal disimpan." : "Rekaman dibatalkan.");
        }
        activeVoiceProfile = "";
        recordingDialog = null;
    }

    private void releaseVoiceRecorder() {
        if (voiceRecorder != null) {
            try { voiceRecorder.reset(); } catch (Exception ignored) {}
            try { voiceRecorder.release(); } catch (Exception ignored) {}
            voiceRecorder = null;
        }
    }

    private void manageVoiceRecording(String profile) {
        File file = voiceFile(profile);
        if (!file.exists() || file.length() == 0) {
            toast("Belum ada rekaman untuk " + profile + ".");
            return;
        }
        String[] actions = {"Putar rekaman", "Hapus rekaman"};
        new android.app.AlertDialog.Builder(this).setTitle(profile + " • rekaman tersimpan")
            .setItems(actions, (d, which) -> {
                if (which == 0) {
                    try {
                        MediaPlayer player = new MediaPlayer();
                        player.setDataSource(file.getAbsolutePath());
                        player.setOnCompletionListener(mp -> mp.release());
                        player.setOnErrorListener((mp, what, extra) -> { mp.release(); toast("Rekaman tidak dapat diputar."); return true; });
                        player.prepare();
                        player.start();
                    } catch (Exception ex) { toast("Gagal memutar rekaman."); }
                } else {
                    if (file.delete()) toast("Rekaman " + profile + " dihapus dari HP.");
                    else toast("Rekaman tidak dapat dihapus.");
                }
            }).show();
    }
    private void showProjectMenu(android.view.View anchor) {
        PopupMenu menu=new PopupMenu(this,anchor);
        menu.getMenu().add("Proyek baru");
        menu.getMenu().add("Buat Prompt AI (Gemini / ChatGPT)");
        menu.getMenu().add("Draft: simpan / buka proyek");
        menu.getMenu().add("Foto referensi karakter");
        menu.setOnMenuItemClickListener(item->{
            String title=item.getTitle().toString();
            if(title.equals("Proyek baru")) newProject();
            else if(title.startsWith("Buat Prompt")) promptAssistant();
            else if(title.startsWith("Draft")) draftMenu();
            else characterPhotoMenu();
            return true;
        });
        menu.show();
    }
    private void newProject(){
        projectName.setText("");prompt.setText("");characters.setText("");dialogue.setText("");speakerVoices.setText("");
        duration.setSelection(0);style.setSelection(0);voice.setSelection(0);result.setText("");status.setText("Proyek baru siap.");
    }
    private String makeAIPrompt() {
        String name=projectName.getText().toString().trim();
        return "Bantu saya mengembangkan proyek video ZHALIN AI berikut. Buat naskah yang siap diproduksi, daftar tokoh orisinal, ciri visual konsisten, pembagian adegan, gerakan kamera, ekspresi, efek suara, dan dialog Bahasa Indonesia. Berikan suara/karakter vokal berbeda untuk setiap tokoh. Jangan mengasumsikan tokoh Zhafran, Lintang, atau Ayah kecuali disebutkan.\n"+
          "JUDUL: "+(name.isEmpty()?"Proyek baru":name)+"\nCERITA: "+prompt.getText()+"\nTOKOH: "+characters.getText()+"\nDIALOG AWAL: "+dialogue.getText()+"\nGAYA VISUAL: "+style.getSelectedItem()+"\nDURASI: "+duration.getSelectedItem()+"\nSUASANA SUARA: "+voice.getSelectedItem()+"\n"+
          "Susun hasil dengan format dialog satu tokoh per baris: Nama Tokoh: kalimat.";
    }
    private void promptAssistant() {
        String draft=makeAIPrompt();
        new android.app.AlertDialog.Builder(this).setTitle("Buat prompt dengan AI")
          .setMessage("Pilih aplikasi Gemini atau ChatGPT melalui menu berbagi. ZHALIN tidak memakai API berbayar atau menyimpan kata sandi. Setelah AI memberi hasil, salin hasilnya lalu tempel ke kolom dialog/naskah ZHALIN.")
          .setPositiveButton("Pilih Gemini / ChatGPT",(d,w)->{
              Intent share=new Intent(Intent.ACTION_SEND); share.setType("text/plain");
              share.putExtra(Intent.EXTRA_TEXT,draft);
              startActivity(Intent.createChooser(share,"Kirim prompt ke aplikasi AI"));
          }).setNeutralButton("Salin prompt",(d,w)->{
              ClipboardManager cm=(ClipboardManager)getSystemService(Context.CLIPBOARD_SERVICE);
              cm.setPrimaryClip(ClipData.newPlainText("Prompt ZHALIN",draft)); toast("Prompt disalin. Buka Gemini atau ChatGPT lalu tempel.");
          }).setNegativeButton("Batal",null).show();
    }
    private JSONObject currentProject() throws Exception {
        JSONObject o=new JSONObject();
        o.put("name",projectName.getText().toString()); o.put("prompt",prompt.getText().toString());
        o.put("characters",characters.getText().toString()); o.put("dialogue",dialogue.getText().toString());
        o.put("speakerVoices",speakerVoices.getText().toString());
        o.put("duration",duration.getSelectedItemPosition()); o.put("style",style.getSelectedItemPosition());
        o.put("voice",voice.getSelectedItemPosition());
        JSONObject photos=new JSONObject(); String[] slots={"Tokoh 1","Tokoh 2","Tokoh 3","Tokoh 4","Tokoh 5","Tokoh 6"};
        for(String slot:slots){String uri=getSharedPreferences(PREFS,MODE_PRIVATE).getString(photoKey(slot),"");if(!uri.isEmpty())photos.put(slot,uri);}
        o.put("photos",photos); o.put("savedAt",System.currentTimeMillis());
        return o;
    }
    private void draftMenu() {
        String[] actions={"Simpan proyek saat ini","Buka draft tersimpan"};
        new android.app.AlertDialog.Builder(this).setTitle("Draft proyek")
          .setItems(actions,(d,which)->{if(which==0)saveDraft();else openDraft();}).show();
    }
    private void saveDraft() {
        final EditText name=field("Nama draft",1); name.setText(projectName.getText());
        new android.app.AlertDialog.Builder(this).setTitle("Simpan draft").setView(name)
          .setPositiveButton("Simpan",(d,w)->{
              try {
                  JSONObject o=currentProject(); String n=name.getText().toString().trim();
                  if(n.isEmpty())n="Proyek "+new java.text.SimpleDateFormat("dd-MM HH:mm",java.util.Locale.getDefault()).format(new java.util.Date());
                  o.put("name",n);
                  android.content.SharedPreferences p=getSharedPreferences(PREFS,MODE_PRIVATE);
                  JSONArray a=new JSONArray(p.getString("drafts","[]")); JSONArray next=new JSONArray(); boolean replaced=false;
                  for(int i=0;i<a.length();i++){JSONObject old=a.getJSONObject(i);if(old.optString("name").equals(n)){if(!replaced){next.put(o);replaced=true;}}else next.put(old);}
                  if(!replaced)next.put(o);
                  p.edit().putString("drafts",next.toString()).apply(); projectName.setText(n);
                  toast("Draft disimpan secara lokal di HP.");
              }catch(Exception ex){toast("Draft gagal disimpan: "+ex.getMessage());}
          }).setNegativeButton("Batal",null).show();
    }
    private void openDraft() {
        try {
            JSONArray a=new JSONArray(getSharedPreferences(PREFS,MODE_PRIVATE).getString("drafts","[]"));
            if(a.length()==0){toast("Belum ada draft tersimpan.");return;}
            String[] names=new String[a.length()];for(int i=0;i<a.length();i++)names[i]=a.getJSONObject(i).optString("name","Draft");
            new android.app.AlertDialog.Builder(this).setTitle("Pilih draft").setItems(names,(d,which)->{
                try {JSONObject o=a.getJSONObject(which);
                    projectName.setText(o.optString("name"));prompt.setText(o.optString("prompt"));
                    characters.setText(o.optString("characters"));dialogue.setText(o.optString("dialogue"));
                    speakerVoices.setText(o.optString("speakerVoices"));
                    JSONObject photos=o.optJSONObject("photos"); if(photos!=null){String[] slots={"Tokoh 1","Tokoh 2","Tokoh 3","Tokoh 4","Tokoh 5","Tokoh 6"};android.content.SharedPreferences.Editor pe=getSharedPreferences(PREFS,MODE_PRIVATE).edit();for(String slot:slots){String uri=photos.optString(slot,"");if(uri.isEmpty())pe.remove(photoKey(slot));else pe.putString(photoKey(slot),uri);}pe.apply();}
                    duration.setSelection(Math.max(0,Math.min(duration.getCount()-1,o.optInt("duration"))));
                    style.setSelection(Math.max(0,Math.min(style.getCount()-1,o.optInt("style"))));
                    voice.setSelection(Math.max(0,Math.min(voice.getCount()-1,o.optInt("voice"))));
                    result.setText("");toast("Draft dibuka.");
                }catch(Exception ex){toast("Draft tidak dapat dibuka.");}
            }).show();
        }catch(Exception ex){toast("Data draft tidak dapat dibaca.");}
    }
    private String photoKey(String character){String project=projectName==null?"":projectName.getText().toString().trim();if(project.isEmpty())project="Proyek baru";return "photo_"+project+"_"+character;}
    private void characterPhotoMenu() {
        String[] people={"Tokoh 1","Tokoh 2","Tokoh 3","Tokoh 4","Tokoh 5","Tokoh 6"};
        new android.app.AlertDialog.Builder(this).setTitle("Foto referensi karakter")
          .setItems(people,(d,which)->{
              pendingPhotoCharacter=people[which];
              String key=photoKey(pendingPhotoCharacter);
              String existing=getSharedPreferences(PREFS,MODE_PRIVATE).getString(key,"");
              String[] actions=existing.isEmpty()?new String[]{"Pilih foto"}:new String[]{"Ganti foto","Hapus foto"};
              new android.app.AlertDialog.Builder(this).setTitle(pendingPhotoCharacter).setItems(actions,(dd,choice)->{
                  if(existing.isEmpty()||choice==0)pickCharacterPhoto();
                  else {getSharedPreferences(PREFS,MODE_PRIVATE).edit().remove(key).apply();toast("Foto referensi dihapus dari ZHALIN.");}
              }).show();
          }).show();
    }
    private void pickCharacterPhoto() {
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT); i.addCategory(Intent.CATEGORY_OPENABLE); i.setType("image/*");
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try{startActivityForResult(i,PHOTO_REQUEST);}catch(Exception ex){toast("Pemilih foto tidak tersedia.");}
    }
    @Override protected void onResume(){super.onResume();}

    private String makeScenes() {
        String idea=prompt.getText().toString().trim();
        String people=characters.getText().toString().trim();
        String look=style.getSelectedItem().toString();
        String cast=people.isEmpty()?"Tokoh sesuai cerita":people;
        return "PEMBUKAAN: "+idea+". Perkenalkan lokasi, waktu, suasana, dan "+cast+". Gaya "+look+".\n"+
            "AKSI UTAMA: "+idea+". Tampilkan aksi utama "+cast+" dengan ekspresi dan gerakan yang jelas. Gaya "+look+".\n"+
            "PENUTUP: Selesaikan cerita "+idea+" dengan akhir yang wajar. Pertahankan penampilan "+cast+". Gaya "+look+".";
    }
    private void buildPlan() {
        String idea=prompt.getText().toString().trim();
        if(idea.isEmpty()){prompt.setError("Tuliskan ide video terlebih dahulu");return;}
        String words=dialogue.getText().toString().trim();
        result.setText("NASKAH PRODUKSI ZHALIN AI\n\nIDE: "+idea+"\nTOKOH: "+
            (characters.getText().toString().trim().isEmpty()?"Tentukan sesuai cerita":characters.getText().toString().trim())+
            "\nDURASI: "+duration.getSelectedItem()+"\nVISUAL: "+style.getSelectedItem()+
            "\nSUARA: "+voice.getSelectedItem()+"\n\n"+makeScenes()+
            "\n\nDIALOG: "+(words.isEmpty()?"Narasi bahasa Indonesia berdasarkan adegan":words)+
            "\n\nCatatan: versi ini menghasilkan animasi 2D ilustratif sederhana; belum menghasilkan manusia realistis atau lip-sync AI.");
    }
    private String voiceId() {
        return voice.getSelectedItemPosition()>=3?"id-ID-ArdiNeural":"id-ID-GadisNeural";
    }
    private int durationSeconds(){return new int[]{15,30,60,90}[duration.getSelectedItemPosition()];}
    private void renderVideo() {
        final String idea = prompt.getText().toString().trim();
        if (idea.isEmpty()) { prompt.setError("Tuliskan ide video terlebih dahulu"); return; }
        if (result.length() == 0) buildPlan();
        final String people = characters.getText().toString().trim();
        final String spoken = dialogue.getText().toString().trim();
        final String selectedStyle = style.getSelectedItem().toString();
        final int seconds = durationSeconds();
        final int voiceStyle = voice.getSelectedItemPosition();
        final String voiceMap = speakerVoices.getText().toString().trim();
        renderButton.setEnabled(false);
        status.setText("Menyiapkan suara dan adegan di HP. Proses dapat memerlukan beberapa menit...");
        worker.execute(() -> {
            try {
                File rendered = LocalVideoRenderer.render(this, idea, people, spoken, seconds, selectedStyle, voiceStyle, voiceMap);
                Uri saved;
                try (InputStream input = new FileInputStream(rendered)) { saved = saveVideo(input); }
                runOnUiThread(() -> {
                    status.setText("Berhasil! Video MP4 tersimpan di Movies/ZHALIN.");
                    renderButton.setEnabled(true);
                    Intent view = new Intent(Intent.ACTION_VIEW);
                    view.setDataAndType(saved, "video/mp4");
                    view.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    try { startActivity(view); } catch (Exception ex) { toast("Video tersimpan di Movies/ZHALIN."); }
                });
            } catch (Exception ex) {
                final String message = ex.getMessage() == null ? "Terjadi kesalahan saat membuat video." : ex.getMessage();
                runOnUiThread(() -> { status.setText("Gagal: " + message); renderButton.setEnabled(true); });
            }
        });
    }
    private void addField(DataOutputStream out,String boundary,String name,String value)throws IOException{
        out.writeBytes("--"+boundary+"\r\n");
        out.writeBytes("Content-Disposition: form-data; name=\""+name+"\"\r\n\r\n");
        out.write(value.getBytes("UTF-8"));out.writeBytes("\r\n");
    }
    private String readText(InputStream in)throws IOException{
        ByteArrayOutputStream b=new ByteArrayOutputStream();byte[] buf=new byte[2048];int n;
        while((n=in.read(buf))!=-1)b.write(buf,0,n);return new String(b.toByteArray(),"UTF-8");
    }
    private Uri saveVideo(InputStream input)throws IOException{
        String name="ZHALIN-"+System.currentTimeMillis()+".mp4";
        if(android.os.Build.VERSION.SDK_INT>=29){
            ContentValues values=new ContentValues();values.put(MediaStore.Video.Media.DISPLAY_NAME,name);
            values.put(MediaStore.Video.Media.MIME_TYPE,"video/mp4");
            values.put(MediaStore.Video.Media.RELATIVE_PATH,Environment.DIRECTORY_MOVIES+"/ZHALIN");
            values.put(MediaStore.Video.Media.IS_PENDING,1);
            Uri uri=getContentResolver().insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI,values);
            if(uri==null)throw new IOException("Tidak bisa membuat file video.");
            try(OutputStream out=getContentResolver().openOutputStream(uri)){
                if(out==null)throw new IOException("Tidak bisa menyimpan video.");
                byte[] buf=new byte[8192];int n;while((n=input.read(buf))!=-1)out.write(buf,0,n);
            }finally{input.close();}
            ContentValues done=new ContentValues();done.put(MediaStore.Video.Media.IS_PENDING,0);
            getContentResolver().update(uri,done,null,null);return uri;
        }
        File dir=getExternalFilesDir(Environment.DIRECTORY_MOVIES);
        if(dir==null)throw new IOException("Penyimpanan tidak tersedia.");
        File file=new File(dir,name);
        try(OutputStream out=new FileOutputStream(file)){
            byte[] buf=new byte[8192];int n;while((n=input.read(buf))!=-1)out.write(buf,0,n);
        }finally{input.close();}
        return Uri.fromFile(file);
    }
    @Override protected void onDestroy(){
        if (voiceRecorder != null) stopVoiceRecording(false);
        super.onDestroy(); worker.shutdownNow();
    }
}