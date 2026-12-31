package com.zhalin.ai;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaCodecList;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.view.Gravity;
import android.os.Bundle;

import java.io.File;
import java.io.ByteArrayOutputStream;
import java.io.RandomAccessFile;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

final class LocalVideoRenderer {
    private static final int WIDTH = 640;
    private static final int HEIGHT = 352;
    private static final int FPS = 10;
    private static final String MIME_VIDEO = "video/avc";
    private static final String MIME_AUDIO = "audio/mp4a-latm";

    private static final class Sample {
        final ByteBuffer data;
        final MediaCodec.BufferInfo info;
        Sample(ByteBuffer source, MediaCodec.BufferInfo sourceInfo) {
            data = ByteBuffer.allocateDirect(sourceInfo.size);
            ByteBuffer copy = source.duplicate();
            copy.position(sourceInfo.offset);
            copy.limit(sourceInfo.offset + sourceInfo.size);
            data.put(copy);
            data.flip();
            info = new MediaCodec.BufferInfo();
            info.set(0, sourceInfo.size, sourceInfo.presentationTimeUs, sourceInfo.flags & MediaCodec.BUFFER_FLAG_KEY_FRAME);
        }
    }

    private static final class Encoded {
        MediaFormat format;
        final List<Sample> samples = new ArrayList<>();
    }

    private LocalVideoRenderer() {}

    static File render(Context context, String story, String characters, String dialogue,
                       int seconds, String style, int voiceStyle, String speakerVoices) throws Exception {
        File work = new File(context.getCacheDir(), "zhalin-render");
        if (!work.exists() && !work.mkdirs()) throw new IOException("Folder kerja tidak dapat dibuat.");
        File wav = new File(work, "narration.wav");
        File mp4 = new File(work, "video.mp4");
        if (wav.exists()) wav.delete();
        if (mp4.exists()) mp4.delete();

        String spoken = dialogue == null || dialogue.trim().isEmpty() ? story : dialogue;
        if (spoken.length() > 3500) spoken = spoken.substring(0, 3500);
        PcmAudio pcm = synthesizeDialogue(context, spoken, work, voiceStyle, speakerVoices);
        writeWav(wav, pcm);
        Encoded video = encodeVideo(story, characters, dialogue, style, seconds, pcm);
        Encoded audio = encodeAudio(pcm);
        mux(mp4, video, audio);
        wav.delete();
        if (!mp4.exists() || mp4.length() < 1024) throw new IOException("File MP4 tidak berhasil dibuat.");
        return mp4;
    }

    private static final int ADULT_MALE=0, ADULT_FEMALE=1, BOY=2, GIRL=3, NARRATOR=4;
    private static final class DialogueLine { String speaker,text; int kind; }
    private static final class SpeechSpan { int startSample,endSample,kind; }
    private static List<DialogueLine> parseDialogue(String text,String mapping) {
        List<DialogueLine> out=new ArrayList<>();
        for(String row:text.split("\\r?\\n")) {
            String v=row.trim(); if(v.isEmpty()) continue; int c=v.indexOf(':'); if(c<1||c>28)c=v.indexOf('：');
            DialogueLine d=new DialogueLine();
            if(c>0&&c<29){d.speaker=v.substring(0,c).trim();d.text=v.substring(c+1).trim();d.kind=speakerKind(d.speaker,mapping);}
            else{d.speaker="Narator";d.text=v;d.kind=NARRATOR;}
            if(!d.text.isEmpty())out.add(d);
        } return out;
    }
    private static int speakerKind(String speaker,String mapping){
        if(mapping!=null)for(String pair:mapping.split("[;\\n]")){int eq=pair.indexOf("=");if(eq>0&&pair.substring(0,eq).trim().equalsIgnoreCase(speaker.trim())){String v=pair.substring(eq+1).toLowerCase(Locale.ROOT);if(v.contains("anak laki"))return BOY;if(v.contains("anak perempuan"))return GIRL;if(v.contains("pria")||v.contains("laki")||v.contains("male"))return ADULT_MALE;if(v.contains("wanita")||v.contains("perempuan")||v.contains("female"))return ADULT_FEMALE;if(v.contains("narator"))return NARRATOR;}}
        String n=speaker.toLowerCase(Locale.ROOT);
        if(n.contains("lintang")||n.contains("anak perempuan")||n.contains("putri")||n.contains("girl"))return GIRL;
        if(n.contains("zhafran")||n.contains("anak laki")||n.contains("putra")||n.contains("boy"))return BOY;
        if(n.contains("ibu")||n.contains("mama")||n.contains("bunda")||n.contains("wanita")||n.contains("mother"))return ADULT_FEMALE;
        if(n.contains("ayah")||n.contains("bapak")||n.contains("papa")||n.contains("pria")||n.contains("father"))return ADULT_MALE;
        return NARRATOR;
    }
    private static PcmAudio synthesizeDialogue(Context context,String text,File work,int voiceStyle,String mapping)throws Exception{
        List<DialogueLine> lines=parseDialogue(text,mapping);if(lines.isEmpty())throw new IOException("Tuliskan dialog dengan format Nama Tokoh: kalimat.");
        CountDownLatch ready=new CountDownLatch(1);final int[] init={-999};
        TextToSpeech tts=new TextToSpeech(context.getApplicationContext(),st->{init[0]=st;ready.countDown();});
        try{
            if(!ready.await(25,TimeUnit.SECONDS)||init[0]!=TextToSpeech.SUCCESS)throw new IOException("Mesin Text-to-Speech tidak tersedia di HP.");
            int lang=tts.setLanguage(new Locale("id","ID"));
            if(lang==TextToSpeech.LANG_MISSING_DATA||lang==TextToSpeech.LANG_NOT_SUPPORTED)throw new IOException("Pasang data suara Bahasa Indonesia pada pengaturan Text-to-Speech HP.");
            PcmAudio all=new PcmAudio();ByteArrayOutputStream bytes=new ByteArrayOutputStream();
            for(int k=0;k<lines.size();k++){
                DialogueLine line=lines.get(k);setSpeakerVoice(tts,line.kind,voiceStyle);
                File part=new File(work,"dialog-"+k+".wav");if(part.exists())part.delete();
                CountDownLatch done=new CountDownLatch(1);final boolean[] failed={false};final String id="zhalin-"+k+"-"+System.currentTimeMillis();
                tts.setOnUtteranceProgressListener(new UtteranceProgressListener(){
                    @Override public void onStart(String u){}
                    @Override public void onDone(String u){if(id.equals(u))done.countDown();}
                    @Override public void onError(String u){if(id.equals(u)){failed[0]=true;done.countDown();}}
                    @Override public void onError(String u,int e){if(id.equals(u)){failed[0]=true;done.countDown();}}
                });
                if(tts.synthesizeToFile(line.text,new Bundle(),part,id)!=TextToSpeech.SUCCESS)throw new IOException("Gagal membuat suara "+line.speaker+".");
                if(!done.await(90,TimeUnit.SECONDS)||failed[0]||!part.exists()||part.length()<44)throw new IOException("Suara dialog "+line.speaker+" gagal dibuat.");
                PcmAudio p=readWav(part);part.delete();
                if(all.sampleRate==0){all.sampleRate=p.sampleRate;all.channels=p.channels;}
                else if(all.sampleRate!=p.sampleRate||all.channels!=p.channels)throw new IOException("Format suara dialog berbeda. Gunakan mesin Google Text-to-Speech yang sama.");
                SpeechSpan span=new SpeechSpan();span.startSample=bytes.size()/(2*all.channels);bytes.write(p.pcm);span.endSample=bytes.size()/(2*all.channels);span.kind=line.kind;all.spans.add(span);
                bytes.write(new byte[(int)(all.sampleRate*0.32f)*all.channels*2]);
                if(bytes.size()>24*1024*1024)throw new IOException("Dialog terlalu panjang untuk diproses di HP.");
            }
            all.pcm=bytes.toByteArray();return all;
        }finally{tts.stop();tts.shutdown();}
    }
    private static void setSpeakerVoice(TextToSpeech tts,int kind,int voiceStyle){
        // Prefer the highest-quality installed Indonesian voice for the speaker's
        // apparent gender. Keep the engine's default voice as a safe fallback.
        boolean wantFemale=(kind==ADULT_FEMALE||kind==GIRL);
        android.speech.tts.Voice best=null;
        int bestScore=Integer.MIN_VALUE;
        try{
            if(tts.getVoices()!=null)for(android.speech.tts.Voice v:tts.getVoices()){
                if(!"id".equals(v.getLocale().getLanguage()))continue;
                String n=v.getName().toLowerCase(Locale.ROOT);
                boolean female=n.contains("female")||n.contains("woman")||n.contains("feminine");
                boolean male=(n.contains("male")&&!n.contains("female"))||n.contains("masculine")||n.contains("man-");
                if((wantFemale&&!female)||(!wantFemale&&!male))continue;
                // Quality is more important than latency for natural dialogue.
                int score=v.getQuality()*100-v.getLatency();
                if(score>bestScore){best=v;bestScore=score;}
            }
            if(best!=null)tts.setVoice(best);
        }catch(Exception ignored){}
        // Small pitch differences avoid cartoon-like chipmunk voices. A real
        // child timbre requires a dedicated child voice in the TTS engine.
        float pitch,rate;
        if(kind==ADULT_MALE){pitch=.99f;rate=.96f;}
        else if(kind==ADULT_FEMALE){pitch=1.02f;rate=.97f;}
        else if(kind==BOY){pitch=1.06f;rate=.98f;}
        else if(kind==GIRL){pitch=1.08f;rate=.98f;}
        else{pitch=voiceStyle==2?.97f:voiceStyle==3?.94f:1f;rate=voiceStyle==1?1.02f:.97f;}
        tts.setPitch(pitch);tts.setSpeechRate(rate);
    }
    private static void writeWav(File f,PcmAudio p)throws IOException{
        int n=p.pcm.length;try(java.io.FileOutputStream o=new java.io.FileOutputStream(f)){
            o.write(new byte[]{'R','I','F','F'});le32(o,36+n);o.write(new byte[]{'W','A','V','E','f','m','t',' '});le32(o,16);le16(o,1);
            le16(o,p.channels);le32(o,p.sampleRate);le32(o,p.sampleRate*p.channels*2);le16(o,p.channels*2);le16(o,16);
            o.write(new byte[]{'d','a','t','a'});le32(o,n);o.write(p.pcm);
        }
    }
    private static void le16(java.io.OutputStream o,int v)throws IOException{o.write(v&255);o.write((v>>8)&255);}
    private static void le32(java.io.OutputStream o,int v)throws IOException{le16(o,v&65535);le16(o,(v>>>16)&65535);}

    private static final class PcmAudio {
        byte[] pcm;
        int sampleRate;
        int channels;
        List<SpeechSpan> spans=new ArrayList<>();
    }

    private static PcmAudio readWav(File file) throws Exception {
        try (RandomAccessFile in = new RandomAccessFile(file, "r")) {
            if (in.length() < 44) throw new IOException("Berkas suara tidak lengkap.");
            byte[] head = new byte[12];
            in.readFully(head);
            if (head[0] != 'R' || head[1] != 'I' || head[2] != 'F' || head[3] != 'F' ||
                head[8] != 'W' || head[9] != 'A' || head[10] != 'V' || head[11] != 'E') {
                throw new IOException("Format suara TTS bukan WAV PCM yang didukung.");
            }
            int sampleRate = 0, channels = 0, bits = 0;
            long dataOffset = -1, dataSize = 0;
            while (in.getFilePointer() + 8 <= in.length()) {
                byte[] chunk = new byte[8];
                in.readFully(chunk);
                String name = new String(chunk, 0, 4, "US-ASCII");
                long size = uint32(chunk, 4);
                long next = in.getFilePointer() + size + (size & 1);
                if ("fmt ".equals(name)) {
                    int format = readU16(in);
                    channels = readU16(in);
                    sampleRate = (int) readU32(in);
                    readU32(in);
                    readU16(in);
                    bits = readU16(in);
                    if (size > 16) in.seek(in.getFilePointer() + size - 16);
                    if (format != 1) throw new IOException("Audio TTS bukan PCM.");
                } else if ("data".equals(name)) {
                    dataOffset = in.getFilePointer();
                    dataSize = Math.min(size, in.length() - dataOffset);
                    break;
                }
                if (next > in.length()) break;
                in.seek(next);
            }
            if (dataOffset < 0 || sampleRate < 8000 || channels < 1 || channels > 2 || bits != 16) {
                throw new IOException("Format suara tidak didukung (perlu PCM 16-bit mono/stereo).");
            }
            if (dataSize > 24L * 1024 * 1024) throw new IOException("Narasi terlalu panjang untuk diproses di HP.");
            byte[] pcm = new byte[(int) dataSize];
            in.seek(dataOffset);
            in.readFully(pcm);
            PcmAudio result = new PcmAudio();
            result.pcm = pcm; result.sampleRate = sampleRate; result.channels = channels;
            return result;
        }
    }

    private static int readU16(RandomAccessFile in) throws IOException {
        return in.readUnsignedByte() | (in.readUnsignedByte() << 8);
    }
    private static long readU32(RandomAccessFile in) throws IOException {
        return (long) readU16(in) | ((long) readU16(in) << 16);
    }
    private static long uint32(byte[] b, int p) {
        return ((long)b[p] & 255) | (((long)b[p+1] & 255) << 8) |
               (((long)b[p+2] & 255) << 16) | (((long)b[p+3] & 255) << 24);
    }

    private static Encoded encodeVideo(String story, String characters, String dialogue, String style, int seconds, PcmAudio pcm) throws Exception {
        MediaCodec codec = MediaCodec.createEncoderByType(MIME_VIDEO);
        Encoded result = new Encoded();
        int color = chooseYuv420(codec.getCodecInfo());
        MediaFormat format = MediaFormat.createVideoFormat(MIME_VIDEO, WIDTH, HEIGHT);
        format.setInteger(MediaFormat.KEY_COLOR_FORMAT, color);
        format.setInteger(MediaFormat.KEY_BIT_RATE, 650000);
        format.setInteger(MediaFormat.KEY_FRAME_RATE, FPS);
        format.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2);
        codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
        codec.start();
        Bitmap bitmap = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        int totalFrames = seconds * FPS;
        try {
            for (int frame = 0; frame < totalFrames; frame++) {
                int input = codec.dequeueInputBuffer(10000);
                while (input < 0) { drain(codec, result, false); input = codec.dequeueInputBuffer(10000); }
                ByteBuffer buffer = codec.getInputBuffer(input);
                if (buffer == null) throw new IOException("Buffer video tidak tersedia.");
                buffer.clear();
                int scene = Math.min(2, (frame * 3) / totalFrames);
                float maleMouth=mouthLevel(pcm,frame,ADULT_MALE), femaleMouth=mouthLevel(pcm,frame,ADULT_FEMALE);
                float boyMouth=mouthLevel(pcm,frame,BOY), girlMouth=mouthLevel(pcm,frame,GIRL), narratorMouth=mouthLevel(pcm,frame,NARRATOR);
                drawScene(canvas,paint,story,characters,dialogue,style,scene,frame,totalFrames,pcm,maleMouth,femaleMouth,boyMouth,girlMouth,narratorMouth);
                writeYuv(bitmap, buffer, color);
                long pts = frame * 1000000L / FPS;
                codec.queueInputBuffer(input, 0, buffer.position(), pts, 0);
                drain(codec, result, false);
            }
            int input = codec.dequeueInputBuffer(10000);
            while (input < 0) { drain(codec, result, false); input = codec.dequeueInputBuffer(10000); }
            codec.queueInputBuffer(input, 0, 0, totalFrames * 1000000L / FPS, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
            drain(codec, result, true);
        } finally {
            bitmap.recycle();
            codec.stop();
            codec.release();
        }
        if (result.format == null || result.samples.isEmpty()) throw new IOException("Encoder video tidak menghasilkan data.");
        return result;
    }

    private static int chooseYuv420(MediaCodecInfo info) throws IOException {
        for (int value : info.getCapabilitiesForType(MIME_VIDEO).colorFormats) {
            if (value == MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Planar ||
                value == MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420SemiPlanar) return value;
        }
        throw new IOException("Encoder video HP tidak mendukung format YUV420 yang diperlukan.");
    }

    private static void drawScene(Canvas c, Paint p, String story, String characters, String dialogue,
                                  String style,int scene,int frame,int total,PcmAudio pcm,float maleMouth,float femaleMouth,float boyMouth,float girlMouth,float narratorMouth) {
        float t = frame / (float) FPS;
        float phase = (frame % 20) / 20f;
        boolean anime = style.contains("Anime");
        boolean warm = style.contains("Film") || style.contains("Sinematik");
        int sky = anime ? 0xff8fc9ef : warm ? 0xffe8b77e : 0xff9ed8e8;
        c.drawColor(sky);
        String lower = (story + " " + dialogue).toLowerCase(Locale.ROOT);
        boolean beach = lower.contains("pantai") || lower.contains("laut") || lower.contains("ombak");
        boolean school = lower.contains("sekolah") || lower.contains("kelas") || lower.contains("belajar");
        boolean vespaStory = lower.contains("vespa") || lower.contains("skuter");
        boolean forest = lower.contains("hutan") || lower.contains("pohon") || lower.contains("kebun") || vespaStory;
        boolean city = lower.contains("kota") || lower.contains("jalan raya") || lower.contains("gedung");
        boolean space = lower.contains("luar angkasa") || lower.contains("planet") || lower.contains("roket");
        // Scene background now follows the submitted story instead of always drawing the same house.
        p.setColor(0xffffe6a0); c.drawCircle(535, 62, 27, p);
        p.setColor(0xfff5fbff);
        float cloudX = (frame * 1.3f) % 760 - 90;
        if (!space) { c.drawCircle(cloudX, 72, 17, p); c.drawCircle(cloudX+20, 63, 23, p); c.drawCircle(cloudX+43, 74, 16, p); }
        if (space) {
            c.drawColor(0xff101a3a);
            p.setColor(0xfff7f1cf);
            for (int i=0;i<35;i++) c.drawCircle((i*83)%WIDTH,(i*47)%HEIGHT,1.5f,p);
            p.setColor(0xff6678a8); c.drawCircle(510,145,62,p);
            p.setColor(0xff9fc4e8); c.drawCircle(495,128,13,p);
        } else if (beach) {
            p.setColor(0xffe7c46f); c.drawRect(0,190,WIDTH,HEIGHT,p);
            p.setColor(0xff258eb5); c.drawRect(0,125,WIDTH,235,p);
            p.setColor(0xffd7f3f5); c.drawOval(80,165,230,180,p); c.drawOval(360,205,520,220,p);
        } else if (forest) {
            p.setColor(0xff477d58); c.drawRect(0,175,WIDTH,HEIGHT,p);
            for(int i=0;i<7;i++){float tx=35+i*100;p.setColor(0xff684a32);c.drawRect(tx,95,tx+18,275,p);p.setColor(i%2==0?0xff26764b:0xff398b54);c.drawCircle(tx+9,95,48,p);}
        } else if (school) {
            p.setColor(0xffe7d6b5); c.drawRect(370,105,610,255,p);
            p.setColor(0xffbd574b); PathLike.roof(c,p,350,108,490,48,630,108);
            p.setColor(0xff78a96e); c.drawRect(0,255,WIDTH,HEIGHT,p);
        } else if (city) {
            p.setColor(0xff697f96); for(int i=0;i<6;i++){float bx=i*112;p.setColor(0xff60758c);c.drawRect(bx,95+(i%3)*28,bx+75,260,p);p.setColor(0xffffe7a2);for(int wy=120;wy<240;wy+=35)c.drawRect(bx+12,wy,bx+22,wy+12,p);}
            p.setColor(0xff50545a); c.drawRect(0,260,WIDTH,HEIGHT,p);
        } else {
            p.setColor(0xff79b98b); c.drawOval(-80,180,300,285,p); c.drawOval(250,168,720,285,p);
            p.setColor(0xfff1d4a6); c.drawRect(420,142,590,260,p);
            p.setColor(0xff9c5542); PathLike.roof(c,p,405,145,505,82,605,145);
            p.setColor(0xff6a4637); c.drawRect(485,195,526,260,p);
            p.setColor(0xffa9d8e8); c.drawRect(438,166,470,196,p);
            p.setColor(0xff78a96e); c.drawRect(0,255,WIDTH,HEIGHT,p);
        }
        boolean bicycleStory = lower.contains("sepeda") || vespaStory;
        if (vespaStory) {
            float vx = -90 + Math.min(1f, frame/(float)Math.max(1,total))*820;
            drawVespa(c,p,vx,246,phase);
            drawPerson(c,p,vx+5,188,0xff4b4b55,0xffffd0a0,phase,maleMouth);
        } else if (!bicycleStory) {
            // Generic animated characters for other prompts.
            float x = 105 + (float)Math.sin(t*1.3)*28;
            drawPerson(c,p,x,220,0xff356b9a,0xffffd0a0,phase,maleMouth);
            drawPerson(c,p,245 + (float)Math.sin(t*1.3+1)*25,220,0xffbd5b78,0xffffd0a0,1-phase,femaleMouth);
        } else {
            if(scene==0) {
                float x1 = 90 + (frame*2.0f)%(420);
                float x2 = 15 + (frame*1.75f)%(420);
                drawBicycle(c,p,x1,245,0xffe2b84f,phase);
                drawPerson(c,p,x1,202,0xff2766a3,0xffffd0a0,phase,boyMouth);
                drawBicycle(c,p,x2,255,0xffdf7d58,1-phase);
                drawPerson(c,p,x2,212,0xffd85d87,0xffffd0a0,1-phase,girlMouth);
            } else if(scene==1) {
                float vx = -110 + Math.min(1f, frame/(float)Math.max(1,total))*720;
                drawBicycle(c,p,180,245,0xffe2b84f,phase);
                drawPerson(c,p,180,202,0xff2766a3,0xffffd0a0,phase,boyMouth);
                drawBicycle(c,p,95,255,0xffdf7d58,1-phase);
                drawPerson(c,p,95,212,0xffd85d87,0xffffd0a0,1-phase,girlMouth);
                drawVespa(c,p,vx,246,phase);
                drawPerson(c,p,vx+5,188,0xff4b4b55,0xffffd0a0,phase,maleMouth);
            } else {
                drawBicycle(c,p,130,260,0xffe2b84f,phase);
                drawPerson(c,p,130,217,0xff2766a3,0xffffd0a0,phase,boyMouth);
                drawBicycle(c,p,225,260,0xffdf7d58,1-phase);
                drawPerson(c,p,225,217,0xffd85d87,0xffffd0a0,1-phase,girlMouth);
                drawVespa(c,p,355,250,phase);
                drawPerson(c,p,360,191,0xff4b4b55,0xffffd0a0,phase,maleMouth);
            }
        }
        // Show only the dialogue line active at this moment; never burn the whole old script into every frame.
        p.setColor(0xaa102033); c.drawRoundRect(18,14,360,53,12,12,p);
        p.setColor(0xffffffff); p.setTypeface(Typeface.create("sans-serif",Typeface.BOLD)); p.setTextSize(19);
        c.drawText("ZHALIN AI • ADEGAN " + (scene+1),30,40,p);
        p.setTypeface(Typeface.create("sans-serif-medium",Typeface.BOLD)); p.setTextSize(17);
        p.setColor(0xff203448);
        String caption = space ? "Petualangan luar angkasa" : beach ? "Di tepi pantai" : school ? "Di sekolah" : forest ? "Di alam terbuka" : city ? "Di tengah kota" : bicycleStory ? (scene==0?"Mulai bersepeda":scene==1?"Perjalanan berlangsung":"Tiba di tujuan") : (scene==0?"Awal cerita":scene==1?"Aksi utama":"Penutup cerita");
        c.drawRoundRect(18, HEIGHT-48, 390, HEIGHT-12, 10,10,p);
        p.setColor(0xffffffff); c.drawText(caption,30,HEIGHT-25,p);
        String spokenLine = activeDialogueText(pcm, frame, dialogue);
        if (spokenLine.isEmpty()) spokenLine = "";
        if (spokenLine.length() > 115) spokenLine = spokenLine.substring(0, 112) + "...";
        if (!spokenLine.isEmpty()) {
            p.setTextSize(14); p.setTypeface(Typeface.create("sans-serif",Typeface.NORMAL));
            p.setColor(0xdd102033); c.drawRoundRect(18, HEIGHT-104, WIDTH-18, HEIGHT-58, 9,9,p);
            p.setColor(0xffffffff); drawWrapped(c,p,spokenLine,29,HEIGHT-76,WIDTH-58,17,2);
        }
    }

    private static String activeDialogueText(PcmAudio pcm,int frame,String dialogue) {
        List<DialogueLine> lines=parseDialogue(dialogue,"");
        if(lines.isEmpty()||pcm.spans.isEmpty()) return "";
        int sample=(int)((long)frame*pcm.sampleRate/FPS);
        int count=Math.min(lines.size(),pcm.spans.size());
        for(int i=0;i<count;i++){
            SpeechSpan span=pcm.spans.get(i);
            if(sample>=span.startSample && sample<span.endSample) return lines.get(i).speaker+": "+lines.get(i).text;
        }
        return "";
    }

    // Estimate speech activity from synthesized PCM audio and animate mouth opening.
    private static float mouthLevel(PcmAudio pcm,int frame,int kind){
        int fs=(int)((long)frame*pcm.sampleRate/FPS),fe=fs+Math.max(1,pcm.sampleRate/FPS);SpeechSpan active=null;
        for(SpeechSpan sp:pcm.spans)if(sp.kind==kind&&fs<sp.endSample&&fe>sp.startSample){active=sp;break;}
        if(active==null)return 0f;int st=Math.max(fs,active.startSample)*pcm.channels,en=Math.min(fe,active.endSample)*pcm.channels;
        en=Math.min(pcm.pcm.length/2,en);if(st>=en)return 0f;long sum=0;int n=0;
        for(int q=st;q<en;q++){int lo=pcm.pcm[q*2]&255,hi=pcm.pcm[q*2+1];short v=(short)(lo|(hi<<8));sum+=(long)v*v;n++;}
        double rms=Math.sqrt(sum/(double)Math.max(1,n));return Math.max(0f,Math.min(1f,(float)((rms-180.0)/1500.0)));
    }

    private static void drawPerson(Canvas c, Paint p, float x, float y, int shirt, int skin, float phase, float mouth) {
        p.setStrokeWidth(7); p.setStrokeCap(Paint.Cap.ROUND);
        p.setColor(shirt);
        c.drawLine(x,y-4,x-9,y+18,p); c.drawLine(x,y-4,x+13,y+16,p);
        c.drawLine(x,y-25,x,y+5,p);
        c.drawLine(x,y-17,x-14,y-5,p); c.drawLine(x,y-17,x+15,y-7,p);
        p.setColor(skin); c.drawCircle(x,y-39,12,p);
        p.setColor(0xff26364a); c.drawArc(x-12,y-51,x+12,y-29,180,180,false,p);
        p.setColor(0xff26364a); c.drawCircle(x-4,y-40,1.7f,p); c.drawCircle(x+4,y-40,1.7f,p);
        if (mouth > 0.12f) { p.setColor(0xff6b2630); c.drawOval(x-3.5f,y-34,x+3.5f,y-32+mouth*7f,p); }
        else { p.setColor(0xff8b4545); p.setStrokeWidth(1.4f); c.drawLine(x-3,y-32,x+3,y-32,p); }
        p.setColor(shirt);
        float swing=(float)Math.sin(phase*Math.PI*2)*9;
        c.drawLine(x-8,y+17,x-13+swing,y+32,p);
        c.drawLine(x+10,y+16,x+13-swing,y+32,p);
    }

    private static void drawBicycle(Canvas c, Paint p, float x, float y, int frameColor, float phase) {
        float r=25; p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(3);
        p.setColor(0xff263746);
        c.drawCircle(x-29,y,r,p); c.drawCircle(x+31,y,r,p);
        p.setColor(frameColor); p.setStrokeWidth(4);
        c.drawLine(x-29,y,x-5,y-25,p); c.drawLine(x-5,y-25,x+2,y,p);
        c.drawLine(x+2,y,x-29,y,p); c.drawLine(x-29,y,x+31,y,p);
        c.drawLine(x+31,y,x-5,y-25,p); c.drawLine(x-5,y-25,x+13,y-29,p);
        p.setStyle(Paint.Style.FILL); p.setColor(0xff263746);
        c.drawCircle(x-29,y,4,p); c.drawCircle(x+31,y,4,p);
        p.setStrokeWidth(3); p.setColor(0xff263746);
        c.drawLine(x-5,y-25,x-13,y-31,p); c.drawLine(x-13,y-31,x-1,y-31,p);
    }

    private static void drawVespa(Canvas c, Paint p, float x, float y, float phase) {
        p.setColor(0xff3b342d); c.drawCircle(x-31,y+1,14,p); c.drawCircle(x+35,y+1,14,p);
        p.setColor(0xffb47742); c.drawRoundRect(x-43,y-30,x+43,y-5,13,13,p);
        p.setColor(0xffd9b17a); c.drawRoundRect(x-9,y-44,x+30,y-25,9,9,p);
        p.setColor(0xff55483c); c.drawRect(x-10,y-49,x+22,y-43,p);
        p.setColor(0xffffefbd); c.drawCircle(x+43,y-27,5,p);
        p.setColor(0xffe8e1d4); c.drawCircle(x-31,y+1,6,p); c.drawCircle(x+35,y+1,6,p);
    }
    private static final class PathLike {
        static void roof(Canvas c, Paint p, float x1,float y1,float x2,float y2,float x3,float y3) {
            android.graphics.Path path=new android.graphics.Path();
            path.moveTo(x1,y1); path.lineTo(x2,y2); path.lineTo(x3,y3); path.close(); c.drawPath(path,p);
        }
    }

    private static void drawWrapped(Canvas c, Paint p, String text, float x, float y,
                                    float maxWidth, float lineHeight, int maxLines) {
        String[] words = text.replace('\n', ' ').split("\\s+");
        String line = ""; int lines = 0;
        for (String word : words) {
            String candidate = line.isEmpty() ? word : line + " " + word;
            if (p.measureText(candidate) > maxWidth && !line.isEmpty()) {
                c.drawText(line, x, y + lines * lineHeight, p); lines++;
                if (lines >= maxLines) return;
                line = word;
            } else line = candidate;
        }
        if (!line.isEmpty() && lines < maxLines) c.drawText(line, x, y + lines * lineHeight, p);
    }

    private static void writeYuv(Bitmap bitmap, ByteBuffer out, int colorFormat) {
        int[] pixels = new int[WIDTH * HEIGHT];
        bitmap.getPixels(pixels, 0, WIDTH, 0, 0, WIDTH, HEIGHT);
        int ySize = WIDTH * HEIGHT;
        byte[] yuv = new byte[ySize * 3 / 2];
        int uv = ySize;
        for (int y = 0; y < HEIGHT; y++) {
            for (int x = 0; x < WIDTH; x++) {
                int rgb = pixels[y * WIDTH + x];
                int r = (rgb >> 16) & 255, g = (rgb >> 8) & 255, b = rgb & 255;
                int yy = ((66*r + 129*g + 25*b + 128) >> 8) + 16;
                yuv[y * WIDTH + x] = (byte) clamp(yy);
                if ((x & 1) == 0 && (y & 1) == 0) {
                    int u = ((-38*r - 74*g + 112*b + 128) >> 8) + 128;
                    int v = ((112*r - 94*g - 18*b + 128) >> 8) + 128;
                    int pos = uv + (y / 2) * (WIDTH / 2) + x / 2;
                    if (colorFormat == MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Planar) {
                        yuv[pos] = (byte) clamp(u);
                        yuv[uv + ySize/4 + (y/2)*(WIDTH/2) + x/2] = (byte) clamp(v);
                    } else {
                        int semi = uv + (y / 2) * WIDTH + x;
                        yuv[semi] = (byte) clamp(u);
                        yuv[semi + 1] = (byte) clamp(v);
                    }
                }
            }
        }
        out.put(yuv);
    }
    private static int clamp(int v) { return Math.max(0, Math.min(255, v)); }

    private static void drain(MediaCodec codec, Encoded result, boolean end) {
        MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        int idle = 0;
        while (true) {
            int index = codec.dequeueOutputBuffer(info, end ? 10000 : 0);
            if (index == MediaCodec.INFO_TRY_AGAIN_LATER) {
                if (!end || ++idle > 100) return;
            } else if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                result.format = codec.getOutputFormat();
            } else if (index >= 0) {
                ByteBuffer data = codec.getOutputBuffer(index);
                if (data != null && info.size > 0 && (info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                    result.samples.add(new Sample(data, info));
                }
                boolean eos = (info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0;
                codec.releaseOutputBuffer(index, false);
                if (eos) return;
            }
        }
    }

    private static Encoded encodeAudio(PcmAudio pcm) throws Exception {
        MediaCodec codec = MediaCodec.createEncoderByType(MIME_AUDIO);
        Encoded result = new Encoded();
        MediaFormat format = MediaFormat.createAudioFormat(MIME_AUDIO, pcm.sampleRate, pcm.channels);
        format.setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC);
        format.setInteger(MediaFormat.KEY_BIT_RATE, 96000);
        format.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384);
        codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
        codec.start();
        int offset = 0;
        long samplesQueued = 0;
        int bytesPerFrame = pcm.channels * 2;
        try {
            while (offset < pcm.pcm.length) {
                int input = codec.dequeueInputBuffer(10000);
                while (input < 0) { drain(codec, result, false); input = codec.dequeueInputBuffer(10000); }
                ByteBuffer buffer = codec.getInputBuffer(input);
                if (buffer == null) throw new IOException("Buffer audio tidak tersedia.");
                buffer.clear();
                int count = Math.min(buffer.remaining(), pcm.pcm.length - offset);
                count -= count % bytesPerFrame;
                buffer.put(pcm.pcm, offset, count);
                long pts = samplesQueued * 1000000L / pcm.sampleRate;
                samplesQueued += count / bytesPerFrame;
                offset += count;
                codec.queueInputBuffer(input, 0, count, pts, 0);
                drain(codec, result, false);
            }
            int input = codec.dequeueInputBuffer(10000);
            while (input < 0) { drain(codec, result, false); input = codec.dequeueInputBuffer(10000); }
            codec.queueInputBuffer(input, 0, 0, samplesQueued * 1000000L / pcm.sampleRate,
                                   MediaCodec.BUFFER_FLAG_END_OF_STREAM);
            drain(codec, result, true);
        } finally {
            codec.stop();
            codec.release();
        }
        if (result.format == null || result.samples.isEmpty()) throw new IOException("Encoder suara tidak menghasilkan data AAC.");
        return result;
    }

    private static void mux(File output, Encoded video, Encoded audio) throws Exception {
        MediaMuxer muxer = new MediaMuxer(output.getAbsolutePath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
        boolean started = false;
        try {
            int videoTrack = muxer.addTrack(video.format);
            int audioTrack = muxer.addTrack(audio.format);
            muxer.start(); started = true;
            for (Sample sample : video.samples) muxer.writeSampleData(videoTrack, sample.data, sample.info);
            for (Sample sample : audio.samples) muxer.writeSampleData(audioTrack, sample.data, sample.info);
        } finally {
            if (started) muxer.stop();
            muxer.release();
        }
    }
}
