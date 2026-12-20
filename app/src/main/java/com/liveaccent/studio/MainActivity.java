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
 SpeechRecognizer recognizer; TextToSpeech tts; java.io.File generated; android.media.MediaPlayer player; boolean ready=false, listening=false, speaking=false, active=false; TextView status; EditText transcript; Button listen,preview; Switch auto,continuous; Spinner voices; ArrayList<Voice> available=new ArrayList<>(); android.os.Handler handler=new android.os.Handler(android.os.Looper.getMainLooper()); long started;
 public void onCreate(Bundle b){super.onCreate(b); ScrollView scroll=new ScrollView(this); LinearLayout root=new LinearLayout(this);root.setOrientation(1);root.setPadding(32,80,32,40);root.setBackgroundColor(0xff10141f);scroll.addView(root);setContentView(scroll);
 TextView title=new TextView(this);title.setText("LiveAccent");title.setTextSize(36);title.setTextColor(Color.WHITE);root.addView(title);
 status=new TextView(this);status.setText("Preparing voice studio…");status.setTextColor(0xff38e8d1);status.setTextSize(18);root.addView(status);
 transcript=new EditText(this);transcript.setTextColor(Color.WHITE);transcript.setHintTextColor(0xffaabbd0);transcript.setHint("Your spoken words appear here");transcript.setMinLines(4);root.addView(transcript);
 voices=new Spinner(this);root.addView(voices);
 auto=new Switch(this);auto.setText("Hear transformed voice automatically");auto.setTextColor(Color.WHITE);auto.setChecked(true);root.addView(auto);
 continuous=new Switch(this);continuous.setText("Keep listening after each phrase");continuous.setTextColor(Color.WHITE);continuous.setChecked(true);root.addView(continuous);
 listen=new Button(this);listen.setText("Start speaking");root.addView(listen);listen.setOnClickListener(v->{if(active||listening||speaking){stop();}else if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},1);}else{active=true;start();}});
 preview=new Button(this);preview.setText("Hear AI voice again");root.addView(preview);preview.setOnClickListener(v->{if(!listening&&!speaking)play();});
 Button clear=new Button(this);clear.setText("Clear transcript");root.addView(clear);clear.setOnClickListener(v->{stop();transcript.setText("");});
 TextView note=new TextView(this);note.setText("Speak naturally after tapping Start speaking. Pause briefly between phrases. Use headphones. This version generates digital speech audio for future broadcasting; no live stream is sent yet.");note.setTextColor(0xffaabbd0);root.addView(note);
 tts=new TextToSpeech(this,result->{if(result!=TextToSpeech.SUCCESS){status.setText("Speech engine unavailable");return;}int lang=tts.setLanguage(Locale.US);ready=lang>=0;ArrayList<String> labels=new ArrayList<>();Set<Voice> set=tts.getVoices();if(set!=null)for(Voice voice:set){if(Locale.US.equals(voice.getLocale()))available.add(voice);}available.sort((a,c)->Boolean.compare(a.isNetworkConnectionRequired(),c.isNetworkConnectionRequired()));for(Voice voice:available)labels.add(voice.getName()+(voice.isNetworkConnectionRequired()?" (online)":" (local)"));if(labels.isEmpty())labels.add("Default US English");voices.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,labels));status.setText(ready?"Ready • American English":"Install US English voice in Android settings");});
 tts.setOnUtteranceProgressListener(new UtteranceProgressListener(){public void onStart(String id){}public void onDone(String id){runOnUiThread(()->{if(!speaking)return;if(id.equals("render")){if(auto.isChecked()||!active)monitor();else finished();}else finished();});}public void onError(String id){runOnUiThread(()->{stop();status.setText("Speech playback failed");});}});
 }
 void start(){if(!active||listening||speaking)return;if(!SpeechRecognizer.isRecognitionAvailable(this)){stop();status.setText("Install or enable Android speech recognition");return;}if(recognizer!=null)recognizer.destroy();recognizer=SpeechRecognizer.createSpeechRecognizer(this);recognizer.setRecognitionListener(new RecognitionListener(){
 public void onReadyForSpeech(Bundle b){status.setText("Listening…");}public void onBeginningOfSpeech(){}public void onRmsChanged(float r){}public void onBufferReceived(byte[] b){}public void onEndOfSpeech(){status.setText("Recognizing…");}public void onEvent(int t,Bundle b){}
 public void onError(int e){if(!active)return;stop();status.setText("Recognition error "+e+" • tap Start to retry");}
 public void onPartialResults(Bundle b){ArrayList<String> a=b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);if(active&&a!=null&&!a.isEmpty())transcript.setText(a.get(0));}
 public void onResults(Bundle b){if(!active)return;listening=false;ArrayList<String> a=b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);if(a==null||a.isEmpty()){stop();return;}transcript.setText(a.get(0));status.setText("Recognized in "+(System.currentTimeMillis()-started)+" ms (including speech)");play();}
 });Intent i=new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);i.putExtra(RecognizerIntent.EXTRA_LANGUAGE,"en-US");i.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS,true);listening=true;started=System.currentTimeMillis();listen.setText("Stop");try{recognizer.startListening(i);}catch(Exception e){stop();status.setText("Could not start recognition");}}
 void play(){if(!ready){stop();status.setText("US English voice not ready");return;}String s=transcript.getText().toString().trim();if(s.isEmpty()){stop();return;}int index=voices.getSelectedItemPosition();if(index>=0&&index<available.size())tts.setVoice(available.get(index));speaking=true;listen.setText("Stop");status.setText("Generating American speech audio…");generated=new java.io.File(getCacheDir(),"converted.wav");if(tts.synthesizeToFile(s,new Bundle(),generated,"render")==TextToSpeech.ERROR){stop();status.setText("Playback failed");}}
 void monitor(){try{if(player!=null)player.release();player=new android.media.MediaPlayer();player.setDataSource(generated.getAbsolutePath());player.setOnCompletionListener(p->{p.release();player=null;finished();});player.setOnErrorListener((p,w,e)->{stop();status.setText("Audio preview failed");return true;});player.prepare();status.setText("Playing transformed voice");player.start();}catch(Exception e){stop();status.setText("Audio preview unavailable");}}
 void finished(){speaking=false;if(active&&continuous.isChecked()){handler.postDelayed(()->start(),350);}else{active=false;listen.setText("Start speaking");status.setText("Ready • preview again or speak");}}
 void stop(){active=false;listening=false;speaking=false;handler.removeCallbacksAndMessages(null);if(recognizer!=null){recognizer.cancel();recognizer.destroy();recognizer=null;}if(player!=null){player.release();player=null;}if(tts!=null)tts.stop();listen.setText("Start speaking");status.setText("Stopped");}
 public void onRequestPermissionsResult(int r,String[] p,int[] g){super.onRequestPermissionsResult(r,p,g);if(r==1&&g.length>0&&g[0]==0){active=true;start();}}
 protected void onStop(){stop();super.onStop();}protected void onDestroy(){if(tts!=null)tts.shutdown();super.onDestroy();}
}