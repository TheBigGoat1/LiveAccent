package com.liveaccent.studio;

import com.pedro.encoder.Frame;
import com.pedro.encoder.input.audio.GetMicrophoneData;
import com.pedro.encoder.input.sources.audio.AudioSource;
import com.pedro.common.TimeUtils;

/** Encoder source reads ONLY synthetic PCM and pads idle intervals with silence. */
final class GeneratedAudioSource extends AudioSource {
    final PcmQueue queue=new PcmQueue(WavPcm.RATE*20);
    private volatile Thread worker;
    @Override protected boolean create(int sampleRate,boolean isStereo,boolean echoCanceler,boolean noiseSuppressor){return sampleRate==WavPcm.RATE&&!isStereo;}
    @Override public synchronized void start(GetMicrophoneData callback){
        if(worker!=null)return;
        Thread t=new Thread(()->{
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_AUDIO);
            final int samples=1024;final long interval=1_000_000_000L*samples/WavPcm.RATE;long next=System.nanoTime();
            while(worker==Thread.currentThread()&&!Thread.currentThread().isInterrupted()){
                byte[] pcm=queue.read(samples);
                callback.inputPCMData(new Frame(pcm,0,pcm.length,TimeUtils.getCurrentTimeMicro()));
                next+=interval;long now=System.nanoTime();if(next<now-interval)next=now+interval;
                java.util.concurrent.locks.LockSupport.parkNanos(Math.max(0,next-now));
            }
        },"LiveAccent synthetic PCM");worker=t;t.start();
    }
    @Override public synchronized void stop(){Thread t=worker;worker=null;if(t!=null){t.interrupt();try{t.join(300);}catch(InterruptedException e){Thread.currentThread().interrupt();}}queue.clear();}
    @Override public boolean isRunning(){return worker!=null;}
    @Override public void release(){stop();}
}
