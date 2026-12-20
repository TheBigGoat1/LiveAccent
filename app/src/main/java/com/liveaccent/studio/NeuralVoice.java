package com.liveaccent.studio;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import com.k2fsa.sherpa.onnx.OfflineTts;
import com.k2fsa.sherpa.onnx.OfflineTtsConfig;
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig;
import com.k2fsa.sherpa.onnx.OfflineTtsKokoroModelConfig;
import com.k2fsa.sherpa.onnx.GeneratedAudio;
import org.apache.commons.compress.archivers.tar.TarArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream;
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream;
import java.io.*;
import java.net.*;
import java.security.MessageDigest;
import java.util.concurrent.*;
import java.util.function.Consumer;

/** On-device, documented male voice; downloads a pinned public model only on explicit request. */
final class NeuralVoice {
    static final String ARCHIVE_URL="https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/kokoro-int8-en-v0_19.tar.bz2";
    static final String ARCHIVE_SHA="c9f0dd393615805b0bab050c340834d5e684e732aec91c0e860cd30e982c08bd";
    private final File modelDir;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private OfflineTts tts;
    volatile boolean ready,loading,closed;
    private volatile int renderGeneration;
    NeuralVoice(Context context){modelDir=new File(context.getFilesDir(),"kokoro-en-v019-int8");}
    boolean installed(){return new File(modelDir,"verified-"+ARCHIVE_SHA).isFile()&&new File(modelDir,"voices.bin").isFile()&&new File(modelDir,"tokens.txt").isFile()&&new File(modelDir,"espeak-ng-data").isDirectory()&&modelFile(modelDir)!=null;}
    private static File modelFile(File dir){File[] f=dir.listFiles((d,n)->n.endsWith(".onnx"));return f!=null&&f.length==1?f[0]:null;}
    void prepare(boolean download,Consumer<String> progress,Consumer<Boolean> done){
        if(closed||loading)return;
        if(ready){done.accept(true);return;}
        if(!download&&!installed()){done.accept(false);return;}
        loading=true;
        worker.execute(()->{
            boolean ok=false;
            try{
                if(!installed()){
                    if(!download)throw new IOException("Model missing");
                    install(progress);
                }
                if(closed)throw new IOException("Closed");
                main.post(()->progress.accept("Loading neural voice…"));
                File model=modelFile(modelDir);if(model==null)throw new IOException("Model missing");
                OfflineTtsKokoroModelConfig kokoro=new OfflineTtsKokoroModelConfig();
                kokoro.setModel(model.getAbsolutePath());kokoro.setVoices(new File(modelDir,"voices.bin").getAbsolutePath());
                kokoro.setTokens(new File(modelDir,"tokens.txt").getAbsolutePath());kokoro.setDataDir(new File(modelDir,"espeak-ng-data").getAbsolutePath());
                OfflineTtsModelConfig config=new OfflineTtsModelConfig();config.setKokoro(kokoro);config.setNumThreads(4);config.setDebug(false);
                OfflineTtsConfig params=new OfflineTtsConfig();params.setModel(config);params.setMaxNumSentences(1);
                // The 0.19 model selects voice and dialect by speaker ID.
                tts=new OfflineTts(null,params);
                if(tts.numSpeakers()!=11||tts.sampleRate()!=24000)throw new IOException("Unexpected model");
                ok=true;ready=true;
            }catch(Exception|LinkageError e){ready=false;if(tts!=null){try{tts.free();}catch(Exception|LinkageError ignored){}tts=null;}}
            finally{loading=false;final boolean success=ok;main.post(()->{if(!closed)done.accept(success);});}
        });
    }
    private void install(Consumer<String> progress)throws Exception{
        File parent=modelDir.getParentFile(),archive=new File(parent,"kokoro-download.part"),temp=new File(parent,"kokoro-extract.part");
        delete(temp);archive.delete();if(parent.getUsableSpace()<350L*1024*1024)throw new IOException("Model storage");
        HttpURLConnection c=(HttpURLConnection)new URL(ARCHIVE_URL).openConnection();c.setConnectTimeout(20000);c.setReadTimeout(25000);c.setRequestProperty("User-Agent","LiveAccent Android");
        MessageDigest digest=MessageDigest.getInstance("SHA-256");long size=0;int shown=-1;
        try{
            if(c.getResponseCode()!=200)throw new IOException("Download status");
            try(InputStream in=c.getInputStream();OutputStream out=new BufferedOutputStream(new FileOutputStream(archive))){
                byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1){
                    if(closed||Thread.currentThread().isInterrupted())throw new IOException("Cancelled");
                    size+=n;if(size>103248205L)throw new IOException("Unexpected download size");
                    digest.update(b,0,n);out.write(b,0,n);int percent=(int)(size*100/103248205L);
                    if(percent/5!=shown){shown=percent/5;final int p=percent;main.post(()->progress.accept("Downloading male voice · "+p+"%"));}
                }
            }
            StringBuilder hex=new StringBuilder();for(byte x:digest.digest())hex.append(String.format(java.util.Locale.ROOT,"%02x",x&255));
            if(size!=103248205L||!ARCHIVE_SHA.equals(hex.toString()))throw new IOException("Voice archive checksum");
            if(!temp.mkdirs())throw new IOException("Model directory");
            main.post(()->progress.accept("Verifying and preparing the voice pack…"));
            try(TarArchiveInputStream tar=new TarArchiveInputStream(new BZip2CompressorInputStream(new BufferedInputStream(new FileInputStream(archive))))){
                TarArchiveEntry e;long expanded=0;String prefix="kokoro-int8-en-v0_19/";
                while((e=tar.getNextTarEntry())!=null){
                    if(closed)throw new IOException("Cancelled");
                    String name=e.getName();if(name.startsWith("./"))name=name.substring(2);
                    if(name.startsWith(prefix))name=name.substring(prefix.length());else if(name.startsWith("kokoro-en-v0_19/"))name=name.substring("kokoro-en-v0_19/".length());
                    if(!(name.endsWith(".onnx")||name.equals("voices.bin")||name.equals("tokens.txt")||name.startsWith("espeak-ng-data")||name.equals("LICENSE")||name.equals("README.md")))continue;if(name.isEmpty())continue;
                    File dest=new File(temp,name);
                    if(!dest.getCanonicalPath().startsWith(temp.getCanonicalPath()+File.separator))throw new IOException("Archive path");
                    if(e.isDirectory()){dest.mkdirs();continue;}
                    if(!e.isFile()||e.isSymbolicLink()||e.isLink())continue;
                    expanded+=e.getSize();if(expanded>300L*1024*1024)throw new IOException("Model size");
                    dest.getParentFile().mkdirs();try(OutputStream out=new BufferedOutputStream(new FileOutputStream(dest))){byte[] b=new byte[65536];int n;while((n=tar.read(b))!=-1)out.write(b,0,n);}
                }
            }
            if(modelFile(temp)==null||!new File(temp,"voices.bin").isFile()||!new File(temp,"tokens.txt").isFile()||!new File(temp,"espeak-ng-data").isDirectory())throw new IOException("Model package incomplete");
            if(!new File(temp,"verified-"+ARCHIVE_SHA).createNewFile())throw new IOException("Marker");
            delete(modelDir);if(!temp.renameTo(modelDir))throw new IOException("Install model");
        }finally{c.disconnect();archive.delete();delete(temp);}
    }
    void synthesize(String text,int speaker,float speed,File wav,Consumer<Boolean> done){
        final int ticket=renderGeneration;worker.execute(()->{
            boolean ok=false;
            try{
                if(!ready||closed||ticket!=renderGeneration)return;
                GeneratedAudio audio=tts.generate(VoiceProfiles.normalize(text),speaker,speed);
                if(ticket!=renderGeneration||closed)return;
                if(audio.getSamples().length<=0||audio.getSamples().length>audio.getSampleRate()*20)throw new IOException("Phrase too long");
                ok=audio.save(wav.getAbsolutePath())&&wav.length()>44;
            }catch(Exception|LinkageError ignored){}finally{
                if(ticket!=renderGeneration||closed){wav.delete();return;}
                final boolean success=ok;main.post(()->{if(!closed&&ticket==renderGeneration)done.accept(success);else wav.delete();});
            }
        });
    }
    void cancelRender(){renderGeneration++;}
    void close(){closed=true;renderGeneration++;worker.execute(()->{if(tts!=null){try{tts.free();}catch(Exception|LinkageError ignored){}tts=null;}});worker.shutdown();}
    private static void delete(File dir){if(dir.isDirectory()){File[] list=dir.listFiles();if(list!=null)for(File f:list)delete(f);}dir.delete();}
}
