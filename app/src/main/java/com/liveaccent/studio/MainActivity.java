package com.liveaccent.studio;
import android.app.Activity;
import android.os.Bundle;
import android.Manifest;
import android.content.pm.PackageManager;
import android.media.*;
import android.widget.*;
import android.graphics.Color;
public class MainActivity extends Activity {
 volatile boolean running; Thread worker; ProgressBar meter; TextView status; Button button;
 public void onCreate(Bundle b){super.onCreate(b); LinearLayout root=new LinearLayout(this); root.setOrientation(1); root.setPadding(32,80,32,32); root.setBackgroundColor(0xff10141f);
 TextView title=new TextView(this); title.setText("LiveAccent"); title.setTextSize(36); title.setTextColor(Color.WHITE); root.addView(title);
 status=new TextView(this); status.setText("Microphone diagnostic • v0.1"); status.setTextColor(Color.WHITE); status.setTextSize(18); root.addView(status);
 meter=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal); meter.setMax(100); root.addView(meter,new LinearLayout.LayoutParams(-1,48));
 button=new Button(this); button.setText("Start microphone test"); root.addView(button); button.setOnClickListener(v->{if(running){stop();}else if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},1);}else start();});
 TextView note=new TextView(this); note.setText("Diagnostic build only. Accent conversion, camera and streaming are not implemented."); note.setTextColor(0xffaabbd0); root.addView(note); setContentView(root);}
 void start(){if(worker!=null&&worker.isAlive())return; running=true; button.setText("Stop test"); status.setText("Listening"); worker=new Thread(()->{AudioRecord r=null; try{int n=AudioRecord.getMinBufferSize(16000,16,2); if(n<=0)throw new IllegalStateException("Unsupported audio format"); r=new AudioRecord(1,16000,16,2,Math.max(n,4096)); r.startRecording(); short[] buf=new short[1024]; while(running){int k=r.read(buf,0,buf.length); if(k<0)throw new IllegalStateException("Audio read failed"); double s=0; for(int i=0;i<k;i++)s+=(double)buf[i]*buf[i]; int level=(int)Math.min(100,Math.sqrt(s/Math.max(k,1))/32768*300); runOnUiThread(()->meter.setProgress(level));}}catch(Exception e){runOnUiThread(()->status.setText("Microphone error: "+e.getMessage()));}finally{if(r!=null){try{r.stop();}catch(Exception ignored){}r.release();}running=false;runOnUiThread(()->button.setText("Start microphone test"));}});worker.start();}
 void stop(){running=false;status.setText("Stopped");meter.setProgress(0);}
 protected void onStop(){stop();super.onStop();}
 public void onRequestPermissionsResult(int r,String[] p,int[] g){super.onRequestPermissionsResult(r,p,g);if(r==1&&g.length>0&&g[0]==0)start();}
}