package com.liveaccent.studio;

import android.annotation.SuppressLint;
import android.content.Context;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.Handler;
import android.os.Looper;
import com.k2fsa.sherpa.onnx.*;
import java.io.*;
import java.net.*;
import java.security.MessageDigest;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

/** Continuous local English ASR. No raw microphone data leaves the device. */
final class StreamingAsr {
    static final String REV="672fbf1b30579d6585301139bb363f42a0ad4a24";
    static final String BASE="https://huggingface.co/csukuangfj/sherpa-onnx-streaming-zipformer-en-2023-06-26/resolve/"+REV+"/";
    static final String[] NAMES={"encoder-epoch-99-avg-1-chunk-16-left-128.int8.onnx","decoder-epoch-99-avg-1-chunk-16-left-128.onnx","joiner-epoch-99-avg-1-chunk-16-left-128.int8.onnx","tokens.txt"};
    static final String[] HASHES={"563fde436d16cf7607cf408cd6b30909819d03162652ef389c2450ced3f45ac1","7bf787f90b194b307e5a4ad6a34fadb4e748304c35f78a8d66358a05b13ee6ef","d944208d660d67c8d72cd2acaeac971fa5ceb8c80e76c1968148846fedd6e297"};
    private final File directory;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final AtomicInteger generation=new AtomicInteger();
    private volatile AudioRecord recorder;
    private OnlineRecognizer recognizer;
    volatile boolean ready,loading,closed;
    interface Events {void partial(String text);void phrase(String text);void meter(float value);void error();}
    StreamingAsr(Context c){directory=new File(c.getFilesDir(),"zipformer-en-"+REV);}
    boolean installed(){
        if(!new File(directory,"verified").isFile())return false;
        for(String n:NAMES)if(!new File(directory,n).isFile())return false;
        return true;
    }
    void prepare(boolean download,Consumer<String> progress,Consumer<Boolean> done){
        if(closed||loading)return;
        if(ready){done.accept(true);return;}
        loading=true;
        worker.execute(()->{
            boolean ok=false;
            try{
                if(!installed()){if(!download)throw new IOException("Model missing");install(progress);}
                if(closed)throw new IOException("Closed");
                main.post(()->progress.accept("Initializing continuous speech model…"));
                OnlineTransducerModelConfig t=new OnlineTransducerModelConfig();
                t.setEncoder(new File(directory,NAMES[0]).getAbsolutePath());t.setDecoder(new File(directory,NAMES[1]).getAbsolutePath());t.setJoiner(new File(directory,NAMES[2]).getAbsolutePath());
                OnlineModelConfig model=new OnlineModelConfig();model.setTokens(new File(directory,NAMES[3]).getAbsolutePath());model.setTransducer(t);model.setNumThreads(2);model.setDebug(false);
                OnlineRecognizerConfig cfg=new OnlineRecognizerConfig();cfg.setModelConfig(model);cfg.setEnableEndpoint(true);cfg.setDecodingMethod("greedy_search");
                cfg.setEndpointConfig(new EndpointConfig(new EndpointRule(false,2.4f,0f),new EndpointRule(true,.65f,0f),new EndpointRule(false,0f,8f)));
                recognizer=new OnlineRecognizer(null,cfg);ok=true;ready=true;
            }catch(Exception|LinkageError e){ready=false;if(recognizer!=null){try{recognizer.release();}catch(Exception|LinkageError ignored){}recognizer=null;}}
            finally{loading=false;boolean success=ok;main.post(()->{if(!closed)done.accept(success);});}
        });
    }
    private void install(Consumer<String> progress)throws Exception{
        File temp=new File(directory.getParentFile(),directory.getName()+".part");
        delete(temp);if(directory.getParentFile().getUsableSpace()<160L*1024*1024||!temp.mkdirs())throw new IOException("Storage");
        try{
            for(int i=0;i<NAMES.length;i++){
                if(closed)throw new IOException("Closed");
                final int step=i+1;main.post(()->progress.accept("Downloading English speech model · "+step+"/4"));
                File file=new File(temp,NAMES[i]);MessageDigest digest=MessageDigest.getInstance("SHA-256");
                HttpURLConnection c=(HttpURLConnection)new URL(BASE+NAMES[i]).openConnection();
                c.setConnectTimeout(20000);c.setReadTimeout(30000);c.setRequestProperty("User-Agent","LiveAccent Android");
                long size=0;long max=i==0?80L*1024*1024:i==1?4L*1024*1024:i==2?1024L*1024:32768;
                try{
                    if(c.getResponseCode()!=200)throw new IOException("Download status");
                    try(InputStream in=c.getInputStream();OutputStream out=new BufferedOutputStream(new FileOutputStream(file))){
                        byte[] buf=new byte[65536];int n;while((n=in.read(buf))!=-1){
                            if(closed||Thread.currentThread().isInterrupted())throw new IOException("Cancelled");
                            size+=n;if(size>max)throw new IOException("Model too large");digest.update(buf,0,n);out.write(buf,0,n);
                        }
                    }
                }finally{c.disconnect();}
                StringBuilder hash=new StringBuilder();for(byte b:digest.digest())hash.append(String.format(java.util.Locale.ROOT,"%02x",b&255));
                if(i<3&&!HASHES[i].equals(hash.toString()))throw new IOException("Model checksum");
                if(i==3){if(size<3000||size>12000)throw new IOException("Tokens size");try(BufferedReader r=new BufferedReader(new FileReader(file))){int lines=0;String line;while((line=r.readLine())!=null){if(!line.matches(".+ [0-9]+"))throw new IOException("Tokens format");lines++;}if(lines<400||lines>2000)throw new IOException("Tokens count");}}
            }
            if(!new File(temp,"verified").createNewFile())throw new IOException("Marker");
            delete(directory);if(!temp.renameTo(directory))throw new IOException("Install failed");
        }finally{delete(temp);}
    }
    private static void delete(File f){File[] children=f.listFiles();if(children!=null)for(File child:children)delete(child);f.delete();}
    private void post(int ticket,Runnable callback){main.post(()->{if(!closed&&generation.get()==ticket)callback.run();});}
    @SuppressLint("MissingPermission")
    void start(Events events){
        if(closed||!ready){events.error();return;}
        final int ticket=generation.incrementAndGet();
        worker.execute(()->{
            AudioRecord r=null;OnlineStream stream=null;
            try{
                if(closed||generation.get()!=ticket)return;
                int min=AudioRecord.getMinBufferSize(16000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT);
                if(min<=0)throw new IOException("Microphone format");
                r=new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION,16000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,Math.max(min*2,6400));
                if(r.getState()!=AudioRecord.STATE_INITIALIZED)throw new IOException("Microphone init");
                recorder=r;stream=recognizer.createStream("");r.startRecording();
                if(r.getRecordingState()!=AudioRecord.RECORDSTATE_RECORDING)throw new IOException("Microphone start");
                short[] pcm=new short[1600];String previous="";
                while(!closed&&generation.get()==ticket){
                    int n=r.read(pcm,0,pcm.length);if(n<=0){if(generation.get()!=ticket)break;throw new IOException("Microphone read");}
                    float[] samples=new float[n];double sum=0;
                    for(int i=0;i<n;i++){samples[i]=pcm[i]/32768f;sum+=samples[i]*samples[i];}
                    float level=(float)Math.min(1,Math.sqrt(sum/n)*7);post(ticket,()->events.meter(level));
                    stream.acceptWaveform(samples,16000);
                    while(recognizer.isReady(stream)&&!closed&&generation.get()==ticket)recognizer.decode(stream);
                    String text=recognizer.getResult(stream).getText().trim();
                    if(!text.equals(previous)&&!text.isEmpty()){previous=text;post(ticket,()->events.partial(text));}
                    if(recognizer.isEndpoint(stream)){if(!text.isEmpty())post(ticket,()->events.phrase(text));recognizer.reset(stream);previous="";}
                }
            }catch(Exception|LinkageError e){post(ticket,events::error);}
            finally{
                recorder=null;
                if(r!=null){try{r.stop();}catch(Exception ignored){}r.release();}
                if(stream!=null)try{stream.release();}catch(Exception|LinkageError ignored){}
            }
        });
    }
    void stop(){generation.incrementAndGet();AudioRecord r=recorder;if(r!=null)try{r.stop();}catch(Exception ignored){}}
    void close(){closed=true;stop();worker.execute(()->{if(recognizer!=null)try{recognizer.release();}catch(Exception|LinkageError ignored){}recognizer=null;});worker.shutdown();}
}
