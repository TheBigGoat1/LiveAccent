package com.liveaccent.studio;

import android.content.Context;
import android.graphics.SurfaceTexture;
import android.os.Handler;
import android.os.Looper;
import com.pedro.common.ConnectChecker;
import com.pedro.encoder.input.sources.video.Camera2Source;
import com.pedro.library.rtmp.RtmpStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Owns the camera and encoder while an explicitly authorized direct session is active. */
final class BroadcastController {
    interface Listener { void connecting();void connected();void failed();void bitrate(long bps); }
    private final Context context;private final Listener listener;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private volatile int generation;private volatile boolean connected;
    private volatile GeneratedAudioSource audio;
    private RtmpStream stream;private Camera2Source camera;
    BroadcastController(Context context,Listener listener){this.context=context;this.listener=listener;}
    boolean isConnected(){return connected;}
    boolean offer(short[] pcm){GeneratedAudioSource a=audio;return connected&&a!=null&&a.queue.offer(pcm);}
    void clearAudio(){GeneratedAudioSource a=audio;if(a!=null)a.queue.clear();}
    int queuedMillis(){GeneratedAudioSource a=audio;return a==null?0:a.queue.size()*1000/WavPcm.RATE;}
    void flip(java.util.function.Consumer<Boolean> result){int ticket=generation;worker.execute(()->{
        boolean ok=false;try{if(ticket==generation&&connected&&camera!=null){camera.switchCamera();ok=true;}}catch(Exception ignored){}
        final boolean switched=ok;post(ticket,()->result.accept(switched));
    });}
    private void post(int ticket,Runnable r){main.post(()->{if(ticket==generation)r.run();});}
    void start(SurfaceTexture surface,int width,int height,boolean front,boolean hd,String endpoint){
        final int ticket=++generation;connected=false;
        listener.connecting();
        main.postDelayed(()->{if(ticket==generation&&!connected)listener.failed();},25000);
        worker.execute(()->{
            if(ticket!=generation)return;
            try{
                Camera2Source video=new Camera2Source(context);if(front)video.switchCamera();camera=video;
                GeneratedAudioSource generated=new GeneratedAudioSource();
                RtmpStream next=new RtmpStream(context,new ConnectChecker(){
                    public void onConnectionStarted(String url){}
                    public void onConnectionSuccess(){post(ticket,()->{connected=true;listener.connected();});}
                    public void onConnectionFailed(String reason){post(ticket,listener::failed);}
                    public void onDisconnect(){post(ticket,listener::failed);}
                    public void onAuthError(){post(ticket,listener::failed);}
                    public void onAuthSuccess(){}
                    public void onNewBitrate(long bps){post(ticket,()->listener.bitrate(bps));}
                },video,generated);stream=next;audio=generated;
                if(!next.prepareVideo(hd?1920:1280,hd?1080:720,hd?4200000:2200000,30,2,90)||!next.prepareAudio(WavPcm.RATE,false,96000,false,false))throw new IllegalStateException("Encoder unavailable");
                if(ticket!=generation)return;
                next.startPreview(surface,width,height);
                if(ticket==generation)next.startStream(endpoint);
            }catch(Exception e){post(ticket,listener::failed);}
        });
    }
    void stop(Runnable completion){generation++;connected=false;audio=null;worker.execute(()->{try{if(stream!=null)stream.release();}catch(Exception ignored){}finally{stream=null;camera=null;main.post(completion);}});}
    void close(){stop(()->{});worker.shutdown();}
}
