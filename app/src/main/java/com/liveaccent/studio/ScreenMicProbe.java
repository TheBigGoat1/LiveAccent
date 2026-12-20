package com.liveaccent.studio;

import android.annotation.SuppressLint;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.AudioRecordingConfiguration;
import android.media.MediaRecorder;
import android.os.Build;
import android.os.SystemClock;
import java.util.concurrent.atomic.AtomicBoolean;

/** A short, local input diagnostic. No audio is retained, played or transmitted. */
final class ScreenMicProbe {
    enum Result { SIGNAL, SILENCED, QUIET, UNAVAILABLE, CANCELLED }
    final AtomicBoolean cancelled=new AtomicBoolean();
    private volatile AudioRecord recorder;

    @SuppressLint("MissingPermission")
    Result run(){
        AudioRecord input=null;
        try{
            if(cancelled.get())return Result.CANCELLED;
            int min=AudioRecord.getMinBufferSize(16000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT);
            if(min<=0)return Result.UNAVAILABLE;
            input=new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION,16000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,Math.max(min*2,6400));
            if(input.getState()!=AudioRecord.STATE_INITIALIZED)return Result.UNAVAILABLE;
            recorder=input;
            if(cancelled.get())return Result.CANCELLED;
            input.startRecording();
            if(input.getRecordingState()!=AudioRecord.RECORDSTATE_RECORDING)return Result.UNAVAILABLE;
            short[] buf=new short[320];
            long until=SystemClock.elapsedRealtime()+3000;
            int signal=0;
            while(!cancelled.get()&&SystemClock.elapsedRealtime()<until){
                if(Build.VERSION.SDK_INT>=29){
                    AudioRecordingConfiguration config=input.getActiveRecordingConfiguration();
                    if(config!=null&&config.isClientSilenced())return Result.SILENCED;
                }
                int n=input.read(buf,0,buf.length,AudioRecord.READ_NON_BLOCKING);
                if(n<0)return cancelled.get()?Result.CANCELLED:Result.UNAVAILABLE;
                if(n>0){double energy=0;for(int i=0;i<n;i++){double v=buf[i]/32768.0;energy+=v*v;}if(Math.sqrt(energy/n)>.009)signal++;}
                else SystemClock.sleep(10);
            }
            return cancelled.get()?Result.CANCELLED:signal>=3?Result.SIGNAL:Result.QUIET;
        }catch(Exception e){return cancelled.get()?Result.CANCELLED:Result.UNAVAILABLE;}
        finally{
            recorder=null;
            if(input!=null){try{input.stop();}catch(Exception ignored){}input.release();}
        }
    }
    void cancel(){cancelled.set(true);AudioRecord r=recorder;if(r!=null)try{r.stop();}catch(Exception ignored){}}
}
