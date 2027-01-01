package com.zhalin.ai;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import android.os.Handler;
import android.os.Looper;
import android.view.PixelCopy;
import android.view.SurfaceView;
import java.io.File;
import java.nio.ByteBuffer;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** Captures frames from the actual Godot SurfaceView and encodes them as H.264 MP4. */
final class GodotMp4Recorder {
    interface Callback { void onFinished(File file, Exception error); }
    private static final int W=640, H=360, FPS=10, BITRATE=2_000_000;
    private GodotMp4Recorder() {}

    static void record(Activity activity, SurfaceView source, int seconds, File output, Callback callback) {
        new Thread(() -> {
            MediaCodec codec=null; MediaMuxer muxer=null; Bitmap bitmap=null;
            boolean muxerStarted=false; int track=-1;
            try {
                if(source==null || source.getHolder().getSurface()==null || !source.getHolder().getSurface().isValid())
                    throw new IllegalStateException("Permukaan render Godot 3D belum tersedia.");
                bitmap=Bitmap.createBitmap(W,H,Bitmap.Config.ARGB_8888);
                MediaFormat format=MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC,W,H);
                format.setInteger(MediaFormat.KEY_COLOR_FORMAT,MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420SemiPlanar);
                format.setInteger(MediaFormat.KEY_BIT_RATE,BITRATE);
                format.setInteger(MediaFormat.KEY_FRAME_RATE,FPS);
                format.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL,1);
                codec=MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC);
                codec.configure(format,null,null,MediaCodec.CONFIGURE_FLAG_ENCODE);
                codec.start();
                if(output.exists()) output.delete();
                muxer=new MediaMuxer(output.getAbsolutePath(),MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
                MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();
                long frameCount=(long)seconds*FPS;
                for(int frame=0;frame<frameCount;frame++) {
                    Bitmap captured=Bitmap.createBitmap(W,H,Bitmap.Config.ARGB_8888);
                    CountDownLatch latch=new CountDownLatch(1);
                    final int[] copyResult={PixelCopy.ERROR_UNKNOWN};
                    Handler main=new Handler(Looper.getMainLooper());
                    main.post(() -> PixelCopy.request(source,captured,copyResult::[0],main));
                    if(!latch.await(1,TimeUnit.MILLISECONDS)) { /* callback is installed below by the second request */ }
                    // PixelCopy callback must signal the worker; use a dedicated request.
                    CountDownLatch copied=new CountDownLatch(1);
                    main.post(() -> PixelCopy.request(source,captured,result->{copyResult[0]=result;copied.countDown();},main));
                    if(!copied.await(3,TimeUnit.SECONDS) || copyResult[0]!=PixelCopy.SUCCESS) {
                        captured.recycle(); throw new IllegalStateException("Gagal mengambil frame dari renderer Godot (PixelCopy="+copyResult[0]+").");
                    }
                    int inputIndex;
                    while((inputIndex=codec.dequeueInputBuffer(10_000))<0) drain(codec,muxer,info,false,muxerStarted,track);
                    ByteBuffer input=codec.getInputBuffer(inputIndex);
                    if(input==null) throw new IllegalStateException("Buffer encoder tidak tersedia.");
                    input.clear(); toNv12(captured,input); captured.recycle();
                    codec.queueInputBuffer(inputIndex,0,W*H*3/2,frame*1_000_000L/FPS,0);
                    Drain d=drain(codec,muxer,info,false,muxerStarted,track);
                    muxerStarted=d.started; track=d.track;
                }
                int end;
                while((end=codec.dequeueInputBuffer(10_000))<0) {
                    Drain d=drain(codec,muxer,info,false,muxerStarted,track); muxerStarted=d.started; track=d.track;
                }
                codec.queueInputBuffer(end,0,0,frameCount*1_000_000L/FPS,MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                boolean eos=false;
                while(!eos) {
                    Drain d=drain(codec,muxer,info,true,muxerStarted,track); muxerStarted=d.started; track=d.track; eos=d.eos;
                }
                if(!muxerStarted) throw new IllegalStateException("Encoder tidak menghasilkan track video.");
            } catch(Exception ex) {
                if(output.exists()) output.delete();
                activity.runOnUiThread(()->callback.onFinished(null,ex)); return;
            } finally {
                if(bitmap!=null && !bitmap.isRecycled()) bitmap.recycle();
                if(codec!=null) { try{codec.stop();}catch(Exception ignored){} codec.release(); }
                if(muxer!=null) { try{muxer.stop();}catch(Exception ignored){} muxer.release(); }
            }
            activity.runOnUiThread(()->callback.onFinished(output,null));
        },"zhalin-godot-mp4").start();
    }

    private static final class Drain { boolean started,eos; int track; }
    private static Drain drain(MediaCodec codec,MediaMuxer muxer,MediaCodec.BufferInfo info,boolean wait,boolean started,int track) {
        Drain result=new Drain(); result.started=started; result.track=track;
        int index=codec.dequeueOutputBuffer(info,wait?10_000:0);
        while(index>=0) {
            ByteBuffer data=codec.getOutputBuffer(index);
            if((info.flags&MediaCodec.BUFFER_FLAG_CODEC_CONFIG)!=0) info.size=0;
            if(info.size>0) {
                if(!result.started) throw new IllegalStateException("Format encoder belum siap.");
                data.position(info.offset); data.limit(info.offset+info.size); muxer.writeSampleData(result.track,data,info);
            }
            if((info.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0) result.eos=true;
            codec.releaseOutputBuffer(index,false);
            index=codec.dequeueOutputBuffer(info,0);
        }
        if(index==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
            if(result.started) throw new IllegalStateException("Format encoder berubah.");
            result.track=muxer.addTrack(codec.getOutputFormat()); muxer.start(); result.started=true;
        }
        return result;
    }

    private static void toNv12(Bitmap bitmap,ByteBuffer out) {
        int[] pixels=new int[W*H]; bitmap.getPixels(pixels,0,W,0,0,W,H);
        int ySize=W*H, uv=ySize;
        for(int row=0;row<H;row++) for(int col=0;col<W;col++) {
            int c=pixels[row*W+col], r=(c>>16)&255, g=(c>>8)&255, b=c&255;
            out.put((byte)clamp(((66*r+129*g+25*b+128)>>8)+16));
            if((row&1)==0 && (col&1)==0) {
                out.put(uv++, (byte)clamp(((-38*r-74*g+112*b+128)>>8)+128));
                out.put(uv++, (byte)clamp(((112*r-94*g-18*b+128)>>8)+128));
            }
        }
    }
    private static int clamp(int v){return Math.max(0,Math.min(255,v));}
}
