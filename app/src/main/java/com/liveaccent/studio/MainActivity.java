package com.liveaccent.studio;

import android.Manifest;
import android.app.Dialog;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import androidx.activity.ComponentActivity;
import androidx.camera.core.*;
import androidx.camera.core.resolutionselector.*;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import com.google.common.util.concurrent.ListenableFuture;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

public class MainActivity extends ComponentActivity implements VoiceEngine.Listener {
    static final int BG=0xff090b16, PANEL=0xff13182c, BORDER=0xff303855, WHITE=0xfff7f8ff, MUTED=0xffa9b7d5;
    static final int CYAN=0xff53f2d8, VIOLET=0xffa78bfa, PINK=0xffff72b6, BLUE=0xff5575f7;
    SharedPreferences prefs;
    VoiceEngine engine;
    TextView status, hint, accentLabel, detail, latency, count, routeText, cameraState, cameraPlaceholder, cameraButton, flipButton, frameButton, startButton, previewButton;
    EditText transcript;
    WaveView wave;
    PreviewView cameraView;
    FrameLayout cameraFrame;
    LinearLayout root, transcriptPanel;
    ProcessCameraProvider provider;
    androidx.camera.core.Camera camera;
    boolean cameraWanted, front=true, fit=false, resumed=false, destroyed=false;
    int cameraGeneration=0;
    Dialog settings;
    TextView liveBadge,liveAction,liveInfo,copyLink;
    final android.os.Handler ui=new android.os.Handler(android.os.Looper.getMainLooper());
    final java.util.concurrent.ExecutorService delivery=java.util.concurrent.Executors.newSingleThreadExecutor();
    volatile LanAudioServer lan;
    BroadcastController broadcast;
    TextureView directView;
    boolean connecting, directActive, releasing, restoreCamera;
    volatile int remoteGeneration;
    boolean remoteActive(){return connecting||directActive||lan!=null||releasing;}
    boolean remoteReady(){return engine.route==2?directActive&&broadcast.isConnected():engine.route==6?lan!=null:true;}

    int dp(float v){return Math.round(v*getResources().getDisplayMetrics().density);}
    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        prefs=getSharedPreferences("studio",MODE_PRIVATE);
        // Migrate the two existing functional preferences from the v0.7 release.
        if(!prefs.contains("initialized")){
            SharedPreferences old=getPreferences(MODE_PRIVATE);
            int oldRoute=old.getInt("route",4);
            int[] mapping={1,2,3,4,0};
            prefs.edit().putBoolean("initialized",true).putInt("route",mapping[Math.max(0,Math.min(4,oldRoute))])
                .putBoolean("monitor",old.getBoolean("monitor",true)).putBoolean("repeat",old.getBoolean("continuous",true)).apply();
        }
        front=prefs.getBoolean("front",true);fit=prefs.getBoolean("fit",false);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
        buildHome();
        broadcast=new BroadcastController(this,new BroadcastController.Listener(){
            public void connecting(){if(!destroyed)setLive("CONNECTING",VIOLET,"Opening camera and authorized stream…");}
            public void connected(){if(!destroyed){connecting=false;directActive=true;cameraState.setText(front?"FRONT • DIRECT":"REAR • DIRECT");cameraState.setTextColor(CYAN);setLive("LIVE",CYAN,"Server accepted connection. Confirm the remote viewer hears AI speech, then start speaking.");}}
            public void failed(){if(!destroyed&&(connecting||directActive)){stopRemote();setLive("NOT CONNECTED",PINK,"Server or encoder unavailable. Check credentials, network and camera access.");}}
            public void bitrate(long bps){if(!destroyed&&directActive)liveInfo.setText("Server accepted • "+(bps/1000)+" kbps sent. Verify sound and picture from a remote viewer.");}
        });
        engine=new VoiceEngine(this,this);
        applyPrefs();
        refreshConfig();
    }
    void applyPrefs(){
        engine.route=StudioConfig.clampIndex(prefs.getInt("route",0),StudioConfig.ROUTES.length);
        engine.accent=prefs.getString("accent","en-US");engine.input=prefs.getString("input","en-US");
        engine.preferredVoice=prefs.getString("voice","");engine.repeat=prefs.getBoolean("repeat",true);
        engine.monitor=prefs.getBoolean("monitor",true);engine.offline=prefs.getBoolean("offline",false);
        engine.speed=prefs.getFloat("speed",1f);engine.pitch=prefs.getFloat("pitch",1f);
        if(engine.initialized)engine.configureVoice();
    }
    GradientDrawable gradient(int a,int b,int radius){GradientDrawable d=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{a,b});d.setCornerRadius(dp(radius));return d;}
    GradientDrawable shape(int color,int radius,int stroke){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));if(stroke!=0)d.setStroke(dp(1),stroke);return d;}
    TextView text(String s,int size,int color,boolean bold){
        TextView v=new TextView(this);v.setText(s);v.setTextSize(size);v.setTextColor(color);
        v.setTypeface(Typeface.create("sans-serif",bold?Typeface.BOLD:Typeface.NORMAL));v.setLineSpacing(dp(2),1.0f);return v;
    }
    LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    void gap(LinearLayout l,int height){l.addView(new View(this),new LinearLayout.LayoutParams(1,dp(height)));}
    void hgap(LinearLayout l,int w){l.addView(new View(this),new LinearLayout.LayoutParams(dp(w),1));}
    void full(LinearLayout l,View v){l.addView(v,new LinearLayout.LayoutParams(-1,-2));}
    void weighted(LinearLayout l,View v){l.addView(v,new LinearLayout.LayoutParams(0,-2,1));}
    LinearLayout card(){LinearLayout l=column();l.setPadding(dp(16),dp(15),dp(16),dp(15));l.setBackground(shape(PANEL,20,BORDER));return l;}
    TextView action(String s,int color,int fill,Runnable task){
        TextView t=text(s,14,color,true);t.setGravity(Gravity.CENTER);t.setMinHeight(dp(48));t.setPadding(dp(12),dp(10),dp(12),dp(10));t.setBackground(new RippleDrawable(ColorStateList.valueOf(0x337fffff),shape(fill,14,0),null));t.setClickable(true);t.setFocusable(true);t.setOnClickListener(v->task.run());return t;
    }
    void primaryBackground(TextView view,boolean stop){
        view.setBackground(new RippleDrawable(ColorStateList.valueOf(0x44ffffff),gradient(stop?0xffe03f81:0xff6e45ef,stop?0xffa82c5a:0xff2786c4,17),null));
    }
    void buildHome(){
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setClipToPadding(false);scroll.setBackground(gradient(BG,0xff11152d,0));scroll.setVerticalScrollBarEnabled(false);
        root=column();root.setPadding(dp(16),dp(12),dp(16),dp(24));scroll.addView(root,new ScrollView.LayoutParams(-1,-2));setContentView(scroll);
        ViewCompat.setOnApplyWindowInsetsListener(scroll,(v,insets)->{
            androidx.core.graphics.Insets i=insets.getInsets(WindowInsetsCompat.Type.systemBars()|WindowInsetsCompat.Type.displayCutout());
            v.setPadding(i.left,i.top,i.right,i.bottom);return insets;
        });ViewCompat.requestApplyInsets(scroll);
        LinearLayout header=row();ImageView logo=new ImageView(this);logo.setImageResource(com.liveaccent.studio.R.drawable.ic_liveaccent);logo.setBackground(shape(0xff18233f,14,0));logo.setClipToOutline(true);header.addView(logo,new LinearLayout.LayoutParams(dp(44),dp(44)));hgap(header,10);
        LinearLayout brand=column();brand.addView(text("LiveAccent",25,WHITE,true));brand.addView(text("VOICE STUDIO",10,CYAN,true));weighted(header,brand);
        TextView setup=action("⚙",CYAN,0xff202744,()->showSettings());setup.setTextSize(24);setup.setContentDescription("Settings");header.addView(setup,new LinearLayout.LayoutParams(dp(48),dp(48)));full(root,header);gap(root,16);
        LinearLayout voiceCard=card();voiceCard.setBackground(gradient(0xff27204a,0xff142e47,21));
        LinearLayout accent=row();accentLabel=text("American English",20,WHITE,true);weighted(accent,accentLabel);TextView change=action("Change",CYAN,0xff263551,()->showSettings());accent.addView(change);full(voiceCard,accent);
        detail=text("AI voice • phrase-by-phrase",12,MUTED,false);full(voiceCard,detail);gap(voiceCard,10);
        status=text("Preparing voice engine",18,CYAN,true);full(voiceCard,status);hint=text("Loading installed speech services…",12,WHITE,false);full(voiceCard,hint);gap(voiceCard,10);
        wave=new WaveView();voiceCard.addView(wave,new LinearLayout.LayoutParams(-1,dp(52)));
        LinearLayout metrics=row();latency=text("Delay —",12,VIOLET,true);count=text("0 phrases",12,CYAN,true);weighted(metrics,latency);metrics.addView(count);full(voiceCard,metrics);gap(voiceCard,12);
        startButton=action("▶   Start speaking",WHITE,BLUE,()->toggleSpeaking());startButton.setTextSize(17);startButton.setMinHeight(dp(58));primaryBackground(startButton,false);full(voiceCard,startButton);
        gap(voiceCard,9);
        previewButton=action("♪   Hear AI voice",CYAN,0xff22334d,()->{if(engine!=null)engine.preview(transcript.getText().toString());});full(voiceCard,previewButton);
        full(root,voiceCard);gap(root,12);
        LinearLayout live=card();LinearLayout lh=row();weighted(lh,text("LIVE connection",18,WHITE,true));liveBadge=text("NOT LIVE",11,PINK,true);lh.addView(liveBadge);full(live,lh);gap(live,6);routeText=text("",14,CYAN,true);full(live,routeText);gap(live,5);
        liveInfo=text("Choose a route in Settings and verify remote audio.",12,MUTED,false);liveInfo.setTextIsSelectable(true);full(live,liveInfo);gap(live,9);
        liveAction=action("Connect / test",WHITE,0xff573775,()->liveAction());full(live,liveAction);
        copyLink=action("Copy private listener link",CYAN,0xff22334d,()->{LanAudioServer a=lan;if(a!=null){((android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(android.content.ClipData.newPlainText("Private listener",a.url()));Toast.makeText(this,"Private link copied",Toast.LENGTH_SHORT).show();}});copyLink.setVisibility(View.GONE);full(live,copyLink);
        gap(live,6);full(live,action("Route setup guide  →",CYAN,0xff202744,()->showGuide()));full(root,live);gap(root,12);

        LinearLayout cameraCard=card();LinearLayout ch=row();TextView label=text("Camera studio",18,WHITE,true);weighted(ch,label);cameraState=text("OFF",11,MUTED,true);ch.addView(cameraState);full(cameraCard,ch);gap(cameraCard,10);
        cameraFrame=new FrameLayout(this);cameraFrame.setBackground(gradient(0xff151f38,0xff211636,15));cameraFrame.setClipToOutline(true);
        cameraView=new PreviewView(this);cameraView.setImplementationMode(PreviewView.ImplementationMode.COMPATIBLE);cameraView.setScaleType(fit?PreviewView.ScaleType.FIT_CENTER:PreviewView.ScaleType.FILL_CENTER);cameraView.setVisibility(View.GONE);cameraFrame.addView(cameraView,new FrameLayout.LayoutParams(-1,-1));
        cameraPlaceholder=text("▣\nCamera is off\nTap Enable camera for a portrait preview",14,MUTED,false);cameraPlaceholder.setGravity(Gravity.CENTER);cameraPlaceholder.setPadding(dp(18),dp(8),dp(18),dp(8));cameraFrame.addView(cameraPlaceholder,new FrameLayout.LayoutParams(-1,-1));
        cameraCard.addView(cameraFrame,new LinearLayout.LayoutParams(-1,dp(144)));cameraView.getPreviewStreamState().observe(this,state->{if(!cameraWanted)return;cameraState.setText(state==PreviewView.StreamState.STREAMING?(front?"FRONT • ON":"REAR • ON"):"STARTING…");cameraState.setTextColor(state==PreviewView.StreamState.STREAMING?CYAN:VIOLET);});
        cameraView.setOnTouchListener((v,event)->{if(event.getAction()==MotionEvent.ACTION_UP&&camera!=null){try{MeteringPoint point=cameraView.getMeteringPointFactory().createPoint(event.getX(),event.getY());camera.getCameraControl().startFocusAndMetering(new FocusMeteringAction.Builder(point).setAutoCancelDuration(3,TimeUnit.SECONDS).build());}catch(Exception ignored){}v.performClick();}return true;});
        gap(cameraCard,10);LinearLayout controls=row();cameraButton=action("Enable camera",WHITE,0xff374b94,()->toggleCamera());weighted(controls,cameraButton);hgap(controls,6);
        flipButton=action("↻ Flip",CYAN,0xff23304b,()->{if(directActive||connecting||releasing)return;front=!front;prefs.edit().putBoolean("front",front).apply();if(cameraWanted)bindCamera();});weighted(controls,flipButton);hgap(controls,6);
        frameButton=action(fit?"Fit":"Fill",VIOLET,0xff30264a,()->{if(directActive||connecting||releasing)return;fit=!fit;prefs.edit().putBoolean("fit",fit).apply();cameraView.setScaleType(fit?PreviewView.ScaleType.FIT_CENTER:PreviewView.ScaleType.FILL_CENTER);frameButton.setText(fit?"Fit":"Fill");});weighted(controls,frameButton);full(cameraCard,controls);
        full(root,cameraCard);gap(root,12);
        transcriptPanel=card();LinearLayout th=row();weighted(th,text("Live transcript",17,WHITE,true));TextView clear=action("Clear",MUTED,0xff242c43,()->{if(engine!=null&&engine.running())engine.stop();transcript.setText("");});th.addView(clear);full(transcriptPanel,th);
        transcript=new EditText(this);transcript.setTextSize(15);transcript.setTextColor(WHITE);transcript.setHintTextColor(MUTED);transcript.setHint("Your recognized words appear here");transcript.setMinLines(2);transcript.setMaxLines(4);transcript.setGravity(Gravity.TOP);transcript.setBackground(shape(0xff0c1122,12,BORDER));transcript.setPadding(dp(12),dp(12),dp(12),dp(12));gap(transcriptPanel,8);full(transcriptPanel,transcript);full(root,transcriptPanel);gap(root,12);

        gap(root,15);TextView foot=text("LiveAccent  ·  v0.9.0",11,MUTED,false);foot.setGravity(Gravity.CENTER);full(root,foot);
    }
    void refreshConfig(){
        if(engine==null)return;
        int a=StudioConfig.accentIndex(engine.accent);
        accentLabel.setText(StudioConfig.ACCENT_NAMES[a]);detail.setText(engine.offline?"Offline recognition requested":"English speech • synthetic voice");
        routeText.setText(StudioConfig.ROUTES[engine.route]);
        if(!remoteActive()){setLive("NOT LIVE",PINK,engine.route==2?"Use your authorized streaming credentials.":engine.route==6?"Test on another device using the same trusted Wi-Fi.":"Follow the route guide to verify what a remote viewer hears.");}
        transcriptPanel.setVisibility(prefs.getBoolean("hideTranscript",false)?View.GONE:View.VISIBLE);
        changed();
    }
    void toggleSpeaking(){
        if(engine==null)return;if(engine.running()){engine.stop();return;}
        if(StudioConfig.remote(engine.route)&&!remoteReady()){status("Connect your receiver first","Use the LIVE connection card, then start speaking.");return;}
        if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},11);return;}
        engine.start();
    }
    void toggleCamera(){
        if(directActive||connecting||releasing)return;
        if(cameraWanted){cameraWanted=false;closeCamera();updateCameraFrame();return;}
        if(checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{Manifest.permission.CAMERA},12);return;}
        cameraWanted=true;updateCameraFrame();bindCamera();
    }
    void updateCameraFrame(){
        cameraView.setVisibility(cameraWanted?View.VISIBLE:View.GONE);cameraPlaceholder.setVisibility(cameraWanted?View.GONE:View.VISIBLE);
        cameraButton.setText(cameraWanted?"Disable camera":"Enable camera");
        cameraState.setText(cameraWanted?"STARTING…":"OFF");cameraState.setTextColor(cameraWanted?VIOLET:MUTED);
        int width=cameraFrame.getWidth();if(width<=0)width=getResources().getDisplayMetrics().widthPixels-dp(64);
        ViewGroup.LayoutParams lp=cameraFrame.getLayoutParams();
        lp.height=cameraWanted?Math.max(dp(240),Math.round(width*(16f/9f))):dp(144);cameraFrame.setLayoutParams(lp);
    }
    void closeCamera(){cameraGeneration++;if(provider!=null)provider.unbindAll();camera=null;}
    void bindCamera(){
        if(!cameraWanted||!resumed||destroyed||directActive||connecting||releasing)return;
        closeCamera();cameraPlaceholder.setVisibility(View.GONE);int ticket=cameraGeneration;cameraState.setText("STARTING…");cameraState.setTextColor(VIOLET);
        ListenableFuture<ProcessCameraProvider> future=ProcessCameraProvider.getInstance(this);
        future.addListener(()->{
            if(destroyed||!resumed||!cameraWanted||ticket!=cameraGeneration)return;
            try{
                provider=future.get();
                CameraSelector selector=front?CameraSelector.DEFAULT_FRONT_CAMERA:CameraSelector.DEFAULT_BACK_CAMERA;
                if(!provider.hasCamera(selector))throw new IllegalStateException("Selected camera unavailable");
                ResolutionSelector resolution=new ResolutionSelector.Builder()
                    .setAspectRatioStrategy(AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY)
                    .setResolutionStrategy(new ResolutionStrategy(new android.util.Size(1280,720),ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)).build();
                Preview useCase=new Preview.Builder().setResolutionSelector(resolution).build();
                useCase.setSurfaceProvider(cameraView.getSurfaceProvider());camera=provider.bindToLifecycle(this,selector,useCase);
                cameraView.setScaleType(fit?PreviewView.ScaleType.FIT_CENTER:PreviewView.ScaleType.FILL_CENTER);
            }catch(Exception e){cameraState.setText("UNAVAILABLE");cameraState.setTextColor(PINK);cameraPlaceholder.setText("Camera unavailable\nClose other apps using the camera, then retry.");cameraPlaceholder.setVisibility(View.VISIBLE);}
        },ContextCompat.getMainExecutor(this));
    }
    void setLive(String badge,int color,String info){
        if(destroyed)return;liveBadge.setText(badge);liveBadge.setTextColor(color);liveInfo.setText(info);
        liveAction.setText(remoteActive()?"End connection":engine!=null&&engine.route==2?"Connect direct stream":engine!=null&&engine.route==6?"Start private Wi-Fi test":"Open route instructions");
        liveAction.setEnabled(!releasing);copyLink.setVisibility(lan!=null?View.VISIBLE:View.GONE);
    }
    void liveAction(){
        if(engine==null||releasing)return;
        if(remoteActive()){stopRemote();return;}
        if(engine.route==6){startLan();return;}
        if(engine.route!=2){showGuide();return;}
        if(checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{Manifest.permission.CAMERA},13);return;}
        directDialog();
    }
    void startLan(){
        if(engine.running())engine.stop();
        final int ticket=++remoteGeneration;connecting=true;setLive("STARTING",VIOLET,"Creating a private listener on Wi-Fi…");
        delivery.execute(()->{
            LanAudioServer server=null;try{server=new LanAudioServer(LanAudioServer.wifiAddress());}catch(Exception ignored){}
            final LanAudioServer result=server;
            ui.post(()->{
                if(destroyed||!resumed||ticket!=remoteGeneration){if(result!=null)result.close();return;}
                connecting=false;if(result==null){setLive("NOT CONNECTED",PINK,"Connect both devices to the same trusted Wi-Fi with an IPv4 address.");return;}
                lan=result;setLive("PRIVATE TEST",CYAN,lan.url()+"\nOpen on the second device → Start listening. Keep LiveAccent open.");
                updateLan(ticket);
            });
        });
    }
    void updateLan(int ticket){
        if(destroyed||ticket!=remoteGeneration||lan==null)return;
        liveInfo.setText(lan.url()+"\nOpen on second device → Start listening. WAV responses sent: "+lan.received());
        ui.postDelayed(()->updateLan(ticket),1500);
    }
    void directDialog(){
        if(destroyed||remoteActive()||engine.route!=2)return;
        LinearLayout box=column();box.setPadding(dp(20),dp(8),dp(20),dp(4));
        full(box,text("Only connect to an endpoint you control or are authorized to publish to. Camera video and AI speech may become visible to viewers.",14,WHITE,false));
        EditText server=new EditText(this);server.setHint("rtmps://server/app");server.setSingleLine(true);server.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI);field(box,"Server URL (no key)",server);
        EditText key=new EditText(this);key.setHint("Stream key");key.setSingleLine(true);key.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);field(box,"Stream key (not saved)",key);
        android.app.AlertDialog d=new android.app.AlertDialog.Builder(this).setTitle("Authorized direct stream").setView(box).setNegativeButton("Cancel",null).setPositiveButton("Connect",null).create();
        d.getWindow();d.show();if(d.getWindow()!=null)d.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        d.getButton(-1).setOnClickListener(v->{try{String endpoint=StreamEndpoint.make(server.getText().toString(),key.getText().toString());key.setText("");d.dismiss();startDirect(endpoint);}catch(IllegalArgumentException e){server.setError("Enter a valid RTMP/RTMPS URL and stream key");}});
    }
    void startDirect(String endpoint){
        if(engine.running())engine.stop();
        restoreCamera=cameraWanted;cameraWanted=false;closeCamera();updateCameraFrame();
        connecting=true;final int ticket=++remoteGeneration;
        setLive("CONNECTING",VIOLET,"Preparing portrait camera and generated audio encoder…");
        cameraPlaceholder.setVisibility(View.GONE);cameraView.setVisibility(View.GONE);
        cameraState.setText("DIRECT • STARTING");cameraState.setTextColor(VIOLET);
        cameraButton.setEnabled(false);flipButton.setEnabled(false);frameButton.setEnabled(false);
        ViewGroup.LayoutParams lp=cameraFrame.getLayoutParams();int width=cameraFrame.getWidth();if(width<=0)width=getResources().getDisplayMetrics().widthPixels-dp(64);lp.height=Math.max(dp(240),Math.round(width*16f/9));cameraFrame.setLayoutParams(lp);
        TextureView view=new TextureView(this);directView=view;
        view.setSurfaceTextureListener(new TextureView.SurfaceTextureListener(){
            public void onSurfaceTextureAvailable(android.graphics.SurfaceTexture surface,int w,int h){if(ticket==remoteGeneration&&connecting&&!destroyed)broadcast.start(surface,w,h,front,endpoint);}
            public void onSurfaceTextureSizeChanged(android.graphics.SurfaceTexture surface,int w,int h){}
            public boolean onSurfaceTextureDestroyed(android.graphics.SurfaceTexture surface){return true;}
            public void onSurfaceTextureUpdated(android.graphics.SurfaceTexture surface){}
        });
        cameraFrame.addView(view,new FrameLayout.LayoutParams(-1,-1));
    }
    void stopRemote(){
        if(!remoteActive()||releasing)return;
        remoteGeneration++;
        if(engine!=null&&engine.running())engine.stop();
        LanAudioServer a=lan;lan=null;if(a!=null)a.close();
        boolean wasDirect=directView!=null;
        connecting=false;directActive=false;
        if(wasDirect){
            releasing=true;
            broadcast.stop(()->{
                if(directView!=null){cameraFrame.removeView(directView);directView=null;}
                releasing=false;cameraWanted=restoreCamera;restoreCamera=false;
                if(!destroyed){cameraButton.setEnabled(true);flipButton.setEnabled(true);frameButton.setEnabled(true);updateCameraFrame();if(cameraWanted&&resumed)bindCamera();setLive("NOT LIVE",PINK,"Direct connection ended.");}
            });
        }
        if(!destroyed)setLive("NOT LIVE",PINK,wasDirect?"Closing stream and releasing camera…":"Private test ended.");
    }
    @Override public void deliver(java.io.File wav,java.util.function.Consumer<Boolean> result){
        final int ticket=remoteGeneration;final int route=engine.route;final LanAudioServer receiver=lan;
        delivery.execute(()->{
            boolean ok=false;
            try{
                if(wav.length()>WavPcm.MAX_BYTES||wav.length()<44)throw new java.io.IOException();
                byte[] data=java.nio.file.Files.readAllBytes(wav.toPath());short[] pcm=WavPcm.decode(data);
                if(ticket==remoteGeneration)ok=route==6?receiver!=null&&receiver.offer(data):route==2&&broadcast.offer(pcm);
            }catch(Exception ignored){}
            final boolean accepted=ok;ui.post(()->{if(!destroyed)result.accept(accepted&&ticket==remoteGeneration);});
        });
    }
    void showGuide(){
        if(engine==null)return;
        String title=StudioConfig.ROUTES[engine.route];String guide=StudioConfig.ROUTE_GUIDES[engine.route];
        new android.app.AlertDialog.Builder(this).setTitle(title).setMessage(guide+"\n\nLiveAccent cannot replace TikTok’s microphone. The direct route requires authorized publishing credentials; screen-sharing needs a remote listener test. Disclose AI-transformed speech to viewers.").setPositiveButton("Got it",null).setNeutralButton("Settings",(d,w)->showSettings()).show();
    }
    Spinner spinner(String[] options,int pos){
        Spinner s=new Spinner(this);ArrayAdapter<String> adapter=new ArrayAdapter<String>(this,android.R.layout.simple_spinner_item,options){
            @Override public View getView(int position,View convert,ViewGroup parent){TextView t=(TextView)super.getView(position,convert,parent);t.setTextColor(WHITE);t.setTextSize(14);t.setPadding(dp(10),dp(10),dp(10),dp(10));return t;}
            @Override public View getDropDownView(int position,View convert,ViewGroup parent){TextView t=(TextView)super.getDropDownView(position,convert,parent);t.setTextColor(WHITE);t.setBackgroundColor(PANEL);t.setPadding(dp(14),dp(14),dp(14),dp(14));return t;}
        };
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);s.setAdapter(adapter);s.setBackground(shape(0xff0e1529,12,BORDER));s.setMinimumHeight(dp(48));s.setSelection(StudioConfig.clampIndex(pos,options.length));return s;
    }
    void field(LinearLayout box,String label,View control){gap(box,10);full(box,text(label,12,MUTED,true));gap(box,5);full(box,control);}
    Switch toggle(String label,boolean checked){Switch s=new Switch(this);s.setText(label);s.setTextSize(14);s.setTextColor(WHITE);s.setPadding(0,dp(8),0,dp(8));s.setChecked(checked);return s;}
    void showSettings(){
        if(engine==null||settings!=null&&settings.isShowing())return;
        if(remoteActive()){Toast.makeText(this,"End the connection before changing Settings",Toast.LENGTH_SHORT).show();return;}
        if(engine.running())engine.stop();
        settings=new Dialog(this,android.R.style.Theme_Material_NoActionBar);ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setBackground(gradient(BG,0xff11152d,0));LinearLayout box=column();box.setPadding(dp(18),dp(14),dp(18),dp(26));scroll.addView(box,new ScrollView.LayoutParams(-1,-2));settings.setContentView(scroll);
        ViewCompat.setOnApplyWindowInsetsListener(scroll,(v,insets)->{androidx.core.graphics.Insets i=insets.getInsets(WindowInsetsCompat.Type.systemBars()|WindowInsetsCompat.Type.displayCutout());v.setPadding(i.left,i.top,i.right,i.bottom);return insets;});
        LinearLayout header=row();weighted(header,text("Settings",26,WHITE,true));header.addView(action("Close",CYAN,0xff26334a,()->settings.dismiss()));full(box,header);gap(box,9);full(box,text("Voice, camera and LIVE routing",13,MUTED,false));gap(box,16);
        LinearLayout voice=card();full(voice,text("AI VOICE",13,VIOLET,true));
        Spinner input=spinner(StudioConfig.ACCENT_NAMES,StudioConfig.accentIndex(engine.input));field(voice,"Spoken language / recognition",input);
        Spinner accent=spinner(StudioConfig.ACCENT_NAMES,StudioConfig.accentIndex(engine.accent));field(voice,"Output accent",accent);
        Spinner voices=spinner(new String[]{"Default installed voice"},0);field(voice,"Voice profile",voices);
        ArrayList<String> ids=new ArrayList<>();
        accent.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
            public void onNothingSelected(AdapterView<?> v){}
            public void onItemSelected(AdapterView<?> p,View v,int i,long id){
                java.util.Locale locale=StudioConfig.locale(StudioConfig.ACCENTS[i]);ids.clear();ArrayList<String> names=new ArrayList<>();ids.add("");names.add("Automatic • best installed");
                if(engine.initialized&&engine.tts!=null&&engine.tts.getVoices()!=null){
                    List<android.speech.tts.Voice> list=new ArrayList<>(engine.tts.getVoices());list.sort(java.util.Comparator.comparing(android.speech.tts.Voice::isNetworkConnectionRequired).thenComparing(java.util.Comparator.comparingInt(android.speech.tts.Voice::getQuality).reversed()).thenComparing(android.speech.tts.Voice::getName));
                    int local=0,online=0;for(android.speech.tts.Voice a:list)if(a.getLocale().equals(locale)){ids.add(a.getName());names.add(a.isNetworkConnectionRequired()?"Online voice "+(++online):"On-device voice "+(++local));}
                }
                ArrayAdapter<String> adapter=new ArrayAdapter<>(MainActivity.this,android.R.layout.simple_spinner_item,names);adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);voices.setAdapter(adapter);int selected=ids.indexOf(engine.preferredVoice);voices.setSelection(Math.max(0,selected));
            }
        });
        String[] speedNames={"0.85× · relaxed","1.0× · natural","1.15× · faster"};float[] speeds={.85f,1f,1.15f};int si=engine.speed<.95f?0:engine.speed>1.05f?2:1;Spinner speed=spinner(speedNames,si);field(voice,"Speech speed",speed);
        String[] toneNames={"Lower","Natural","Higher"};float[] pitches={.9f,1f,1.1f};Spinner pitch=spinner(toneNames,engine.pitch<.95f?0:engine.pitch>1.05f?2:1);field(voice,"Voice tone",pitch);
        Switch offline=toggle("Use on-device recognition only",engine.offline);full(voice,offline);full(voice,text("English-to-English accents only. Arabic, Mandarin and translation are not available yet. Voice availability depends on installed Android services.",12,MUTED,false));full(box,voice);gap(box,12);
        LinearLayout audio=card();full(audio,text("AUDIO & CAMERA",13,CYAN,true));Switch monitor=toggle("Play transformed audio locally",engine.monitor),repeat=toggle("Listen again after each phrase",engine.repeat),hide=toggle("Hide transcript during screen share",prefs.getBoolean("hideTranscript",false)),fitMode=toggle("Fit camera frame (no crop)",fit);
        full(audio,monitor);full(audio,repeat);full(audio,hide);full(audio,fitMode);full(audio,text("Use headphones to reduce echo. Screen-share routes output media audio even if local preview is off; adjust your own device volume carefully.",12,MUTED,false));full(box,audio);gap(box,12);
        LinearLayout routeCard=card();full(routeCard,text("LIVE CONNECTION",13,PINK,true));Spinner route=spinner(StudioConfig.ROUTES,engine.route);field(routeCard,"Broadcast route",route);
        TextView guide=text(StudioConfig.ROUTE_GUIDES[engine.route],12,MUTED,false);gap(routeCard,9);full(routeCard,guide);route.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onNothingSelected(AdapterView<?> v){}public void onItemSelected(AdapterView<?> p,View v,int i,long id){guide.setText(StudioConfig.ROUTE_GUIDES[i]);}});
        full(box,routeCard);gap(box,17);
        TextView save=action("Save settings",WHITE,BLUE,()->{
            int v=voices.getSelectedItemPosition();String id=v>=0&&v<ids.size()?ids.get(v):"";
            prefs.edit().putString("input",StudioConfig.ACCENTS[input.getSelectedItemPosition()]).putString("accent",StudioConfig.ACCENTS[accent.getSelectedItemPosition()]).putString("voice",id)
                .putFloat("speed",speeds[speed.getSelectedItemPosition()]).putFloat("pitch",pitches[pitch.getSelectedItemPosition()]).putInt("route",route.getSelectedItemPosition()).putBoolean("offline",offline.isChecked()).putBoolean("monitor",monitor.isChecked()).putBoolean("repeat",repeat.isChecked()).putBoolean("hideTranscript",hide.isChecked()).putBoolean("fit",fitMode.isChecked()).apply();
            fit=fitMode.isChecked();cameraView.setScaleType(fit?PreviewView.ScaleType.FIT_CENTER:PreviewView.ScaleType.FILL_CENTER);frameButton.setText(fit?"Fit":"Fill");applyPrefs();refreshConfig();settings.dismiss();
        });primaryBackground(save,false);full(box,save);settings.show();if(settings.getWindow()!=null){settings.getWindow().setLayout(-1,-1);settings.getWindow().setStatusBarColor(BG);settings.getWindow().setNavigationBarColor(BG);}
    }
    @Override public void status(String title,String copy){if(destroyed)return;status.setText(title);if(!copy.isEmpty())hint.setText(copy);}
    @Override public void transcript(String value){if(!destroyed)transcript.setText(value);}
    @Override public void meter(float v){if(!destroyed)wave.setLevel(v);}
    @Override public void metrics(long ms,int phrases){if(destroyed)return;latency.setText(ms<0?"Delay —":"Delay "+ms+" ms");count.setText(phrases+" phrases");}
    @Override public void changed(){if(destroyed||engine==null)return;boolean running=engine.running();startButton.setText(running?"■   Stop speaking":"▶   Start speaking");primaryBackground(startButton,running);previewButton.setEnabled(!running&&engine.ready);previewButton.setAlpha(previewButton.isEnabled()?1f:.55f);}
    @Override public void onRequestPermissionsResult(int r,String[] p,int[] g){super.onRequestPermissionsResult(r,p,g);if(g.length==0||g[0]!=PackageManager.PERMISSION_GRANTED){if(r==11)status("Microphone permission denied","Enable microphone in Android app permissions.");if(r==12||r==13)cameraState.setText("PERMISSION DENIED");return;}if(r==11){if(remoteReady())engine.start();}if(r==13)directDialog();if(r==12){cameraWanted=true;updateCameraFrame();bindCamera();}}
    @Override protected void onResume(){super.onResume();resumed=true;if(cameraWanted)bindCamera();}
    @Override protected void onStop(){resumed=false;stopRemote();closeCamera();if(engine!=null&&engine.running())engine.stop();super.onStop();}
    @Override protected void onDestroy(){destroyed=true;stopRemote();ui.removeCallbacksAndMessages(null);broadcast.close();delivery.shutdownNow();closeCamera();if(engine!=null)engine.close();super.onDestroy();}
    final class WaveView extends View {
        final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);final float[] values=new float[44];
        WaveView(){super(MainActivity.this);setContentDescription("Microphone input level");}
        void setLevel(float v){System.arraycopy(values,1,values,0,values.length-1);values[values.length-1]=v;if(v==0)java.util.Arrays.fill(values,0f);invalidate();}
        @Override protected void onDraw(Canvas canvas){super.onDraw(canvas);float step=getWidth()/(float)values.length;paint.setStrokeWidth(Math.max(dp(2),step*.42f));paint.setStrokeCap(Paint.Cap.ROUND);paint.setShader(new LinearGradient(0,0,getWidth(),0,new int[]{VIOLET,BLUE,CYAN},null,Shader.TileMode.CLAMP));for(int i=0;i<values.length;i++){float h=dp(3)+values[i]*(getHeight()-dp(8));float x=(i+.5f)*step;canvas.drawLine(x,(getHeight()-h)/2,x,(getHeight()+h)/2,paint);}paint.setShader(null);}
    }
}
