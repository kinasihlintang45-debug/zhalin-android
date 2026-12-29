package com.zhalin.ai;

import android.app.Activity;
import android.os.Bundle;
import android.os.Environment;
import android.graphics.Color;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.app.KeyguardManager;
import android.content.Intent;
import android.provider.Settings;
import android.provider.MediaStore;
import android.content.ContentValues;
import android.net.Uri;
import android.view.Gravity;
import android.widget.*;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    private static final int DEVICE_AUTH_REQUEST = 7101;
    private boolean mainUiShown = false;
    private EditText prompt, characters, dialogue, serverUrl, accessToken;
    private Spinner duration, style, voice;
    private TextView result, status;
    private Button renderButton;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();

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
        TextView title=new TextView(this); title.setText("ZHALIN AI"); title.setTextColor(Color.WHITE);
        title.setTextSize(30); title.setGravity(Gravity.CENTER); root.addView(title);
        TextView sub=new TextView(this); sub.setText("VIDEO • CERITA • DIALOG • SUARA");
        sub.setTextColor(Color.rgb(120,220,180)); sub.setTextSize(12); sub.setGravity(Gravity.CENTER);
        sub.setPadding(0,6,0,16); root.addView(sub);

        root.addView(label("1. Ceritakan video yang ingin dibuat"));
        prompt=field("Contoh: Dua saudara bermain di sawah saat sore hari...",4); root.addView(prompt);
        root.addView(label("2. Tokoh dan karakter"));
        characters=field("Nama tokoh, penampilan, pakaian, dan sifat",2); root.addView(characters);
        root.addView(label("3. Dialog yang harus diucapkan"));
        dialogue=field("Tuliskan dialog persisnya, atau kosongkan untuk narasi",3); root.addView(dialogue);
        root.addView(label("4. Durasi video"));
        duration=choices(new String[]{"15 detik","30 detik","60 detik","90 detik"}); root.addView(duration);
        root.addView(label("5. Gaya visual"));
        style=choices(new String[]{"Animasi 3D","Film realistis","Anime","Kartun 2D","Sinematik"}); root.addView(style);
        root.addView(label("6. Gaya suara"));
        voice=choices(new String[]{"Suara natural","Ceria dan ekspresif","Lembut","Dramatis","Narator dokumenter"}); root.addView(voice);

        root.addView(label("7. Alamat server mesin video (HTTPS)"));
        serverUrl=field("Alamat HTTPS server pribadi",1); root.addView(serverUrl);
        root.addView(label("Token akses pribadi server"));
        accessToken=field("Token dari pengelola server",1);
        accessToken.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        root.addView(accessToken);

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
        renderButton=new Button(this); renderButton.setText("BUAT VIDEO MP4"); root.addView(renderButton);
        renderButton.setOnClickListener(v->renderVideo());
        status=new TextView(this); status.setTextColor(Color.rgb(120,220,180));
        status.setTextSize(13); status.setPadding(4,14,4,14); root.addView(status);
        TextView notice=new TextView(this);
        notice.setText("Mesin tahap awal merender kartu adegan dan suara TTS menjadi MP4. Ini belum menghasilkan gambar atau gerakan generatif AI seperti film sungguhan. Server HTTPS pribadi harus disiapkan dan diisi di atas. Jangan bagikan token. ZHALIN tidak meminta izin membaca pesan, panggilan, kontak, galeri, atau notifikasi.");
        notice.setTextColor(Color.LTGRAY); notice.setTextSize(12); root.addView(notice);
        setContentView(scroll);
    }
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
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
            "\n\nCatatan: renderer awal menghasilkan kartu adegan dan audio, belum video generatif AI.");
    }
    private String voiceId() {
        return voice.getSelectedItemPosition()>=3?"id-ID-ArdiNeural":"id-ID-GadisNeural";
    }
    private int durationSeconds(){return new int[]{15,30,60,90}[duration.getSelectedItemPosition()];}
    private void renderVideo() {
        if(prompt.getText().toString().trim().isEmpty()){prompt.setError("Tuliskan ide video terlebih dahulu");return;}
        final String base=serverUrl.getText().toString().trim().replaceAll("/+$","");
        final String token=accessToken.getText().toString().trim();
        if(!base.startsWith("https://") || token.isEmpty()){
            toast("Isi alamat HTTPS dan token server terlebih dahulu. Server belum diaktifkan otomatis.");return;
        }
        if(result.length()==0)buildPlan();
        renderButton.setEnabled(false);status.setText("Mengirim cerita ke mesin video...");
        final String scenes=makeScenes();
        final String spoken=dialogue.getText().toString().trim().isEmpty()?prompt.getText().toString().trim():dialogue.getText().toString().trim();
        final String selectedVoice=voiceId();final int seconds=durationSeconds();
        worker.execute(()->{
            HttpURLConnection conn=null;
            try{
                String boundary="----Zhalin"+UUID.randomUUID().toString().replace("-","");
                conn=(HttpURLConnection)new URL(base+"/render").openConnection();
                conn.setRequestMethod("POST");conn.setDoOutput(true);conn.setConnectTimeout(20000);
                conn.setReadTimeout(180000);conn.setRequestProperty("X-Zhalin-Token",token);
                conn.setRequestProperty("Content-Type","multipart/form-data; boundary="+boundary);
                try(DataOutputStream out=new DataOutputStream(conn.getOutputStream())){
                    addField(out,boundary,"story",scenes);addField(out,boundary,"dialogue",spoken);
                    addField(out,boundary,"voice",selectedVoice);
                    addField(out,boundary,"duration_seconds",String.valueOf(seconds));
                    out.writeBytes("--"+boundary+"--\r\n");out.flush();
                }
                int code=conn.getResponseCode();
                if(code!=200){
                    InputStream es=conn.getErrorStream();
                    String msg=es==null?"Server menolak permintaan.":readText(es);
                    throw new IOException("Server ("+code+"): "+msg);
                }
                Uri saved=saveVideo(conn.getInputStream());
                runOnUiThread(()->{
                    status.setText("Video MP4 tersimpan di Movies/ZHALIN.");
                    renderButton.setEnabled(true);
                    Intent view=new Intent(Intent.ACTION_VIEW);view.setDataAndType(saved,"video/mp4");
                    view.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    try{startActivity(view);}catch(Exception ex){toast("Video tersimpan di Movies/ZHALIN.");}
                });
            }catch(Exception ex){
                final String message=ex.getMessage()==null?"Kesalahan koneksi":ex.getMessage();
                runOnUiThread(()->{status.setText("Gagal: "+message);renderButton.setEnabled(true);});
            }finally{if(conn!=null)conn.disconnect();}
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
    @Override protected void onDestroy(){super.onDestroy();worker.shutdownNow();}
}