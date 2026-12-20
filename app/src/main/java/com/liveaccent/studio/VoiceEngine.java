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
        void status(String title,String hint);
        void transcript(String text);
        void output(String text,boolean translated);
        void meter(float level);
        void metrics(long latencyMs,int phrases);
        void changed();
        void mediaPlaybackCompleted(boolean sample);
        void queue(int pending,boolean listening);
        void deliver(File wav,java.util.function.Consumer<Boolean> result);
        void flushRemote();
        boolean pcVoiceReady();
        void deliverText(String text,java.util.function.Consumer<Boolean> result);
    }
    final Handler main=new Handler(Looper.getMainLooper());
    final Context context;
    final Listener listener;
    final PhraseQueue pending=new PhraseQueue(3);
    final TranslationBridge translation=new TranslationBridge();
    final NeuralVoice neural;
    final StreamingAsr streaming;
    boolean continuous=true;
    boolean systemMaleConfirmed,pcSession,segmented=true,segmentedDisabled;
    int voiceConfig;
    TextToSpeech tts;
    SpeechRecognizer recognizer;
    MediaPlayer player;
    boolean initialized,ready,active,busy,listening,closed,preparing;
    boolean repeat=true,monitor=true,offline=false,fast=true,testOnly=false;
    int route=0,generation=0,epoch=0,sequence=0,failures=0,phrases=0;
    float speed=1f,pitch=1f;
    String accent="en-US",input="en-US",preferredVoice="",renderId="";
    ArrayList<Voice> voices=new ArrayList<>();
    File rendered;
    long speechEnd,phraseEnd,renderStart;
    VoiceEngine(Context context,Listener listener){
        this.context=context;this.listener=listener;neural=new NeuralVoice(context);streaming=new StreamingAsr(context);
        tts=new TextToSpeech(context,result->main.post(()->{
            if(closed)return;initialized=result==TextToSpeech.SUCCESS;
            if(!neuralMode()||(!neural.ready&&!neural.loading))configureVoice();
            listener.changed();
        }));
        tts.setOnUtteranceProgressListener(new UtteranceProgressListener(){
            @Override public void onStart(String id){}
            @Override public void onDone(String id){main.post(()->onRendered(id));}
            @Override public void onError(String id){main.post(()->{if(id.equals(renderId)&&busy)fail("Speech generation failed","Try another installed voice.");});}
        });
        // Remove abandoned cached utterances after a process crash.
        File[] old=context.getCacheDir().listFiles((dir,name)->name.startsWith("voice-")&&name.endsWith(".wav"));
        if(old!=null)for(File f:old)f.delete();
    }
    boolean needsTranslation(){return StudioConfig.needsTranslation(input,accent);}
    boolean languageReady(){return !needsTranslation()||translation.prepared;}
    boolean neuralMode(){return VoiceProfiles.neural(accent);}
    boolean liveVoiceReady(){return route==7&&listener.pcVoiceReady()||ready;}
    boolean maleReady(){return route==7&&listener.pcVoiceReady()||neuralMode()&&ready||!neuralMode()&&ready&&systemMaleConfirmed;}
    String profileLabel(){return VoiceProfiles.label(accent,preferredVoice);}
    void configureVoice(){
        if(closed)return;
        int config=++voiceConfig;ready=false;voices.clear();
        try{translation.configure(input,accent);}catch(Exception e){translation.close();}
        preparing=false;
        if(neuralMode()){
            String[] ids=VoiceProfiles.ids(accent);if(!ids[0].equals(preferredVoice)&&!ids[1].equals(preferredVoice))preferredVoice=ids[0];
            ready=neural.ready;
            if(ready){voiceStatus();return;}
            listener.status("Male neural voice pack",neural.installed()?"Loading installed voice…":"Tap Download male voice once on Wi-Fi (103 MB). Then it runs on-device.");
            if(neural.installed()&&!neural.loading)neural.prepare(false,v->{if(config==voiceConfig){listener.status("Preparing male voice",v);listener.changed();}},ok->{if(config==voiceConfig&&!closed){ready=ok;voiceStatus();}});
            listener.changed();return;
        }
        if(!initialized){listener.status("Android voice unavailable","Enable text-to-speech or select American/British neural male.");listener.changed();return;}
        Locale locale=StudioConfig.locale(accent);Set<Voice> all=tts.getVoices();
        if(all!=null)for(Voice v:all)if(StudioConfig.sameVoiceLocale(locale,v.getLocale()))voices.add(v);
        voices.sort(Comparator.comparing(Voice::isNetworkConnectionRequired).thenComparing(Comparator.comparingInt(Voice::getQuality).reversed()).thenComparing(Voice::getName));
        int available=tts.setLanguage(locale);ready=available>=TextToSpeech.LANG_AVAILABLE;
        Voice chosen=null;for(Voice v:voices)if(v.getName().equals(preferredVoice)){chosen=v;break;}
        if(chosen==null&&!voices.isEmpty()){chosen=voices.get(0);systemMaleConfirmed=false;}
        if(chosen!=null){ready=tts.setVoice(chosen)==TextToSpeech.SUCCESS;preferredVoice=chosen.getName();}
        else {systemMaleConfirmed=false;if(locale.getLanguage().equals("en")&&!locale.getCountry().isEmpty()&&available<TextToSpeech.LANG_COUNTRY_AVAILABLE)ready=false;}
        tts.setSpeechRate(speed);tts.setPitch(pitch);voiceStatus();
    }
    void voiceStatus(){
        listener.status(!ready?"Voice not ready":!neuralMode()&&!systemMaleConfirmed?"Audition the installed voice":languageReady()?"Ready to speak":"Prepare translation",
            !ready?(neuralMode()?"Download or retry the neural male voice pack.":"Install the selected Android voice."):!neuralMode()&&!systemMaleConfirmed?"Hear AI voice and confirm it is male in Settings before broadcasting.":languageReady()?"Tap Start speaking, then talk naturally.":"Prepare translation over Wi-Fi before starting.");
        listener.changed();
    }
    void prepareMaleVoice(){
        if(closed||running()||!neuralMode()||ready||neural.loading)return;
        final int config=voiceConfig;
        neural.prepare(true,v->{if(config==voiceConfig&&!closed){listener.status("Preparing male voice",v);listener.changed();}},ok->{if(config==voiceConfig&&!closed){ready=ok;voiceStatus();}});listener.changed();
    }
    void prepareLanguages(){
        if(closed||running()||!liveVoiceReady()||languageReady()||preparing)return;
        preparing=true;listener.status("Preparing languages","Connect to Wi-Fi. The language model download may take a few minutes.");listener.changed();
        int ticket=epoch;
        try{translation.prepare(ok->main.post(()->{
            if(closed||ticket!=epoch)return;preparing=false;
            listener.status(ok?"Translation ready":"Language download failed",ok?"Tap Start speaking to translate and generate the selected voice.":"Connect to Wi-Fi and try Prepare languages again.");listener.changed();
        }));}catch(Exception e){preparing=false;listener.status("Language download failed","Try another language or retry on Wi-Fi.");listener.changed();}
    }
    boolean continuousMode(){return continuous&&"en".equals(StudioConfig.language(input))&&StudioConfig.fastPipeline(route,monitor,repeat,fast);}
    void prepareContinuous(){
        if(closed||running()||streaming.loading)return;
        streaming.prepare(true,v->{if(!closed){listener.status("Preparing continuous English",v);listener.changed();}},ok->{if(!closed){listener.status(ok?"Continuous English ready":"Speech model preparation failed",ok?"Tap Start speaking. The mic stays open while AI voice is generated.":"Retry on Wi-Fi or disable continuous English in Settings.");listener.changed();}});listener.changed();
    }
    void listenContinuous(){
        final int ticket=epoch;
        listening=true;notifyState();listener.status("Listening continuously","Speak naturally. Pause briefly between thoughts. Only confirmed text is sent to the voice engine.");
        streaming.start(new StreamingAsr.Events(){
            boolean current(){return !closed&&active&&ticket==epoch&&listening;}
            public void partial(String text){if(current())listener.transcript(text);}
            public void meter(float value){if(current())listener.meter(value);}
            public void phrase(String text){if(!current())return;listener.transcript(text);if(!pending.offer(text,SystemClock.elapsedRealtime())){fail("Speech queue full","Speak in shorter phrases or pause until the receiver catches up.");return;}notifyState();pump();}
            public void error(){if(current())fail("Continuous microphone unavailable","Check microphone permission or disable continuous English in Settings.");}
        });
    }
    boolean fastMode(){return !testOnly&&StudioConfig.fastPipeline(route,monitor,repeat,fast);}
    boolean running(){return active||busy||listening;}
    boolean hasPending(){return busy||pending.size()>0;}
    void start(){
        if(closed||running()||preparing)return;
        if(!liveVoiceReady()){if(neuralMode())prepareMaleVoice();else listener.status("Voice not ready","Open Settings and select an installed voice.");return;}
        if(!maleReady()&&route!=0){listener.status("Confirm male voice first","Audition the voice, then confirm its sound in Settings.");return;}
        if(!languageReady()){prepareLanguages();return;}
        if(continuousMode()&&!streaming.ready){prepareContinuous();return;}
        epoch++;segmentedDisabled=false;pcSession=route==7&&listener.pcVoiceReady();testOnly=false;active=true;failures=0;phrases=0;pending.clear();listener.metrics(-1,0);listener.output("",needsTranslation());notifyState();if(continuousMode())listenContinuous();else listen();
    }
    void notifyState(){listener.queue(pending.size()+(busy?1:0),listening);listener.changed();}
    void disposeRecognizer(){if(recognizer!=null){SpeechRecognizer old=recognizer;recognizer=null;try{old.cancel();old.destroy();}catch(Exception ignored){}}}
    void scheduleListen(long delay){int ticket=epoch;main.postDelayed(()->{if(ticket==epoch)listen();},delay);}
    void listen(){
        if(closed||!active||listening||pending.full()||(!fastMode()&&hasPending()))return;
        int ticket=++generation;
        final boolean segmentRequest=segmented&&!segmentedDisabled&&pcSession&&fastMode()&&Build.VERSION.SDK_INT>=33;
        final SegmentTranscript segments=new SegmentTranscript();
        try{
            disposeRecognizer();
            if(offline){
                if(Build.VERSION.SDK_INT<31||!SpeechRecognizer.isOnDeviceRecognitionAvailable(context)){fail("Offline recognition unavailable","Turn off on-device recognition or install speech data.");return;}
                recognizer=SpeechRecognizer.createOnDeviceSpeechRecognizer(context);
            }else{
                if(!SpeechRecognizer.isRecognitionAvailable(context)){fail("Recognition unavailable","Enable an Android speech recognition service.");return;}
                recognizer=SpeechRecognizer.createSpeechRecognizer(context);
            }
            listening=true;speechEnd=0;notifyState();
            recognizer.setRecognitionListener(new RecognitionListener(){
                boolean current(){return !closed&&active&&ticket==generation&&listening;}
                public void onReadyForSpeech(Bundle b){if(current())listener.status("Listening • speak now",segmentRequest?"Speak naturally. Requesting short confirmed speech segments.":fastMode()?"Speak in short phrases. Voice generation can overlap the next phrase.":"Pause briefly at the end of each phrase.");}
                public void onBeginningOfSpeech(){if(current())listener.status("Listening • speak now","Speak naturally.");}
                public void onRmsChanged(float db){if(current())listener.meter(Math.max(0,Math.min(1,(db+2)/12f)));}
                public void onBufferReceived(byte[] b){}
                public void onEndOfSpeech(){if(current()){speechEnd=SystemClock.elapsedRealtime();listener.meter(0);listener.status("Recognizing phrase","Wait for the listening indicator.");}}
                public void onError(int e){
                    if(!current())return;
                    listening=false;listener.meter(0);notifyState();
                    if(segmentRequest&&!segments.hasSegments()&&e!=SpeechRecognizer.ERROR_NO_MATCH&&e!=SpeechRecognizer.ERROR_SPEECH_TIMEOUT){
                        segmentedDisabled=true;listener.status("Switching speech recognition","Segmented mode unavailable; using regular phrases.");scheduleListen(250);
                    }else if(repeat&&(e==SpeechRecognizer.ERROR_NO_MATCH||e==SpeechRecognizer.ERROR_SPEECH_TIMEOUT)){
                        listener.status("Waiting for speech","Speak again when listening resumes.");scheduleListen(350);
                    }else if(repeat&&retryable(e)&&++failures<=3){
                        listener.status("Recovering recognition","Retry "+failures+" of 3. Check microphone and network.");scheduleListen(500L*failures);
                    }else fail("Recognition paused","Speech service error ("+e+"). Tap Start speaking to retry.");
                }
                String first(Bundle b){
                    ArrayList<String> words=b==null?null:b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                    return words==null||words.isEmpty()||words.get(0)==null?"":words.get(0).trim();
                }
                void enqueue(String text,long ended){
                    if(text.isEmpty())return;
                    listener.transcript(text);
                    if(!pending.offer(text,ended)){fail("Speech queue full","Pause between phrases to keep audio in sync.");return;}
                    notifyState();pump();
                }
                @Override public void onSegmentResults(Bundle b){
                    if(!current())return;
                    String text=segments.segment(first(b));
                    if(!text.isEmpty()){failures=0;listener.status("Listening • segment delivered","Speak naturally; the PC voice is processing confirmed segments.");enqueue(text,SystemClock.elapsedRealtime());}
                }
                @Override public void onEndOfSegmentedSession(){
                    if(!current())return;
                    listening=false;listener.meter(0);notifyState();
                    if(active&&repeat)scheduleListen(100);else finishSessionIfIdle();
                }
                public void onResults(Bundle b){
                    if(!current())return;
                    listening=false;listener.meter(0);failures=0;
                    String text=segments.finalRemainder(first(b));
                    if(text.isEmpty()){
                        notifyState();if(repeat)scheduleListen(150);else finishSessionIfIdle();return;
                    }
                    enqueue(text,speechEnd==0?SystemClock.elapsedRealtime():speechEnd);
                    if(active&&fastMode()&&!pending.full())scheduleListen(100);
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
            if(segmentRequest){
                intent.putExtra(RecognizerIntent.EXTRA_SEGMENTED_SESSION,RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS);
                intent.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS,650L);
            }
            if(offline)intent.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE,true);
            listener.status("Opening microphone","Wait for the listening indicator.");recognizer.startListening(intent);
        }catch(Exception e){fail("Microphone unavailable","Check permission and Android speech settings.");}
    }
    static boolean retryable(int e){return e==SpeechRecognizer.ERROR_RECOGNIZER_BUSY||e==SpeechRecognizer.ERROR_NETWORK||e==SpeechRecognizer.ERROR_NETWORK_TIMEOUT||e==SpeechRecognizer.ERROR_SERVER||e==SpeechRecognizer.ERROR_AUDIO;}
    void preview(String text){
        if(running()||closed||preparing)return;
        if(!ready){if(neuralMode())prepareMaleVoice();else listener.status("Voice not ready","Choose an installed voice.");return;}
        if(!languageReady()){prepareLanguages();return;}
        if(text.trim().isEmpty())text=StudioConfig.language(input).equals("en")?"Hello! Welcome to my live stream. This is LiveAccent.":"";
        if(text.isEmpty()){listener.status("Type a sample first","Enter a short phrase in the spoken-language transcript box.");return;}
        pcSession=false;pending.offer(text,SystemClock.elapsedRealtime());pump();
    }
    void sendTest(String text){
        if(closed||running()||!liveVoiceReady()||!maleReady()||!languageReady()||!(StudioConfig.remote(route)||route==1))return;
        if(text.trim().isEmpty())text=StudioConfig.language(input).equals("en")?"This is LiveAccent. This is the generated male voice test.": "";
        if(text.isEmpty()){listener.status("Type a test phrase","Enter sample words in the source-language transcript.");return;}
        epoch++;pcSession=route==7&&listener.pcVoiceReady();active=true;testOnly=true;phrases=0;pending.offer(text,SystemClock.elapsedRealtime());pump();
    }
    void pump(){
        if(closed||busy)return;
        final PhraseQueue.Phrase phrase=pending.poll();if(phrase==null){finishSessionIfIdle();return;}
        if(!(active&&pcSession?listener.pcVoiceReady():ready)||!languageReady()){fail("Voice not ready","Prepare languages and select an installed voice.");return;}
        busy=true;renderStart=SystemClock.elapsedRealtime();phraseEnd=phrase.endedAt;notifyState();
        final int ticket=epoch;final String id="phrase-"+(++sequence);renderId=id;
        main.postDelayed(()->{if(ticket==epoch&&busy&&id.equals(renderId)&&player==null)fail("Voice preparation timed out","Try a local voice or a shorter phrase.");},25000);
        if(needsTranslation()){
            if(!listening)listener.status("Translating phrase","Preparing on-device translation.");
            try{translation.translate(phrase.text,value->main.post(()->{
                if(!currentRender(ticket,id))return;
                if(value==null||value.trim().isEmpty()){fail("Translation failed","Prepare languages again. Untranslated text was not sent.");return;}
                synthesize(value,id,true);
            }));}catch(Exception e){fail("Translation failed","Prepare languages again.");}
        }else synthesize(phrase.text,id,false);
    }
    boolean currentRender(int ticket,String id){return !closed&&ticket==epoch&&busy&&id.equals(renderId);}
    void synthesize(String text,String id,boolean translated){
        listener.output(text,translated);
        if(active&&pcSession){
            if(!listener.pcVoiceReady()){fail("PC voice disconnected","Reconnect the expressive PC engine.");return;}
            final int ticket=epoch;
            if(!listening)listener.status("Sending text to expressive voice","The PC generates only AI speech.");
            listener.deliverText(text,accepted->{if(!currentRender(ticket,id))return;if(!accepted){fail("PC voice queue unavailable","Pause or reconnect the PC voice.");return;}phrases++;listener.metrics(SystemClock.elapsedRealtime()-phraseEnd,phrases);finishPhrase();});
            return;
        }
        if(!listening)listener.status("Generating AI voice","Preparing transformed speech.");
        if(rendered!=null)rendered.delete();
        rendered=new File(context.getCacheDir(),"voice-"+epoch+"-"+sequence+".wav");
        if(neuralMode()){final File file=rendered;final int ticket=epoch;neural.synthesize(text,VoiceProfiles.speaker(accent,preferredVoice),speed,file,ok->{if(!currentRender(ticket,id)){file.delete();return;}if(ok)onRendered(id);else fail("Neural voice failed","Try a shorter phrase or reload the voice pack.");});return;}
        if(tts.synthesizeToFile(text,new Bundle(),rendered,id)!=TextToSpeech.SUCCESS)fail("Voice generation failed","Try another voice.");
    }
    void onRendered(String id){
        if(closed||!busy||!id.equals(renderId))return;
        if(rendered==null||rendered.length()<44){fail("Audio file unavailable","Try another installed voice.");return;}
        if(active&&StudioConfig.remote(route)){
            if(!listening)listener.status("Sending AI voice","Delivering generated audio to the selected receiver.");
            final int ticket=epoch;
            listener.deliver(rendered,accepted->{
                if(!currentRender(ticket,id))return;
                if(!accepted){fail("Audio delivery interrupted","Check the receiver or pause to let the audio queue drain.");return;}
                playRendered();
            });return;
        }
        playRendered();
    }
    void playRendered(){
        if(active)phrases++;
        if(active&&!StudioConfig.audioOutput(route,monitor)){listener.metrics(SystemClock.elapsedRealtime()-phraseEnd,phrases);finishPhrase();return;}
        try{
            releasePlayer();MediaPlayer p=new MediaPlayer();player=p;
            AudioAttributes.Builder attrs=new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH);
            if(Build.VERSION.SDK_INT>=29)attrs.setAllowedCapturePolicy(active&&StudioConfig.mediaCapture(route)?AudioAttributes.ALLOW_CAPTURE_BY_ALL:AudioAttributes.ALLOW_CAPTURE_BY_NONE);
            p.setAudioAttributes(attrs.build());p.setDataSource(rendered.getAbsolutePath());
            p.setOnPreparedListener(x->{if(closed||player!=x||!busy)return;listener.metrics(SystemClock.elapsedRealtime()-phraseEnd,phrases);listener.status("AI voice playing","Listen to the transformed audio.");x.start();});
            p.setOnCompletionListener(x->{if(player==x){if(active&&route==1)listener.mediaPlaybackCompleted(testOnly);releasePlayer();finishPhrase();}});
            p.setOnErrorListener((x,w,e)->{if(player==x)fail("Audio playback failed","Select another voice or audio output.");return true;});
            p.prepareAsync();
        }catch(Exception e){fail("Audio preview unavailable","Try another installed voice.");}
    }
    void releasePlayer(){if(player!=null){MediaPlayer p=player;player=null;p.release();}}
    void finishPhrase(){
        busy=false;renderId="";if(rendered!=null){rendered.delete();rendered=null;}
        notifyState();
        if(pending.size()>0){pump();if(fastMode()&&!pending.full())scheduleListen(100);return;}
        finishSessionIfIdle();
    }
    void finishSessionIfIdle(){
        if(hasPending())return;
        if(active&&testOnly){active=false;testOnly=false;listener.status("AI test finished",route==1?"Ask the remote listener if the AI sample arrived.":"Check the PC meter and listen on a second device.");}
        else if(active&&repeat){if(!listening){listener.status("Ready for next phrase","Wait for listening before speaking.");scheduleListen(fastMode()?100:220);}}
        else{active=false;listener.status("Ready to speak","Preview the AI voice or start speaking again.");}
        notifyState();
    }
    void stop(){
        epoch++;generation++;streaming.stop();neural.cancelRender();pcSession=false;testOnly=false;active=false;busy=false;listening=false;renderId="";pending.clear();main.removeCallbacksAndMessages(null);
        disposeRecognizer();releasePlayer();if(tts!=null)tts.stop();if(rendered!=null){rendered.delete();rendered=null;}
        listener.flushRemote();listener.meter(0);listener.status(ready?"Ready to speak":"Voice not ready","Session stopped.");notifyState();
        if(preparing){preparing=false;try{translation.configure(input,accent);}catch(Exception ignored){}}
    }
    void fail(String title,String hint){stop();listener.status(title,hint);}
    void close(){stop();closed=true;translation.close();neural.close();streaming.close();if(tts!=null){tts.shutdown();tts=null;}}
}
