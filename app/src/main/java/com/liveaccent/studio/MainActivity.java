package com.liveaccent.studio;
import android.app.Activity;
import android.os.Bundle;
import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.speech.*;
import android.speech.tts.*;
import android.widget.*;
import android.graphics.Color;
import java.util.*;
public class MainActivity extends Activity {
 SpeechRecognizer recognizer; TextToSpeech tts; boolean ready=false, listening=false, speaking=false, active=false; TextView status; EditText transcript; Button listen,preview; Switch auto,continuous; Spinner voices; ArrayList<Voice> available=new ArrayList<>(); android.os.Handler handler=new android.os.Handler(android.os.Looper.getMainLooper()); long started;
 public void onCreate(Bundle b){super.onCreate(b); ScrollView scroll=new ScrollView(this); LinearLayout root=new LinearLayout(this);root.setOrientation(1);root.setPadding(32,80,32,40);root.setBackgroundColor(0xff10141f);scroll.addView(root);setContentView(scroll);
 TextView title=new TextView(this);title.setText("LiveAccent");title.setTextSize(36);title.setTextColor(Color.WHITE);root.addView(title);
 status=new TextView(this);status.setText("Initializing American English voice");status.setTextColor(0xff38e8d1);status.setTextSize(18);root.addView(status);
 transcript=new EditText(this);transcript.setTextColor(Color.WHITE);transcript.setHintTextColor(0xffaabbd0);transcript.setHint("Your spoken words appear here");transcript.setMinLines(4);root.addView(transcript);
 voices=new Spinner(this);root.addView(voices);
 auto=new Switch(this);auto.setText("Automatically play American speech");auto.setTextColor(Color.WHITE);auto.setChecked(true);root.addView(auto);
 continuous=new Switch(this);continuous.setText("Repeat listening after playback");continuous.setTextColor(Color.WHITE);root.addView(continuous);
 listen=new Button(this);listen.setText("Start listening");root.addView(listen);listen.setOnClickListener(v->{if(active||listening||speaking){stop();}else if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},1);}else{active=true;start();}});
 preview=new Button(this);preview.setText("Preview American voice");root.addView(preview);preview.setOnClickListener(v->{if(!listening&&!speaking)play();});
 Button clear=new Button(this);clear.setText("Clear transcript");root.addView(clear);clear.setOnClickListener(v->{stop();transcript.setText("");});
 TextView note=new TextView(this);note.setText("Phrase-based speech conversion. Use headphones to prevent feedback. Recognition and voices depend on installed Android services. Original audio recording and live streaming are not included.");note.setTextColor(0xffaabbd0);root.addView(note);
 tts=new TextToSpeech(this,result->{if(result!=TextToSpeech.SUCCESS){status.setText("Speech engine unavailable");return;}int lang=tts.setLanguage(Locale.US);ready=lang>=0;ArrayList<String> labels=new ArrayList<>();Set<Voice> set=tts.getVoices();if(set!=null)for(Voice voice:set){if(Locale.US.equals(voice.getLocale()))available.add(voice);}available.sort((a,c)->Boolean.compare(a.isNetworkConnectionRequired(),c.isNetworkConnectionRequired()));for(Voice voice:available)labels.add(voice.getName()+(voice.isNetworkConnectionRequired()?" (online)":" (local)"));if(labels.isEmpty())labels.add("Default US English");voices.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,labels));status.setText(ready?"Ready • American English":"Install US English voice in Android settings");});
 tts.setOnUtteranceProgressListener(new UtteranceProgressListener(){public void onStart(String id){}public void onDone(String id){runOnUiThread(()->finished());}public void onError(String id){runOnUiThread(()->{stop();status.setText("Speech playback failed");});}});
 }
 void start(){if(!active||listening||speaking)return;if(!SpeechRecognizer.isRecognitionAvailable(this)){stop();status.setText("Install or enable Android speech recognition");return;}if(recognizer!=null)recognizer.destroy();recognizer=SpeechRecognizer.createSpeechRecognizer(this);recognizer.setRecognitionListener(new RecognitionListener(){
 public void onReadyForSpeech(Bundle b){status.setText("Listening…");}public void onBeginningOfSpeech(){}public void onRmsChanged(float r){}public void onBufferReceived(byte[] b){}public void onEndOfSpeech(){status.setText("Recognizing…");}public void onEvent(int t,Bundle b){}
 public void onError(int e){if(!active)return;stop();status.setText("Recognition error "+e+" • tap Start to retry");}
 public void onPartialResults(Bundle b){ArrayList<String> a=b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);if(active&&a!=null&&!a.isEmpty())transcript.setText(a.get(0));}
 public void onResults(Bundle b){if(!active)return;listening=false;ArrayList<String> a=b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);if(a==null||a.isEmpty()){stop();return;}transcript.setText(a.get(0));status.setText("Recognized in "+(System.currentTimeMillis()-started)+" ms (including speech)");if(auto.isChecked())play();else finished();}
 });Intent i=new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);i.putExtra(RecognizerIntent.EXTRA_LANGUAGE,"en-US");i.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS,true);listening=true;started=System.currentTimeMillis();listen.setText("Stop");try{recognizer.startListening(i);}catch(Exception e){stop();status.setText("Could not start recognition");}}
 void play(){if(!ready){stop();status.setText("US English voice not ready");return;}String s=transcript.getText().toString().trim();if(s.isEmpty()){stop();return;}int index=voices.getSelectedItemPosition();if(index>=0&&index<available.size())tts.setVoice(available.get(index));speaking=true;listen.setText("Stop");status.setText("Playing American English");if(tts.speak(s,TextToSpeech.QUEUE_FLUSH,null,"preview")==TextToSpeech.ERROR){stop();status.setText("Playback failed");}}
 void finished(){speaking=false;if(active&&continuous.isChecked()){handler.postDelayed(()->start(),350);}else{active=false;listen.setText("Start listening");status.setText("Ready • preview again or speak");}}
 void stop(){active=false;listening=false;speaking=false;handler.removeCallbacksAndMessages(null);if(recognizer!=null){recognizer.cancel();recognizer.destroy();recognizer=null;}if(tts!=null)tts.stop();listen.setText("Start listening");status.setText("Stopped");}
 public void onRequestPermissionsResult(int r,String[] p,int[] g){super.onRequestPermissionsResult(r,p,g);if(r==1&&g.length>0&&g[0]==0){active=true;start();}}
 protected void onStop(){stop();super.onStop();}protected void onDestroy(){if(tts!=null)tts.shutdown();super.onDestroy();}
}