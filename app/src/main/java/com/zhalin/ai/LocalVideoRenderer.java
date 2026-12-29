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
                       int seconds, String style, int voiceStyle) throws Exception {
        File work = new File(context.getCacheDir(), "zhalin-render");
        if (!work.exists() && !work.mkdirs()) throw new IOException("Folder kerja tidak dapat dibuat.");
        File wav = new File(work, "narration.wav");
        File mp4 = new File(work, "video.mp4");
        if (wav.exists()) wav.delete();
        if (mp4.exists()) mp4.delete();

        String spoken = dialogue == null || dialogue.trim().isEmpty() ? story : dialogue;
        if (spoken.length() > 3500) spoken = spoken.substring(0, 3500);
        synthesize(context, spoken, wav, voiceStyle);
        PcmAudio pcm = readWav(wav);
        Encoded video = encodeVideo(story, characters, style, seconds);
        Encoded audio = encodeAudio(pcm);
        mux(mp4, video, audio);
        wav.delete();
        if (!mp4.exists() || mp4.length() < 1024) throw new IOException("File MP4 tidak berhasil dibuat.");
        return mp4;
    }

    private static void synthesize(Context context, String text, File output, int voiceStyle) throws Exception {
        CountDownLatch initialized = new CountDownLatch(1);
        CountDownLatch completed = new CountDownLatch(1);
        final int[] initStatus = {-999};
        final int[] synthStatus = {TextToSpeech.ERROR};
        final boolean[] failed = {false};

        TextToSpeech tts = new TextToSpeech(context.getApplicationContext(), status -> {
            initStatus[0] = status;
            initialized.countDown();
        });
        try {
            if (!initialized.await(25, TimeUnit.SECONDS)) throw new IOException("Mesin suara Android tidak merespons.");
            if (initStatus[0] != TextToSpeech.SUCCESS) throw new IOException("Mesin Text-to-Speech tidak tersedia di HP.");
            int language = tts.setLanguage(new Locale("id", "ID"));
            if (language == TextToSpeech.LANG_MISSING_DATA || language == TextToSpeech.LANG_NOT_SUPPORTED) {
                throw new IOException("Pasang data suara Bahasa Indonesia pada pengaturan Text-to-Speech HP.");
            }
            tts.setSpeechRate(voiceStyle == 1 ? 1.12f : voiceStyle == 2 ? 0.88f : voiceStyle == 3 ? 0.92f : 1.0f);
            tts.setPitch(voiceStyle == 1 ? 1.12f : voiceStyle == 2 ? 0.92f : voiceStyle == 3 ? 0.82f : 1.0f);
            final String id = "zhalin-" + System.currentTimeMillis();
            tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                @Override public void onStart(String utteranceId) {}
                @Override public void onDone(String utteranceId) {
                    if (id.equals(utteranceId)) completed.countDown();
                }
                @Override public void onError(String utteranceId) {
                    if (id.equals(utteranceId)) { failed[0] = true; completed.countDown(); }
                }
                @Override public void onError(String utteranceId, int errorCode) {
                    if (id.equals(utteranceId)) { failed[0] = true; completed.countDown(); }
                }
            });
            synthStatus[0] = tts.synthesizeToFile(text, new Bundle(), output, id);
            if (synthStatus[0] != TextToSpeech.SUCCESS) throw new IOException("Mesin suara gagal memulai narasi.");
            if (!completed.await(150, TimeUnit.SECONDS)) throw new IOException("Pembuatan suara terlalu lama. Coba dialog yang lebih singkat.");
            if (failed[0] || !output.exists() || output.length() < 44) throw new IOException("Suara gagal dibuat. Periksa mesin TTS dan data Bahasa Indonesia.");
        } finally {
            tts.stop();
            tts.shutdown();
        }
    }

    private static final class PcmAudio {
        byte[] pcm;
        int sampleRate;
        int channels;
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

    private static Encoded encodeVideo(String story, String characters, String style, int seconds) throws Exception {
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
                drawScene(canvas, paint, story, characters, style, scene, frame, totalFrames);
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

    private static void drawScene(Canvas c, Paint p, String story, String characters,
                                  String style, int scene, int frame, int total) {
        int bg = style.contains("Anime") ? 0xff172a46 : style.contains("Kartun") ? 0xff263b42 :
                 style.contains("3D") ? 0xff202b49 : 0xff111923;
        c.drawColor(bg);
        p.setColor(scene == 1 ? 0xffd39a5b : 0xff69d6b0);
        c.drawRoundRect(34, 34, 606, 44, 8, 8, p);
        p.setColor(0xffe8edf5); p.setTypeface(Typeface.create("sans-serif", Typeface.BOLD)); p.setTextSize(22);
        c.drawText("ZHALIN AI  •  ADEGAN " + (scene + 1), 42, 88, p);
        p.setColor(0xffa9b9cc); p.setTextSize(14); p.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        c.drawText(scene == 0 ? "PEMBUKAAN" : scene == 1 ? "AKSI UTAMA" : "PENUTUP", 44, 120, p);
        p.setColor(0xff24364a); c.drawRoundRect(34, 145, 606, 305, 18, 18, p);
        p.setColor(0xfff5f7fb); p.setTextSize(21); p.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        String heading = scene == 0 ? "Awal cerita" : scene == 1 ? "Perjalanan cerita" : "Akhir cerita";
        c.drawText(heading, 56, 184, p);
        p.setTextSize(17); p.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        String body = scene == 0 ? story : scene == 1 ? "Tokoh: " + (characters.isEmpty() ? "Sesuai cerita" : characters) :
                      "Cerita berakhir dengan wajar. " + story;
        drawWrapped(c, p, body, 56, 220, 510, 25, 3);
        p.setColor(0xff69d6b0);
        float progress = Math.max(0.02f, (frame + 1f) / total);
        c.drawRoundRect(40, 330, 600, 336, 4, 4, p);
        p.setColor(0xffe2b36d);
        c.drawRoundRect(40, 330, 40 + 560 * progress, 336, 4, 4, p);
        p.setColor(0xffa9b9cc); p.setTextSize(12);
        c.drawText("Dibuat langsung di perangkat • " + style, 42, 348, p);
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
