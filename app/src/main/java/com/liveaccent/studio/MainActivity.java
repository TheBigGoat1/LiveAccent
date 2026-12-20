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
    TextView outputText,outputCredit,queueText,prepareButton,continuousButton,qrButton,creatorButton,creatorState,creatorStart,creatorCaption,cameraMeta;
    FrameLayout host,creator;
    ScrollView homeScroll;
    boolean hd=true,subtitles=false;
    String resolutionLabel="";
    final Object audioLock=new Object();
    volatile int audioGeneration;

    WaveView wave;
    PreviewView cameraView;
    FrameLayout cameraFrame;
    LinearLayout root, transcriptPanel;
    ProcessCameraProvider provider;
    androidx.camera.core.Camera camera;
    boolean cameraWanted, front=true, fit=false, resumed=false, destroyed=false;
    volatile int cameraGeneration=0;
    volatile boolean shareCamera;
    final java.util.concurrent.ExecutorService cameraAnalysis=java.util.concurrent.Executors.newSingleThreadExecutor();
    Dialog settings;
    TextView liveBadge,liveAction,liveInfo,copyLink,pcTestButton,tiktokButton,shareCameraButton;
    boolean screenAudioArmed,returnFromTikTok,waitingForTikTokPermission;
    int pcTestSequence;
    final android.os.Handler ui=new android.os.Handler(android.os.Looper.getMainLooper());
    final java.util.concurrent.ExecutorService delivery=java.util.concurrent.Executors.newSingleThreadExecutor();
    volatile LanAudioServer lan;
    BroadcastController broadcast;
    TextureView directView;
    boolean connecting, directActive, releasing, restoreCamera;
    volatile int remoteGeneration;
    boolean remoteActive(){return connecting||directActive||lan!=null||releasing;}
    @Override public boolean pcVoiceReady(){return engine!=null&&engine.route==7&&"en-US".equals(engine.accent)&&lan!=null&&lan.pcOnline()&&lan.pocketMode();}
    boolean remoteReady(){return engine.route==2?directActive&&broadcast.isConnected():engine.route==7?lan!=null&&lan.pcOnline()&&(!lan.pocketMode()||"en-US".equals(engine.accent)):engine.route==6?lan!=null:engine.route==1?screenAudioArmed:true;}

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
        front=prefs.getBoolean("front",true);fit=prefs.getBoolean("fit",false);hd=prefs.getBoolean("hd",false);subtitles=prefs.getBoolean("subtitles",false);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
        buildHome();
        broadcast=new BroadcastController(this,new BroadcastController.Listener(){
            public void connecting(){if(!destroyed)setLive("CONNECTING",VIOLET,"Opening camera and authorized stream…");}
            public void connected(){if(!destroyed){connecting=false;directActive=true;flipButton.setEnabled(true);cameraState.setText(front?"FRONT • DIRECT":"REAR • DIRECT");cameraState.setTextColor(CYAN);setLive("LIVE",CYAN,"Server accepted connection. Confirm the remote viewer hears AI speech, then start speaking.");}}
            public void failed(){if(!destroyed&&(connecting||directActive)){stopRemote();setLive("NOT CONNECTED",PINK,"Server or encoder unavailable. Check credentials, network and camera access.");}}
            public void bitrate(long bps){if(!destroyed&&directActive)liveInfo.setText("Server accepted • "+(bps/1000)+" kbps • "+broadcast.queuedMillis()+" ms audio queued. Verify sound and picture with a viewer.");}
        });
        engine=new VoiceEngine(this,this);
        applyPrefs();
        refreshConfig();
    }
    void applyPrefs(){
        engine.route=StudioConfig.clampIndex(prefs.getInt("route",0),StudioConfig.ROUTES.length);
        engine.accent=prefs.getString("accent","en-US");engine.input=prefs.getString("input","en-US");
        engine.preferredVoice=prefs.getString("voice","");engine.systemMaleConfirmed=prefs.getString("maleConfirmed","").equals(engine.accent+"|"+engine.preferredVoice)&&!engine.preferredVoice.isEmpty();engine.repeat=prefs.getBoolean("repeat",true);
        engine.continuous=prefs.getBoolean("continuousAsr",true);engine.fast=prefs.getBoolean("fast",true);engine.segmented=prefs.getBoolean("segmented",true);engine.monitor=engine.route!=7&&prefs.getBoolean("monitor",true);engine.offline=prefs.getBoolean("offline",false);
        engine.speed=prefs.getFloat("speed",1f);engine.pitch=prefs.getFloat("pitch",1f);
        if(engine.initialized||engine.neuralMode())engine.configureVoice();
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
        root=column();root.setPadding(dp(16),dp(12),dp(16),dp(24));scroll.addView(root,new ScrollView.LayoutParams(-1,-2));
        host=new FrameLayout(this);host.setBackgroundColor(BG);homeScroll=scroll;host.addView(scroll,new FrameLayout.LayoutParams(-1,-1));setContentView(host);
        getOnBackPressedDispatcher().addCallback(this,new androidx.activity.OnBackPressedCallback(true){
            @Override public void handleOnBackPressed(){if(creator!=null)exitCreator();else{setEnabled(false);getOnBackPressedDispatcher().onBackPressed();setEnabled(true);}}
        });
        ViewCompat.setOnApplyWindowInsetsListener(host,(v,insets)->{
            androidx.core.graphics.Insets i=insets.getInsets(WindowInsetsCompat.Type.systemBars()|WindowInsetsCompat.Type.displayCutout());
            v.setPadding(i.left,i.top,i.right,i.bottom);return insets;
        });ViewCompat.requestApplyInsets(host);
        LinearLayout header=row();ImageView logo=new ImageView(this);logo.setImageResource(com.liveaccent.studio.R.drawable.ic_liveaccent);logo.setBackground(shape(0xff18233f,14,0));logo.setClipToOutline(true);header.addView(logo,new LinearLayout.LayoutParams(dp(44),dp(44)));hgap(header,10);
        LinearLayout brand=column();brand.addView(text("LiveAccent",25,WHITE,true));brand.addView(text("VOICE STUDIO",10,CYAN,true));weighted(header,brand);
        TextView setup=action("⚙",CYAN,0xff202744,()->showSettings());setup.setTextSize(24);setup.setContentDescription("Settings");header.addView(setup,new LinearLayout.LayoutParams(dp(48),dp(48)));full(root,header);gap(root,16);
        LinearLayout voiceCard=card();voiceCard.setBackground(gradient(0xff27204a,0xff142e47,21));
        LinearLayout accent=row();accentLabel=text("American English",20,WHITE,true);weighted(accent,accentLabel);TextView change=action("Change",CYAN,0xff263551,()->showSettings());accent.addView(change);full(voiceCard,accent);
        detail=text("AI voice • phrase-by-phrase",12,MUTED,false);full(voiceCard,detail);gap(voiceCard,10);
        status=text("Preparing voice engine",18,CYAN,true);full(voiceCard,status);hint=text("Loading installed speech services…",12,WHITE,false);full(voiceCard,hint);gap(voiceCard,10);
        wave=new WaveView();voiceCard.addView(wave,new LinearLayout.LayoutParams(-1,dp(52)));
        LinearLayout metrics=row();latency=text("Voice prep —",12,VIOLET,true);count=text("0 phrases",12,CYAN,true);weighted(metrics,latency);metrics.addView(count);full(voiceCard,metrics);queueText=text("Mic idle • queue 0",12,MUTED,false);gap(voiceCard,5);full(voiceCard,queueText);gap(voiceCard,12);
        startButton=action("▶   Start speaking",WHITE,BLUE,()->toggleSpeaking());startButton.setTextSize(17);startButton.setMinHeight(dp(58));primaryBackground(startButton,false);full(voiceCard,startButton);
        gap(voiceCard,9);
        prepareButton=action("Prepare male voice",CYAN,0xff263551,()->{if(engine!=null){if(engine.neuralMode()&&!engine.ready)engine.prepareMaleVoice();else engine.prepareLanguages();}});prepareButton.setVisibility(View.GONE);full(voiceCard,prepareButton);
        continuousButton=action("Prepare continuous English · 74 MB",CYAN,0xff263551,()->engine.prepareContinuous());continuousButton.setVisibility(View.GONE);full(voiceCard,continuousButton);
        previewButton=action("♪   Hear AI voice",CYAN,0xff22334d,()->{if(engine!=null)engine.preview(transcript.getText().toString());});full(voiceCard,previewButton);
        full(root,voiceCard);gap(root,12);
        LinearLayout live=card();LinearLayout lh=row();weighted(lh,text("LIVE connection",18,WHITE,true));liveBadge=text("NOT LIVE",11,PINK,true);lh.addView(liveBadge);full(live,lh);gap(live,6);routeText=text("",14,CYAN,true);full(live,routeText);gap(live,5);
        liveInfo=text("Choose a route in Settings and verify remote audio.",12,MUTED,false);liveInfo.setTextIsSelectable(true);full(live,liveInfo);gap(live,9);
        tiktokButton=action("Connect TikTok LIVE",WHITE,0xff573775,()->tiktokSetup());full(live,tiktokButton);gap(live,8);
        full(live,action("Open TikTok LIVE setup",CYAN,0xff22334d,()->requestTikTokHandoff()));gap(live,8);
        liveAction=action("Connect / test",WHITE,0xff283c6e,()->liveAction());full(live,liveAction);
        pcTestButton=action("Send AI voice test (no mic)",CYAN,0xff22334d,()->{if(remoteReady()&&engine.maleReady()&&engine.languageReady()&&!engine.running()&&lan!=null){if(lan.pcQueueSize()!=0){status("Wait for audio queue","Let earlier phrases finish before sending the test.");return;}pcTestSequence=lan.cursor()+1;engine.sendTest("en".equals(StudioConfig.language(engine.input))?"This is LiveAccent. Please confirm that you hear the generated voice only.":transcript.getText().toString());}else status("Connect PC and prepare voice first","Wait for PC connected and male voice ready.");});pcTestButton.setVisibility(View.GONE);full(live,pcTestButton);
        shareCameraButton=action("Share phone camera with PC",WHITE,0xff374b94,()->toggleCameraShare());shareCameraButton.setVisibility(View.GONE);full(live,shareCameraButton);
        copyLink=action("Copy private listener link",CYAN,0xff22334d,()->{LanAudioServer a=lan;if(a!=null){((android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(android.content.ClipData.newPlainText("Private listener",a.url()));Toast.makeText(this,"Private link copied",Toast.LENGTH_SHORT).show();}});copyLink.setVisibility(View.GONE);full(live,copyLink);qrButton=action("Show listener QR",CYAN,0xff22334d,()->showQr());qrButton.setVisibility(View.GONE);full(live,qrButton);
        gap(live,6);full(live,action("Route setup guide  →",CYAN,0xff202744,()->showGuide()));full(root,live);gap(root,12);

        LinearLayout cameraCard=card();LinearLayout ch=row();TextView label=text("Camera studio",18,WHITE,true);weighted(ch,label);cameraState=text("OFF",11,MUTED,true);ch.addView(cameraState);full(cameraCard,ch);gap(cameraCard,10);
        cameraFrame=new FrameLayout(this);cameraFrame.setBackground(gradient(0xff151f38,0xff211636,15));cameraFrame.setClipToOutline(true);
        cameraView=new PreviewView(this);cameraView.setImplementationMode(PreviewView.ImplementationMode.COMPATIBLE);cameraView.setScaleType(fit?PreviewView.ScaleType.FIT_CENTER:PreviewView.ScaleType.FILL_CENTER);cameraView.setVisibility(View.GONE);cameraFrame.addView(cameraView,new FrameLayout.LayoutParams(-1,-1));
        cameraPlaceholder=text("▣\nCamera is off\nTap Enable camera for a portrait preview",14,MUTED,false);cameraPlaceholder.setGravity(Gravity.CENTER);cameraPlaceholder.setPadding(dp(18),dp(8),dp(18),dp(8));cameraFrame.addView(cameraPlaceholder,new FrameLayout.LayoutParams(-1,-1));
        cameraCard.addView(cameraFrame,new LinearLayout.LayoutParams(-1,dp(144)));cameraView.getPreviewStreamState().observe(this,state->{if(!cameraWanted)return;cameraState.setText(state==PreviewView.StreamState.STREAMING?(front?"FRONT • ON":"REAR • ON"):"STARTING…");cameraState.setTextColor(state==PreviewView.StreamState.STREAMING?CYAN:VIOLET);});
        installCameraGestures();
        cameraMeta=text("Tap to focus • pinch to zoom",12,MUTED,false);gap(cameraCard,6);full(cameraCard,cameraMeta);

        gap(cameraCard,10);LinearLayout controls=row();cameraButton=action("Enable camera",WHITE,0xff374b94,()->toggleCamera());weighted(controls,cameraButton);hgap(controls,6);
        flipButton=action("↻ Flip",CYAN,0xff23304b,()->{if(directActive){flipDirect();return;}if(connecting||releasing)return;front=!front;prefs.edit().putBoolean("front",front).apply();if(cameraWanted)bindCamera();});weighted(controls,flipButton);hgap(controls,6);
        frameButton=action(fit?"Fit":"Fill",VIOLET,0xff30264a,()->{if(directActive||connecting||releasing)return;fit=!fit;prefs.edit().putBoolean("fit",fit).apply();cameraView.setScaleType(fit?PreviewView.ScaleType.FIT_CENTER:PreviewView.ScaleType.FILL_CENTER);frameButton.setText(fit?"Fit":"Fill");});weighted(controls,frameButton);full(cameraCard,controls);gap(cameraCard,8);creatorButton=action("Open Creator View",WHITE,0xff563694,()->openCreator());full(cameraCard,creatorButton);
        full(root,cameraCard);gap(root,12);
        transcriptPanel=card();LinearLayout th=row();weighted(th,text("Live transcript",17,WHITE,true));TextView clear=action("Clear",MUTED,0xff242c43,()->{if(engine!=null&&engine.running())engine.stop();transcript.setText("");output("",false);});th.addView(clear);full(transcriptPanel,th);
        transcript=new EditText(this);transcript.setTextSize(15);transcript.setTextColor(WHITE);transcript.setHintTextColor(MUTED);transcript.setHint("Your recognized words appear here");transcript.setMinLines(2);transcript.setMaxLines(4);transcript.setGravity(Gravity.TOP);transcript.setBackground(shape(0xff0c1122,12,BORDER));transcript.setPadding(dp(12),dp(12),dp(12),dp(12));gap(transcriptPanel,8);full(transcriptPanel,transcript);gap(transcriptPanel,10);full(transcriptPanel,text("AI voice output",13,CYAN,true));
        outputText=text("The generated phrase will appear here.",15,WHITE,false);outputText.setTextIsSelectable(true);full(transcriptPanel,outputText);
        outputCredit=text("Machine Translated by Google",11,MUTED,false);outputCredit.setVisibility(View.GONE);full(transcriptPanel,outputCredit);
        full(root,transcriptPanel);gap(root,12);

        gap(root,15);TextView foot=text("LiveAccent  ·  v1.0.0 RC2",11,MUTED,false);foot.setGravity(Gravity.CENTER);full(root,foot);
    }
    void refreshConfig(){
        if(engine==null)return;
        int a=StudioConfig.accentIndex(engine.accent);
        accentLabel.setText(StudioConfig.ACCENT_NAMES[a]);detail.setText(StudioConfig.ACCENT_NAMES[StudioConfig.accentIndex(engine.input)]+" → "+StudioConfig.ACCENT_NAMES[a]+(engine.needsTranslation()?" • translation":" • synthetic voice"));
        outputText.setText("The generated phrase will appear here.");outputCredit.setVisibility(View.GONE);
        routeText.setText(StudioConfig.ROUTES[engine.route]);
        if(!remoteActive()){setLive("NOT LIVE",PINK,engine.route==2?"Use your authorized streaming credentials.":engine.route==6?"Test on another device using the same trusted Wi-Fi.":engine.route==7?"Recommended: send generated speech to Windows LIVE Studio." :"Follow the route guide to verify what a remote viewer hears.");}
        transcriptPanel.setVisibility(prefs.getBoolean("hideTranscript",false)?View.GONE:View.VISIBLE);
        changed();
    }
    void toggleSpeaking(){
        if(engine==null)return;if(engine.running()){engine.stop();return;}
        if(!engine.liveVoiceReady()){if(engine.neuralMode())engine.prepareMaleVoice();else status("Voice not ready","Choose an installed voice in Settings.");return;}
        if(!engine.languageReady()){engine.prepareLanguages();return;}
        if((StudioConfig.remote(engine.route)||engine.route==1)&&!remoteReady()){status("Connect or configure audio first","Use Connect TikTok LIVE or the connection card.");return;}
        if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},11);return;}
        engine.start();
    }
    void toggleCamera(){
        if(directActive||connecting||releasing)return;
        if(cameraWanted){disableCameraShare();cameraWanted=false;closeCamera();updateCameraFrame();return;}
        if(checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{Manifest.permission.CAMERA},12);return;}
        cameraWanted=true;updateCameraFrame();bindCamera();
    }
    void disableCameraShare(){
        shareCamera=false;LanAudioServer a=lan;if(a!=null)a.setVideoEnabled(false);
        if(shareCameraButton!=null)shareCameraButton.setText("Share phone camera with PC");
    }
    void toggleCameraShare(){
        if(shareCamera){disableCameraShare();if(cameraWanted)bindCamera();return;}
        if(engine.route!=7||!remoteReady()){status("Connect PC first","Pair the Windows bridge, then enable your phone camera.");return;}
        if(checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{Manifest.permission.CAMERA},15);return;}
        startCameraShare();
    }
    void startCameraShare(){
        if(lan==null||engine.route!=7||!remoteReady()||!resumed)return;
        shareCamera=true;lan.setVideoEnabled(true);cameraWanted=true;updateCameraFrame();bindCamera();
        shareCameraButton.setText("Stop sharing phone camera");
        status("Phone camera sharing enabled","Open Phone Camera on the PC bridge. Add that window to LIVE Studio.");
    }
    void updateCameraFrame(){
        cameraView.setVisibility(cameraWanted?View.VISIBLE:View.GONE);cameraPlaceholder.setVisibility(cameraWanted?View.GONE:View.VISIBLE);
        cameraButton.setText(cameraWanted?"Disable camera":"Enable camera");
        cameraState.setText(cameraWanted?"STARTING…":"OFF");cameraState.setTextColor(cameraWanted?VIOLET:MUTED);if(!cameraWanted)cameraMeta.setText("Tap to focus • pinch to zoom");
        int width=cameraFrame.getWidth();if(width<=0)width=getResources().getDisplayMetrics().widthPixels-dp(64);
        ViewGroup.LayoutParams lp=cameraFrame.getLayoutParams();
        lp.height=cameraWanted?Math.max(dp(240),Math.round(width*(16f/9f))):dp(144);cameraFrame.setLayoutParams(lp);
    }
    void closeCamera(){cameraGeneration++;LanAudioServer a=lan;if(a!=null)a.invalidateVideo();if(camera!=null)camera.getCameraInfo().getZoomState().removeObservers(this);if(provider!=null)provider.unbindAll();camera=null;}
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
                    .setResolutionStrategy(new ResolutionStrategy(new android.util.Size(hd?1920:1280,hd?1080:720),ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)).build();
                Preview useCase=new Preview.Builder().setResolutionSelector(resolution).build();
                useCase.setSurfaceProvider(cameraView.getSurfaceProvider());
                final LanAudioServer receiver=lan;
                if(shareCamera&&engine.route==7&&receiver!=null){
                    final boolean quality=hd;final long videoEpoch=receiver.videoEpoch();
                    ResolutionSelector analysisResolution=new ResolutionSelector.Builder()
                        .setAspectRatioStrategy(AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY)
                        .setResolutionStrategy(new ResolutionStrategy(new android.util.Size(quality?1920:1280,quality?1080:720),ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER)).build();
                    ImageAnalysis analysis=new ImageAnalysis.Builder().setResolutionSelector(analysisResolution)
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build();
                    analysis.setAnalyzer(cameraAnalysis,new ImageAnalysis.Analyzer(){
                        long last;
                        public void analyze(ImageProxy image){
                            try{
                                long now=android.os.SystemClock.elapsedRealtime();
                                if(ticket!=cameraGeneration||!shareCamera||receiver!=lan||!receiver.videoReceiverOnline()||now-last<(quality?50:33))return;
                                last=now;byte[] jpeg=CameraFrameEncoder.encode(image,quality);
                                if(jpeg!=null&&ticket==cameraGeneration&&shareCamera&&receiver==lan)receiver.offerFrame(videoEpoch,jpeg);
                            }finally{image.close();}
                        }
                    });
                    try{camera=provider.bindToLifecycle(this,selector,useCase,analysis);}
                    catch(IllegalArgumentException unsupported){analysis.clearAnalyzer();provider.unbindAll();disableCameraShare();camera=provider.bindToLifecycle(this,selector,useCase);status("PC camera unavailable","This camera cannot combine preview and analysis at that resolution. Try lower camera quality.");}
                }else camera=provider.bindToLifecycle(this,selector,useCase);
                ResolutionInfo info=useCase.getResolutionInfo();resolutionLabel=info==null?"Camera preview":info.getResolution().getWidth()+" × "+info.getResolution().getHeight();
                cameraMeta.setText(resolutionLabel+" • pinch to zoom • tap to focus");
                final androidx.camera.core.Camera current=camera;current.getCameraInfo().getZoomState().observe(this,z->{if(camera==current&&z!=null)cameraMeta.setText(resolutionLabel+" • "+String.format(java.util.Locale.US,"%.1f×",z.getZoomRatio())+" • tap to focus");});
                cameraView.setScaleType(fit?PreviewView.ScaleType.FIT_CENTER:PreviewView.ScaleType.FILL_CENTER);
            }catch(Exception e){disableCameraShare();cameraState.setText("UNAVAILABLE");cameraState.setTextColor(PINK);cameraPlaceholder.setText("Camera unavailable\nClose other apps using the camera, then retry.");cameraPlaceholder.setVisibility(View.VISIBLE);if(creatorState!=null)creatorState.setText("Camera unavailable — return to studio and retry");}
        },ContextCompat.getMainExecutor(this));
    }
    void setLive(String badge,int color,String info){
        if(destroyed)return;liveBadge.setText(badge);liveBadge.setTextColor(color);liveInfo.setText(info);
        liveAction.setText(remoteActive()?"End connection":engine!=null&&engine.route==2?"Connect direct stream":engine!=null&&engine.route==6?"Start private Wi-Fi test":engine!=null&&engine.route==7?"Start PC bridge":engine!=null&&engine.route==1?"Screen-share microphone checklist":"Open route instructions");
        liveAction.setEnabled(!releasing);copyLink.setVisibility(lan!=null&&engine.route==6?View.VISIBLE:View.GONE);qrButton.setVisibility(lan!=null&&engine.route==6?View.VISIBLE:View.GONE);pcTestButton.setVisibility(lan!=null&&engine!=null&&engine.route==7?View.VISIBLE:View.GONE);shareCameraButton.setVisibility(lan!=null&&engine!=null&&engine.route==7?View.VISIBLE:View.GONE);
    }
    void liveAction(){
        if(engine==null||releasing)return;
        if(remoteActive()){stopRemote();return;}
        if(engine.route==6||engine.route==7){startLan();return;}
        if(engine.route==1){screenChecklist();return;}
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
                pcTestSequence=0;lan=result;setLive(engine.route==7?"PC PAIRING":"PRIVATE TEST",CYAN,engine.route==7?"Enter the address and code in the Windows bridge.":lan.url()+"\nOpen on the second device → Start listening. Keep LiveAccent open.");
                updateLan(ticket);
            });
        });
    }
    void updateLan(int ticket){
        if(destroyed||ticket!=remoteGeneration||lan==null)return;
        if(engine.route==7){
            boolean connected=lan.pcOnline();liveBadge.setText(connected?(lan.pocketMode()?"EXPRESSIVE PC":"PC CONNECTED"):"PC PAIRING");liveBadge.setTextColor(connected?CYAN:VIOLET);
            liveInfo.setText("Phone address: "+lan.address()+"\nPairing code: "+lan.pairingCode()+"\n"+(connected?(lan.pocketMode()?"Pocket TTS • American Michael • transcript only":"PC receiver polling"):"Waiting for Windows bridge")+" • delivered: "+(lan.pcPlayed()>0?"#"+lan.pcPlayed():"—")+"\nLIVE Studio: select CABLE Output. Mute physical microphone.");
            pcTestButton.setEnabled(remoteReady()&&engine.maleReady()&&!engine.running());
            shareCameraButton.setEnabled(connected||shareCamera);
            liveInfo.append("\nCamera: "+(!shareCamera?"not shared":!lan.videoReceiverOnline()?"waiting for PC window":lan.frameState().equals("active")?"sending portrait video · "+String.format(java.util.Locale.US,"%.1f fps",lan.cameraFps()):"waiting for a frame"));
            liveInfo.append("\nSetup: "+(connected?"✓ Paired":"○ Pair PC")+" · "+(pcTestSequence>0&&lan.pcPlayed()==pcTestSequence?"✓ PC test played":"○ Send AI test")+" · "+(shareCamera&&lan.frameState().equals("active")?"✓ Camera frames":"○ Share camera")+"\nConfirm CABLE Output meter and a remote listener before LIVE.");
            liveInfo.append("\nAudio queued: "+lan.pcQueueSize()+(lan.pcStarted()>0?" • PC first write "+lan.pcStartDelayMs()+" ms (from queue)":""));
            if(shareCamera&&!connected){disableCameraShare();if(cameraWanted)bindCamera();}
            if(connected&&lan.pocketMode()&&!"en-US".equals(engine.accent))liveInfo.append("\nExpressive PC requires American English. End connection, change accent in Settings, then re-pair.");
            if(pcVoiceReady()&&!engine.running()&&!engine.preparing&&!engine.streaming.loading&&status.getText().toString().equals("Male neural voice pack")){status.setText("Expressive PC voice ready");hint.setText("Send AI voice test to audition through LIVE Studio.");}
            changed();
            if(!remoteReady()&&engine.running())engine.fail("PC connection lost","Restart the PC bridge before continuing.");
        }else liveInfo.setText(lan.url()+"\n"+(lan.listenerOnline()?"Receiver polling":"Waiting for receiver") +" • audio responses: "+lan.received()+" • last playback acknowledgment: "+(lan.lastPlayed()>0?"#"+lan.lastPlayed():"—"));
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
        if(creator!=null)exitCreator();
        restoreCamera=cameraWanted;cameraWanted=false;closeCamera();updateCameraFrame();
        connecting=true;final int ticket=++remoteGeneration;
        setLive("CONNECTING",VIOLET,"Preparing portrait camera and generated audio encoder…");
        cameraPlaceholder.setVisibility(View.GONE);cameraView.setVisibility(View.GONE);
        cameraState.setText("DIRECT • STARTING");cameraState.setTextColor(VIOLET);
        cameraButton.setEnabled(false);flipButton.setEnabled(false);frameButton.setEnabled(false);creatorButton.setEnabled(false);
        ViewGroup.LayoutParams lp=cameraFrame.getLayoutParams();int width=cameraFrame.getWidth();if(width<=0)width=getResources().getDisplayMetrics().widthPixels-dp(64);lp.height=Math.max(dp(240),Math.round(width*16f/9));cameraFrame.setLayoutParams(lp);
        TextureView view=new TextureView(this);directView=view;
        view.setSurfaceTextureListener(new TextureView.SurfaceTextureListener(){
            public void onSurfaceTextureAvailable(android.graphics.SurfaceTexture surface,int w,int h){if(ticket==remoteGeneration&&connecting&&!destroyed)broadcast.start(surface,w,h,front,hd,endpoint);}
            public void onSurfaceTextureSizeChanged(android.graphics.SurfaceTexture surface,int w,int h){}
            public boolean onSurfaceTextureDestroyed(android.graphics.SurfaceTexture surface){return true;}
            public void onSurfaceTextureUpdated(android.graphics.SurfaceTexture surface){}
        });
        cameraFrame.addView(view,new FrameLayout.LayoutParams(-1,-1));
    }
    void flipDirect(){
        if(!directActive||releasing)return;flipButton.setEnabled(false);
        int ticket=remoteGeneration;
        broadcast.flip(ok->{if(!destroyed&&directActive&&ticket==remoteGeneration){flipButton.setEnabled(true);if(ok){front=!front;prefs.edit().putBoolean("front",front).apply();cameraState.setText(front?"FRONT • DIRECT":"REAR • DIRECT");}else Toast.makeText(this,"Camera switch failed. End stream and select camera.",Toast.LENGTH_SHORT).show();}});
    }
    void stopRemote(){
        if(!remoteActive()||releasing)return;
        remoteGeneration++;
        if(engine!=null&&engine.running())engine.stop();
        boolean wasSharing=shareCamera;disableCameraShare();LanAudioServer a=lan;lan=null;if(a!=null)a.close();
        boolean wasDirect=directView!=null;
        connecting=false;directActive=false;
        if(wasDirect){
            releasing=true;
            broadcast.stop(()->{
                if(directView!=null){cameraFrame.removeView(directView);directView=null;}
                releasing=false;cameraWanted=restoreCamera;restoreCamera=false;
                if(!destroyed){cameraButton.setEnabled(true);flipButton.setEnabled(true);frameButton.setEnabled(true);creatorButton.setEnabled(true);updateCameraFrame();if(cameraWanted&&resumed)bindCamera();setLive("NOT LIVE",PINK,"Direct connection ended.");}
            });
        }
        if(wasSharing&&!wasDirect&&cameraWanted&&resumed&&!destroyed)bindCamera();
        if(!destroyed)setLive("NOT LIVE",PINK,wasDirect?"Closing stream and releasing camera…":"Private test ended.");
    }
    @Override public void deliverText(String text,java.util.function.Consumer<Boolean> result){
        final int ticket=remoteGeneration,audioTicket=audioGeneration;final LanAudioServer receiver=lan;
        delivery.execute(()->{boolean accepted; synchronized(audioLock){accepted=ticket==remoteGeneration&&audioTicket==audioGeneration&&receiver!=null&&receiver.offerText(text);}
            ui.post(()->{if(!destroyed)result.accept(accepted&&ticket==remoteGeneration&&audioTicket==audioGeneration);});
        });
    }
    @Override public void deliver(java.io.File wav,java.util.function.Consumer<Boolean> result){
        final int ticket=remoteGeneration;final int audioTicket=audioGeneration;final int route=engine.route;final LanAudioServer receiver=lan;
        delivery.execute(()->{
            boolean ok=false;
            try{
                if(wav.length()>WavPcm.MAX_BYTES||wav.length()<44)throw new java.io.IOException();
                byte[] data=java.nio.file.Files.readAllBytes(wav.toPath());short[] pcm=WavPcm.decode(data);
                synchronized(audioLock){if(ticket==remoteGeneration&&audioTicket==audioGeneration)ok=(route==6||route==7)?receiver!=null&&(route!=7||receiver.pcOnline())&&receiver.offer(data):route==2&&broadcast.offer(pcm);}
            }catch(Exception ignored){}
            final boolean accepted=ok;ui.post(()->{if(!destroyed)result.accept(accepted&&ticket==remoteGeneration&&audioTicket==audioGeneration);});
        });
    }
    void installCameraGestures(){
        final ScaleGestureDetector scale=new ScaleGestureDetector(this,new ScaleGestureDetector.SimpleOnScaleGestureListener(){
            @Override public boolean onScale(ScaleGestureDetector detector){
                if(camera==null)return false;
                androidx.camera.core.ZoomState z=camera.getCameraInfo().getZoomState().getValue();
                if(z==null)return false;float ratio=Math.max(z.getMinZoomRatio(),Math.min(z.getMaxZoomRatio(),z.getZoomRatio()*detector.getScaleFactor()));
                camera.getCameraControl().setZoomRatio(ratio);return true;
            }
        });
        final GestureDetector tap=new GestureDetector(this,new GestureDetector.SimpleOnGestureListener(){
            @Override public boolean onDown(MotionEvent e){return true;}
            @Override public boolean onSingleTapUp(MotionEvent event){
                if(camera!=null)try{MeteringPoint point=cameraView.getMeteringPointFactory().createPoint(event.getX(),event.getY());camera.getCameraControl().startFocusAndMetering(new FocusMeteringAction.Builder(point).setAutoCancelDuration(3,TimeUnit.SECONDS).build());}catch(Exception ignored){}
                return true;
            }
        });
        cameraView.setOnTouchListener((v,event)->{scale.onTouchEvent(event);if(!scale.isInProgress()&&event.getPointerCount()==1)tap.onTouchEvent(event);return true;});
    }
    void openCreator(){
        if(creator!=null||directActive||connecting||releasing)return;
        if(checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{Manifest.permission.CAMERA},14);return;}
        cameraWanted=true;updateCameraFrame();
        closeCamera();cameraFrame.removeView(cameraView);
        creator=new FrameLayout(this);creator.setBackgroundColor(Color.BLACK);
        creator.addView(cameraView,new FrameLayout.LayoutParams(-1,-1));cameraView.setVisibility(View.VISIBLE);
        LinearLayout top=row();top.setPadding(dp(12),dp(8),dp(12),dp(8));top.setBackgroundColor(0xbe090b16);
        top.addView(action("← Studio",WHITE,0xff242c43,()->exitCreator()));hgap(top,8);
        String route=engine.route==1?"SCREEN SHARE":engine.route==6?"PRIVATE TEST":"CAMERA VIEW";
        TextView mode=text(route+"\n"+StudioConfig.ACCENT_NAMES[StudioConfig.accentIndex(engine.accent)],12,CYAN,true);weighted(top,mode);
        top.addView(action("Flip",WHITE,0xff242c43,()->{front=!front;prefs.edit().putBoolean("front",front).apply();bindCamera();}));
        creator.addView(top,new FrameLayout.LayoutParams(-1,-2,Gravity.TOP));
        LinearLayout bottom=column();bottom.setPadding(dp(16),dp(10),dp(16),dp(14));bottom.setBackgroundColor(0xc0090b16);
        creatorCaption=text("",18,WHITE,true);creatorCaption.setGravity(Gravity.CENTER);creatorCaption.setVisibility(subtitles?View.VISIBLE:View.GONE);full(bottom,creatorCaption);
        creatorState=text(status.getText().toString(),14,CYAN,true);creatorState.setGravity(Gravity.CENTER);full(bottom,creatorState);gap(bottom,8);
        creatorStart=action("Start speaking",WHITE,BLUE,()->toggleSpeaking());full(bottom,creatorStart);
        creator.addView(bottom,new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM));
        homeScroll.setVisibility(View.GONE);host.addView(creator,new FrameLayout.LayoutParams(-1,-1));bindCamera();changed();
    }
    void exitCreator(){
        if(creator==null)return;
        closeCamera();creator.removeView(cameraView);host.removeView(creator);creator=null;creatorState=null;creatorStart=null;creatorCaption=null;
        cameraFrame.addView(cameraView,0,new FrameLayout.LayoutParams(-1,-1));homeScroll.setVisibility(View.VISIBLE);updateCameraFrame();if(cameraWanted&&resumed)bindCamera();
    }
    void showQr(){
        LanAudioServer a=lan;if(a==null)return;
        try{
            com.google.zxing.common.BitMatrix matrix=new com.google.zxing.qrcode.QRCodeWriter().encode(a.url(),com.google.zxing.BarcodeFormat.QR_CODE,400,400);
            Bitmap bmp=Bitmap.createBitmap(400,400,Bitmap.Config.ARGB_8888);
            int[] pixels=new int[400*400];for(int y=0;y<400;y++)for(int x=0;x<400;x++)pixels[y*400+x]=matrix.get(x,y)?Color.BLACK:Color.WHITE;
            bmp.setPixels(pixels,0,400,0,0,400,400);
            LinearLayout box=column();box.setPadding(dp(20),dp(8),dp(20),dp(18));ImageView image=new ImageView(this);image.setImageBitmap(bmp);image.setScaleType(ImageView.ScaleType.FIT_CENTER);
            box.addView(image,new LinearLayout.LayoutParams(-1,dp(240)));full(box,text("Scan with a second device on the same Wi-Fi. This code grants access to the private session, so share it only with your tester.",13,WHITE,false));
            new android.app.AlertDialog.Builder(this).setTitle("Private listener QR").setView(box).setPositiveButton("Close",null).show();
        }catch(Exception e){Toast.makeText(this,"QR unavailable. Copy the listener link instead.",Toast.LENGTH_SHORT).show();}
    }
    void chooseRoute(int route){
        if(remoteActive()){Toast.makeText(this,"End the current connection first",Toast.LENGTH_SHORT).show();return;}
        if(engine.running())engine.stop();screenAudioArmed=false;
        engine.route=route;engine.monitor=!StudioConfig.remote(route);engine.repeat=true;
        prefs.edit().putInt("route",route).putBoolean("monitor",engine.monitor).putBoolean("repeat",true).apply();refreshConfig();
    }
    void tiktokSetup(){
        if(remoteActive()){Toast.makeText(this,"End the current connection before changing routes",Toast.LENGTH_SHORT).show();return;}
        String[] routes={"Windows LIVE Studio · recommended","Mobile Gaming screen share · experimental","TikTok stream key · direct RTMP","Private listener test"};
        new android.app.AlertDialog.Builder(this).setTitle("Connect TikTok LIVE").setItems(routes,(d,which)->{
            if(which==0){chooseRoute(7);new android.app.AlertDialog.Builder(this).setTitle("TikTok LIVE Studio PC bridge").setMessage("1. Install VB-CABLE and open the LiveAccent PC Bridge on Windows.\n2. Connect PC and phone to the same trusted Wi-Fi.\n3. In LIVE Studio select CABLE Output as microphone; mute your physical mic and other audio sources.\n4. Start PC bridge here, enter address and pairing code on PC.\n5. Share phone camera here, then open Phone Camera on the PC and select that window in LIVE Studio.\n6. Send AI voice test. Verify camera, audio meter and remote listener. Then tap Start speaking.").setPositiveButton("Start PC bridge",(a,b)->startLan()).setNegativeButton("Later",null).show();}
            else if(which==1){chooseRoute(1);new android.app.AlertDialog.Builder(this).setTitle("Open TikTok LIVE setup").setMessage("In TikTok, tap + → LIVE → Mobile Gaming (if offered). Enable device audio and mute TikTok microphone. Return to LiveAccent to confirm. This is an experimental screen-share route, not microphone replacement.").setPositiveButton("Open LIVE setup",(a,b)->openTikTok(true)).setNegativeButton("Checklist",(a,b)->screenChecklist()).show();}
            else if(which==2){chooseRoute(2);liveAction();}
            else{chooseRoute(6);startLan();}
        }).setNegativeButton("Cancel",null).show();
    }
    void screenChecklist(){
        if(engine.running())engine.stop();
        LinearLayout box=column();box.setPadding(dp(18),dp(8),dp(18),dp(12));
        full(box,text("Android cannot replace the TikTok mic. For this test, open Mobile Gaming LIVE in TikTok, enable device sound and mute TikTok's microphone. Return here after starting screen sharing.",14,WHITE,false));
        String navigation=TikTokSetupService.consumeResult();if(!navigation.isEmpty()){gap(box,8);full(box,text(navigation,13,CYAN,true));}
        Switch gaming=toggle("Mobile Gaming / screen sharing active",false),media=toggle("TikTok device audio enabled",false),muted=toggle("TikTok physical microphone muted",false);
        full(box,gaming);full(box,media);full(box,muted);
        full(box,text("These settings are manually confirmed, not detected by LiveAccent. Verify from another device before going public; otherwise use the PC bridge.",12,MUTED,false));
        android.app.AlertDialog d=new android.app.AlertDialog.Builder(this).setTitle("Screen-share audio check").setView(box).setNegativeButton("Cancel",null).setNeutralButton("Open TikTok",(a,b)->openTikTok(true)).setPositiveButton("Arm test",null).create();
        d.show();d.getButton(-1).setOnClickListener(v->{if(!gaming.isChecked()||!media.isChecked()||!muted.isChecked()){Toast.makeText(this,"Confirm screen sharing and both audio settings",Toast.LENGTH_SHORT).show();return;}screenAudioArmed=true;setLive("TEST ARMED",VIOLET,"Manual settings confirmed. Ask a remote listener whether they hear only generated speech.");d.dismiss();});
    }
    void requestTikTokHandoff(){
        if(remoteActive()||engine.running()){
            new android.app.AlertDialog.Builder(this).setTitle("Pause LiveAccent to open TikTok?").setMessage("Opening TikTok pauses LiveAccent and ends its active connection. For the PC route, keep this app in the foreground and use LIVE Studio on Windows.").setPositiveButton("Stop and open setup",(a,b)->{stopRemote();engine.stop();chooseTikTokDestination();}).setNegativeButton("Keep session",null).show();
        }else chooseTikTokDestination();
    }
    void chooseTikTokDestination(){
        if(engine.route==1){openTikTok(true);return;}
        new android.app.AlertDialog.Builder(this).setTitle("Open TikTok")
            .setItems(new String[]{"Mobile Gaming LIVE setup (phone-only test)","Open TikTok normally"},(d,i)->{
                if(i==0){chooseRoute(1);if(engine.route==1)openTikTok(true);}else launchTikTok(false,false);
            }).setNegativeButton("Cancel",null).show();
    }
    void openTikTok(boolean resumeChecklist){
        if(!resumeChecklist){launchTikTok(false,false);return;}
        boolean enabled=TikTokSetupService.available();
        new android.app.AlertDialog.Builder(this).setTitle("Mobile Gaming LIVE setup")
            .setMessage("Automatic navigation attempts + → LIVE → Mobile Gaming in the installed TikTok app. It never starts a broadcast or changes audio settings. You will confirm device audio and mute TikTok's mic.\n\n"+
              (enabled?"Navigation assistant is enabled. Tap Auto open LIVE setup to use it for this request only.":"Optional permission: the LiveAccent TikTok setup assistant reads visible TikTok control labels for up to 20 seconds to navigate this one request. It does not store or transmit screen information. Android requires you to enable it manually in Accessibility Settings."))
            .setPositiveButton(enabled?"Auto open LIVE setup":"Enable setup assistant",(a,b)->{
                if(enabled)launchTikTok(true,true);else try{waitingForTikTokPermission=true;startActivity(new android.content.Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS));Toast.makeText(this,"Select LiveAccent TikTok setup assistant, enable it, then return and tap Open TikTok LIVE setup.",Toast.LENGTH_LONG).show();}catch(Exception e){Toast.makeText(this,"Accessibility Settings unavailable; use manual setup.",Toast.LENGTH_LONG).show();}
            })
            .setNeutralButton("Open manually",(a,b)->launchTikTok(true,false)).setNegativeButton("Cancel",null).show();
    }
    void launchTikTok(boolean resumeChecklist,boolean automatic){
        for(String pkg:new String[]{"com.zhiliaoapp.musically","com.ss.android.ugc.trill"}){
            android.content.Intent i=getPackageManager().getLaunchIntentForPackage(pkg);
            if(i!=null)try{
                TikTokSetupService.clearResult();
                if(automatic&&!TikTokSetupService.begin(pkg)){Toast.makeText(this,"Assistant unavailable. Use manual setup.",Toast.LENGTH_LONG).show();return;}
                returnFromTikTok=resumeChecklist;startActivity(i);return;
            }catch(android.content.ActivityNotFoundException|SecurityException ignored){returnFromTikTok=false;TikTokSetupService.cancelOnReturn();}
        }
        Toast.makeText(this,"TikTok app not found. Install or open TikTok manually.",Toast.LENGTH_LONG).show();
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
        if(engine.neural.loading||engine.streaming.loading){Toast.makeText(this,"Wait for voice pack preparation",Toast.LENGTH_SHORT).show();return;}
        if(remoteActive()){Toast.makeText(this,"End the connection before changing Settings",Toast.LENGTH_SHORT).show();return;}
        if(engine.running()||engine.preparing)engine.stop();
        settings=new Dialog(this,android.R.style.Theme_Material_NoActionBar);ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setBackground(gradient(BG,0xff11152d,0));LinearLayout box=column();box.setPadding(dp(18),dp(14),dp(18),dp(26));scroll.addView(box,new ScrollView.LayoutParams(-1,-2));settings.setContentView(scroll);
        ViewCompat.setOnApplyWindowInsetsListener(scroll,(v,insets)->{androidx.core.graphics.Insets i=insets.getInsets(WindowInsetsCompat.Type.systemBars()|WindowInsetsCompat.Type.displayCutout());v.setPadding(i.left,i.top,i.right,i.bottom);return insets;});
        LinearLayout header=row();weighted(header,text("Settings",26,WHITE,true));header.addView(action("Close",CYAN,0xff26334a,()->settings.dismiss()));full(box,header);gap(box,9);full(box,text("Voice, camera and LIVE routing",13,MUTED,false));gap(box,16);
        LinearLayout voice=card();full(voice,text("AI VOICE",13,VIOLET,true));
        Spinner input=spinner(StudioConfig.ACCENT_NAMES,StudioConfig.accentIndex(engine.input));field(voice,"Spoken language / recognition",input);
        Spinner accent=spinner(StudioConfig.ACCENT_NAMES,StudioConfig.accentIndex(engine.accent));field(voice,"Output language / accent",accent);
        Spinner voices=spinner(new String[]{"Default installed voice"},0);field(voice,"Voice profile",voices);
        ArrayList<String> ids=new ArrayList<>();
        Switch maleConfirm=toggle("I auditioned this Android voice and it sounds male",engine.systemMaleConfirmed);full(voice,maleConfirm);
        accent.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
            public void onNothingSelected(AdapterView<?> v){}
            public void onItemSelected(AdapterView<?> p,View v,int i,long id){
                String selectedAccent=StudioConfig.ACCENTS[i];java.util.Locale locale=StudioConfig.locale(selectedAccent);ids.clear();ArrayList<String> names=new ArrayList<>();
                boolean neural=VoiceProfiles.neural(selectedAccent);maleConfirm.setVisibility(neural?View.GONE:View.VISIBLE);
                if(neural){java.util.Collections.addAll(ids,VoiceProfiles.ids(selectedAccent));java.util.Collections.addAll(names,VoiceProfiles.names(selectedAccent));}
                else {ids.add("");names.add("Automatic • gender unverified");
                if(engine.initialized&&engine.tts!=null&&engine.tts.getVoices()!=null){
                    List<android.speech.tts.Voice> list=new ArrayList<>(engine.tts.getVoices());list.sort(java.util.Comparator.comparing(android.speech.tts.Voice::isNetworkConnectionRequired).thenComparing(java.util.Comparator.comparingInt(android.speech.tts.Voice::getQuality).reversed()).thenComparing(android.speech.tts.Voice::getName));
                    int local=0,online=0;for(android.speech.tts.Voice a:list)if(StudioConfig.sameVoiceLocale(locale,a.getLocale())){ids.add(a.getName());names.add(a.isNetworkConnectionRequired()?"Online voice "+(++online):"On-device voice "+(++local));}
                }
                }
                ArrayAdapter<String> adapter=new ArrayAdapter<>(MainActivity.this,android.R.layout.simple_spinner_item,names);adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);voices.setAdapter(adapter);int selected=ids.indexOf(engine.preferredVoice);voices.setSelection(Math.max(0,selected));maleConfirm.setChecked(!neural&&selectedAccent.equals(engine.accent)&&engine.systemMaleConfirmed);
            }
        });
        voices.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onNothingSelected(AdapterView<?> p){}public void onItemSelected(AdapterView<?> p,View v,int i,long id){String selected=i>=0&&i<ids.size()?ids.get(i):"";if(!selected.equals(engine.preferredVoice)||!StudioConfig.ACCENTS[accent.getSelectedItemPosition()].equals(engine.accent))maleConfirm.setChecked(false);}});
        full(voice,text("American/British voices are neural male profiles. The initial 103 MB model download needs Wi-Fi; after that voice synthesis runs offline. Other languages use auditioned Android voices.",12,MUTED,false));
        String[] speedNames={"0.85× · relaxed","1.0× · natural","1.15× · faster"};float[] speeds={.85f,1f,1.15f};int si=engine.speed<.95f?0:engine.speed>1.05f?2:1;Spinner speed=spinner(speedNames,si);field(voice,"Speech speed",speed);
        String[] toneNames={"Lower","Natural","Higher"};float[] pitches={.9f,1f,1.1f};Spinner pitch=spinner(toneNames,engine.pitch<.95f?0:engine.pitch>1.05f?2:1);field(voice,"Voice tone",pitch);
        Switch offline=toggle("Use on-device Android recognition only",engine.offline);full(voice,offline);Switch continuous=toggle("Continuous English (offline, remote routes)",engine.continuous);full(voice,continuous);full(voice,text("Download the 74 MB model once. Keeps the microphone open and delivers confirmed phrases. For other spoken languages or local monitoring, Android recognition is used.",12,MUTED,false));full(voice,action("Android voice settings",CYAN,0xff24344d,()->{try{startActivity(new android.content.Intent("com.android.settings.TTS_SETTINGS"));}catch(Exception e){Toast.makeText(this,"Open Android Settings → Text-to-speech output",Toast.LENGTH_LONG).show();}}));full(voice,text("Different languages use on-device translation after a Wi-Fi model download. English accent changes do not require a translation model. Voice availability depends on installed Android speech services.",12,MUTED,false));full(box,voice);gap(box,12);
        LinearLayout audio=card();full(audio,text("AUDIO & CAMERA",13,CYAN,true));Switch monitor=toggle("Play transformed audio locally",engine.monitor),repeat=toggle("Listen again after each phrase",engine.repeat),hide=toggle("Hide transcript during screen share",prefs.getBoolean("hideTranscript",false)),fitMode=toggle("Fit camera frame (no crop)",fit),highQuality=toggle("Detail camera (1080p target; off = smoother 720p)",hd),fastMode=toggle("Fast remote phrase pipeline",engine.fast),segmentMode=toggle("Responsive segmented recognition (Android 13+)",engine.segmented),caption=toggle("Show captions in Creator View",subtitles);
        full(audio,monitor);full(audio,repeat);full(audio,fastMode);full(audio,segmentMode);full(audio,text("Fast mode works with private Wi-Fi or direct stream, local playback off, and repeat on. It listens while earlier speech is generated. Segmented recognition is requested on supported Android speech services; otherwise regular phrases are used.",12,MUTED,false));full(audio,hide);full(audio,fitMode);full(audio,highQuality);full(audio,caption);full(audio,text("Use headphones to reduce echo. Screen-share routes output media audio even if local preview is off; adjust your own device volume carefully.",12,MUTED,false));full(box,audio);gap(box,12);
        LinearLayout routeCard=card();full(routeCard,text("LIVE CONNECTION",13,PINK,true));Spinner route=spinner(StudioConfig.ROUTES,engine.route);field(routeCard,"Broadcast route",route);
        TextView guide=text(StudioConfig.ROUTE_GUIDES[engine.route],12,MUTED,false);gap(routeCard,9);full(routeCard,guide);route.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onNothingSelected(AdapterView<?> v){}public void onItemSelected(AdapterView<?> p,View v,int i,long id){guide.setText(StudioConfig.ROUTE_GUIDES[i]);if(i!=engine.route&&StudioConfig.remote(i))monitor.setChecked(false);}});
        full(box,routeCard);gap(box,17);
        TextView save=action("Save settings",WHITE,BLUE,()->{
            int v=voices.getSelectedItemPosition();String id=v>=0&&v<ids.size()?ids.get(v):"";String selectedAccent=StudioConfig.ACCENTS[accent.getSelectedItemPosition()];
            prefs.edit().putString("input",StudioConfig.ACCENTS[input.getSelectedItemPosition()]).putString("accent",StudioConfig.ACCENTS[accent.getSelectedItemPosition()]).putString("voice",id).putString("maleConfirmed",maleConfirm.isChecked()&&!id.isEmpty()?selectedAccent+"|"+id:"")
                .putFloat("speed",speeds[speed.getSelectedItemPosition()]).putFloat("pitch",pitches[pitch.getSelectedItemPosition()]).putInt("route",route.getSelectedItemPosition()).putBoolean("offline",offline.isChecked()).putBoolean("continuousAsr",continuous.isChecked()).putBoolean("monitor",monitor.isChecked()).putBoolean("repeat",repeat.isChecked()).putBoolean("hideTranscript",hide.isChecked()).putBoolean("fit",fitMode.isChecked()).putBoolean("hd",highQuality.isChecked()).putBoolean("fast",fastMode.isChecked()).putBoolean("segmented",segmentMode.isChecked()).putBoolean("subtitles",caption.isChecked()).apply();
            fit=fitMode.isChecked();hd=highQuality.isChecked();subtitles=caption.isChecked();cameraView.setScaleType(fit?PreviewView.ScaleType.FIT_CENTER:PreviewView.ScaleType.FILL_CENTER);frameButton.setText(fit?"Fit":"Fill");applyPrefs();refreshConfig();settings.dismiss();if(cameraWanted)bindCamera();
        });primaryBackground(save,false);full(box,save);settings.show();if(settings.getWindow()!=null){settings.getWindow().setLayout(-1,-1);settings.getWindow().setStatusBarColor(BG);settings.getWindow().setNavigationBarColor(BG);}
    }
    @Override public void status(String title,String copy){if(destroyed)return;status.setText(title);if(creatorState!=null)creatorState.setText(title);if(!copy.isEmpty())hint.setText(copy);}
    @Override public void transcript(String value){if(!destroyed)transcript.setText(value);}
    @Override public void output(String value,boolean translated){if(destroyed)return;outputText.setText(value.isEmpty()?"The generated phrase will appear here.":value);outputCredit.setVisibility(translated&&!value.isEmpty()?View.VISIBLE:View.GONE);if(creatorCaption!=null)creatorCaption.setText(value+(translated&&!value.isEmpty()?"\nMachine Translated by Google":""));}
    @Override public void queue(int pending,boolean listening){if(destroyed)return;queueText.setText((listening?"Mic listening":"Mic idle")+" • "+pending+" in pipeline");}
    @Override public void flushRemote(){synchronized(audioLock){audioGeneration++;LanAudioServer a=lan;if(a!=null)a.clear();if(broadcast!=null)broadcast.clearAudio();}}
    @Override public void meter(float v){if(!destroyed)wave.setLevel(v);}
    @Override public void metrics(long ms,int phrases){if(destroyed)return;latency.setText(ms<0?"Voice prep —":"Voice prep "+ms+" ms");count.setText(phrases+" phrases");}
    @Override public void changed(){
        if(destroyed||engine==null)return;
        boolean running=engine.running(),male=engine.neuralMode()&&!engine.ready&&!pcVoiceReady(),needs=engine.needsTranslation()&&!engine.languageReady();
        detail.setText((pcVoiceReady()?"Pocket TTS • American Michael (PC)":engine.profileLabel())+(engine.needsTranslation()?" • translated":""));
        String label=running?"■   Stop speaking":engine.neural.loading?"Preparing male voice…":engine.preparing?"Preparing languages…":engine.streaming.loading?"Preparing continuous speech…":"▶   Start speaking";
        startButton.setText(label);startButton.setEnabled(!engine.preparing&&!engine.neural.loading&&!engine.streaming.loading);primaryBackground(startButton,running);
        if(creatorStart!=null){creatorStart.setText(label);creatorStart.setEnabled(!engine.preparing&&!engine.neural.loading&&!engine.streaming.loading);primaryBackground(creatorStart,running);}
        prepareButton.setVisibility(male||needs?View.VISIBLE:View.GONE);prepareButton.setEnabled(!engine.preparing&&!running&&!engine.neural.loading);
        prepareButton.setText(male?(engine.neural.loading?"Preparing male voice…":"Download male voice · 103 MB"):engine.preparing?"Downloading languages…":"Prepare languages over Wi-Fi");
        continuousButton.setVisibility(engine.continuousMode()&&!engine.streaming.ready?View.VISIBLE:View.GONE);continuousButton.setEnabled(!running&&!engine.streaming.loading);continuousButton.setText(engine.streaming.loading?"Preparing continuous English…":engine.streaming.installed()?"Load installed speech model":"Prepare continuous English · 74 MB");
        previewButton.setEnabled(!running&&engine.ready&&!engine.preparing);previewButton.setAlpha(previewButton.isEnabled()?1f:.55f);
    }
    @Override public void onRequestPermissionsResult(int r,String[] p,int[] g){super.onRequestPermissionsResult(r,p,g);if(g.length==0||g[0]!=PackageManager.PERMISSION_GRANTED){if(r==11)status("Microphone permission denied","Enable microphone in Android app permissions.");if(r==12||r==13||r==14||r==15)cameraState.setText("PERMISSION DENIED");return;}if(r==11){if(remoteReady())engine.start();}if(r==15)startCameraShare();if(r==13)directDialog();if(r==14)openCreator();if(r==12){cameraWanted=true;updateCameraFrame();bindCamera();}}
    @Override protected void onResume(){super.onResume();resumed=true;if(cameraWanted)bindCamera();if(waitingForTikTokPermission){waitingForTikTokPermission=false;ui.postDelayed(()->{if(resumed&&!destroyed&&engine.route==1&&TikTokSetupService.available())openTikTok(true);},400);}if(returnFromTikTok){returnFromTikTok=false;TikTokSetupService.cancelOnReturn();ui.post(()->{if(resumed&&!destroyed&&engine.route==1)screenChecklist();});}}
    @Override protected void onStop(){resumed=false;screenAudioArmed=false;if(creator!=null)exitCreator();stopRemote();closeCamera();if(engine!=null&&(engine.running()||engine.preparing))engine.stop();super.onStop();}
    @Override protected void onDestroy(){destroyed=true;stopRemote();ui.removeCallbacksAndMessages(null);broadcast.close();delivery.shutdownNow();closeCamera();cameraAnalysis.shutdownNow();if(engine!=null)engine.close();super.onDestroy();}
    final class WaveView extends View {
        final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);final float[] values=new float[44];
        WaveView(){super(MainActivity.this);setContentDescription("Microphone input level");}
        void setLevel(float v){System.arraycopy(values,1,values,0,values.length-1);values[values.length-1]=v;if(v==0)java.util.Arrays.fill(values,0f);invalidate();}
        @Override protected void onDraw(Canvas canvas){super.onDraw(canvas);float step=getWidth()/(float)values.length;paint.setStrokeWidth(Math.max(dp(2),step*.42f));paint.setStrokeCap(Paint.Cap.ROUND);paint.setShader(new LinearGradient(0,0,getWidth(),0,new int[]{VIOLET,BLUE,CYAN},null,Shader.TileMode.CLAMP));for(int i=0;i<values.length;i++){float h=dp(3)+values[i]*(getHeight()-dp(8));float x=(i+.5f)*step;canvas.drawLine(x,(getHeight()-h)/2,x,(getHeight()+h)/2,paint);}paint.setShader(null);}
    }
}
