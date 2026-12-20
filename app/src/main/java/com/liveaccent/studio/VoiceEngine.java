package com.liveaccent.studio;

import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;
import java.io.File;
import java.util.*;

final class VoiceEngine {
    interface Listener {
        void status(String title, String hint);
        void transcript(String text);
        void meter(float level);
        void metrics(long latencyMs, int phrases);
        void changed();
        void deliver(File wav, java.util.function.Consumer<Boolean> result);
    }
    final Handler main=new Handler(Looper.getMainLooper());
    final Context context;
    final Listener listener;
    TextToSpeech tts;
    SpeechRecognizer recognizer;
    MediaPlayer player;
    boolean initialized, ready, active, busy, listening, closed;
    boolean repeat=true, monitor=true, offline=false;
    int route=0, generation=0, sequence=0, failures=0, phrases=0;
    float speed=1f, pitch=1f;
    String accent="en-US", input="en-US", preferredVoice="", renderId="";
    ArrayList<Voice> voices=new ArrayList<>();
    File rendered;
    long speechEnd, renderStart;
    VoiceEngine(Context context, Listener listener) {
        this.context=context; this.listener=listener;
        tts=new TextToSpeech(context,result->main.post(()->{
            if(closed)return;
            initialized=result==TextToSpeech.SUCCESS;
            if(initialized) configureVoice(); else listener.status("Voice engine unavailable","Install or enable Android text-to-speech.");
            listener.changed();
        }));
        tts.setOnUtteranceProgressListener(new UtteranceProgressListener(){
            @Override public void onStart(String id){}
            @Override public void onDone(String id){main.post(()->onRendered(id));}
            @Override public void onError(String id){main.post(()->{if(id.equals(renderId)&&busy) fail("Speech generation failed","Try another installed voice.");});}
        });
    }
    void configureVoice() {
        if(!initialized||closed)return;
        Locale locale=StudioConfig.locale(accent);
        voices.clear();
        Set<Voice> all=tts.getVoices();
        if(all!=null) for(Voice v:all) if(locale.getLanguage().equals(v.getLocale().getLanguage()) && locale.getCountry().equals(v.getLocale().getCountry())) voices.add(v);
        voices.sort(Comparator.comparing(Voice::isNetworkConnectionRequired).thenComparing(Comparator.comparingInt(Voice::getQuality).reversed()).thenComparing(Voice::getName));
        ready=tts.setLanguage(locale)>=0;
        Voice chosen=null;
        for(Voice v:voices) if(v.getName().equals(preferredVoice)){chosen=v;break;}
        if(chosen==null&&!voices.isEmpty())chosen=voices.get(0);
        if(chosen!=null){ready=tts.setVoice(chosen)==TextToSpeech.SUCCESS;preferredVoice=chosen.getName();}
        tts.setSpeechRate(speed);tts.setPitch(pitch);
        listener.status(ready?"Ready to speak":"Voice not installed",ready?"Tap Start speaking, then talk naturally.":"Choose an installed English accent in Settings.");
        listener.changed();
    }
    boolean running(){return active||busy||listening;}
    void start(){
        if(closed||running())return;
        if(!ready){listener.status("Voice not ready","Open Settings and select an installed voice.");return;}
        active=true;failures=0;phrases=0;listener.metrics(-1,0);listener.changed();listen();
    }
    void disposeRecognizer(){
        if(recognizer!=null){SpeechRecognizer old=recognizer;recognizer=null;old.cancel();old.destroy();}
    }
    void listen(){
        if(closed||!active||busy||listening)return;
        int ticket=++generation;
        try{
            disposeRecognizer();
            if(offline){
                if(Build.VERSION.SDK_INT<31||!SpeechRecognizer.isOnDeviceRecognitionAvailable(context)){fail("Offline recognition unavailable","Turn off Offline recognition in Settings or install speech data.");return;}
                recognizer=SpeechRecognizer.createOnDeviceSpeechRecognizer(context);
            }else{
                if(!SpeechRecognizer.isRecognitionAvailable(context)){fail("Recognition unavailable","Enable an Android speech recognition service.");return;}
                recognizer=SpeechRecognizer.createSpeechRecognizer(context);
            }
            listening=true;speechEnd=0;
            recognizer.setRecognitionListener(new RecognitionListener(){
                boolean current(){return !closed&&active&&ticket==generation&&listening;}
                public void onReadyForSpeech(Bundle b){if(current())listener.status("Listening • speak now","Pause briefly at the end of each phrase.");}
                public void onBeginningOfSpeech(){if(current())listener.status("Listening • speak now","");}
                public void onRmsChanged(float db){if(current())listener.meter(Math.max(0,Math.min(1,(db+2)/12f)));}
                public void onBufferReceived(byte[] b){}
                public void onEndOfSpeech(){if(current()){speechEnd=SystemClock.elapsedRealtime();listener.meter(0);listener.status("Converting speech","");}}
                public void onError(int e){
                    if(!current())return;
                    listening=false;listener.meter(0);
                    if(repeat && (e==SpeechRecognizer.ERROR_NO_MATCH||e==SpeechRecognizer.ERROR_SPEECH_TIMEOUT)){
                        listener.status("Waiting for speech","Still listening — speak when ready.");main.postDelayed(()->listen(),450);
                    }else if(repeat && e==SpeechRecognizer.ERROR_RECOGNIZER_BUSY && ++failures<=3){
                        listener.status("Microphone busy","Retrying speech recognition…");main.postDelayed(()->listen(),850);
                    }else fail("Recognition paused","Microphone or speech service error ("+e+"). Tap Start speaking to retry.");
                }
                public void onResults(Bundle b){
                    if(!current())return;
                    listening=false;listener.meter(0);failures=0;
                    ArrayList<String> words=b==null?null:b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                    if(words==null||words.isEmpty()||words.get(0).trim().isEmpty()){if(repeat)main.postDelayed(()->listen(),350);else finish();return;}
                    String text=words.get(0).trim();listener.transcript(text);
                    if(speechEnd==0)speechEnd=SystemClock.elapsedRealtime();
                    render(text,false);
                }
                public void onPartialResults(Bundle b){
                    if(!current()||b==null)return;
                    ArrayList<String> words=b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                    if(words!=null&&!words.isEmpty())listener.transcript(words.get(0));
                }
                public void onEvent(int e,Bundle b){}
            });
            Intent intent=new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE,input);
            intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS,true);
            if(offline)intent.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE,true);
            listener.status("Opening microphone","Wait for the listening indicator.");
            recognizer.startListening(intent);
        }catch(Exception e){fail("Microphone unavailable","Check permission and Android speech settings.");}
    }
    void preview(String text){if(running()||closed)return;if(text.trim().isEmpty())text="Hello! Welcome to my live stream. This is LiveAccent.";speechEnd=0;render(text,true);}
    void render(String text,boolean preview){
        if(!ready){fail("Voice not ready","Select an installed voice in Settings.");return;}
        busy=true;listener.changed();renderStart=SystemClock.elapsedRealtime();
        listener.status("Generating AI voice","Preparing transformed media audio.");
        if(rendered!=null)rendered.delete();
        rendered=new File(context.getCacheDir(),"voice-"+(++sequence)+".wav");
        renderId="phrase-"+sequence;
        if(tts.synthesizeToFile(text,new Bundle(),rendered,renderId)!=TextToSpeech.SUCCESS)fail("Voice generation failed","Try another voice.");
    }
    void onRendered(String id){
        if(closed||!busy||!id.equals(renderId))return;
        if(rendered==null||rendered.length()<44){fail("Audio file unavailable","Try a different installed voice.");return;}
        if(active&&StudioConfig.remote(route)){
            listener.status("Sending AI voice","Preparing generated audio for the selected receiver.");
            listener.deliver(rendered,accepted->{
                if(closed||!busy||!id.equals(renderId))return;
                if(!accepted){fail("Audio delivery interrupted","Check the connection, or pause to let the audio queue drain.");return;}
                playRendered();
            });
            return;
        }
        playRendered();
    }
    void playRendered(){
        if(active)phrases++;
        if(active&&!StudioConfig.audioOutput(route,monitor)){listener.metrics(SystemClock.elapsedRealtime()-(speechEnd==0?renderStart:speechEnd),phrases);finish();return;}
        try{
            releasePlayer();
            MediaPlayer p=new MediaPlayer();player=p;
            AudioAttributes.Builder attrs=new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH);
            if(Build.VERSION.SDK_INT>=29)attrs.setAllowedCapturePolicy(StudioConfig.mediaCapture(route)?AudioAttributes.ALLOW_CAPTURE_BY_ALL:AudioAttributes.ALLOW_CAPTURE_BY_NONE);
            p.setAudioAttributes(attrs.build());p.setDataSource(rendered.getAbsolutePath());
            p.setOnPreparedListener(x->{if(closed||player!=x||!busy)return;listener.metrics(SystemClock.elapsedRealtime()-(speechEnd==0?renderStart:speechEnd),phrases);listener.status("AI voice playing","Listen to the transformed audio.");x.start();});
            p.setOnCompletionListener(x->{if(player==x){releasePlayer();finish();}});
            p.setOnErrorListener((x,w,e)->{if(player==x)fail("Audio playback failed","Select a different voice or audio output.");return true;});
            p.prepareAsync();
        }catch(Exception e){fail("Audio preview unavailable","Try another installed voice.");}
    }
    void releasePlayer(){if(player!=null){MediaPlayer p=player;player=null;p.release();}}
    void finish(){busy=false;listener.meter(0);if(active&&repeat){listener.status("Ready for next phrase","Wait for listening before speaking.");main.postDelayed(()->listen(),260);}else{active=false;listener.status("Ready to speak","Preview the AI voice or start speaking again.");}listener.changed();}
    void stop(){generation++;active=false;busy=false;listening=false;renderId="";main.removeCallbacksAndMessages(null);disposeRecognizer();releasePlayer();if(tts!=null)tts.stop();if(rendered!=null){rendered.delete();rendered=null;}listener.meter(0);listener.status(ready?"Ready to speak":"Voice not ready","Session stopped.");listener.changed();}
    void fail(String title,String hint){stop();listener.status(title,hint);}
    void close(){stop();closed=true;if(tts!=null){tts.shutdown();tts=null;}}
}
