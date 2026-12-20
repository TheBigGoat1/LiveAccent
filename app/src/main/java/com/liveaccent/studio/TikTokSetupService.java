package com.liveaccent.studio;

import android.accessibilityservice.AccessibilityService;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;

/**
 * Opt-in, user-triggered navigation on TikTok only. No screenshots, gestures, text entry,
 * permission clicks, audio changes, account operations, or broadcast initiation.
 */
public final class TikTokSetupService extends AccessibilityService {
    static TikTokSetupService connected;
    private static String result="";
    static boolean available(){return connected!=null;}
    static boolean begin(String pkg){
        if(connected==null||!TikTokNavPolicy.allowedPackage(pkg))return false;
        connected.beginRequest(pkg);return true;
    }
    static void cancelOnReturn(){if(connected!=null&&connected.active)connected.finish("Navigation stopped. Complete any missing setup steps manually.");}
    static String consumeResult(){String value=result;result="";return value;}
    static void clearResult(){result="";}
    private final Handler main=new Handler(Looper.getMainLooper());
    private boolean active;
    private String target="";
    private long expires,nextClick;
    private TikTokNavPolicy.Stage stage=TikTokNavPolicy.Stage.START;
    private final Runnable tick=this::step;

    @Override protected void onServiceConnected(){super.onServiceConnected();connected=this;}
    @Override public void onAccessibilityEvent(AccessibilityEvent e){ /* bounded timer handles settled screens only */ }
    @Override public void onInterrupt(){if(active)finish("Navigation interrupted. Complete setup manually.");}
    @Override public void onDestroy(){if(active)finish("Navigation assistant disconnected. Complete setup manually.");if(connected==this)connected=null;super.onDestroy();}
    private void beginRequest(String pkg){
        main.removeCallbacks(tick);result="";target=pkg;active=true;stage=TikTokNavPolicy.Stage.START;
        expires=SystemClock.elapsedRealtime()+20000;nextClick=SystemClock.elapsedRealtime()+800;
        main.postDelayed(tick,800);
    }
    private void finish(String message){active=false;target="";stage=TikTokNavPolicy.Stage.DONE;main.removeCallbacks(tick);result=message;android.widget.Toast.makeText(this,message,android.widget.Toast.LENGTH_LONG).show();}
    private void step(){
        if(!active)return;
        long now=SystemClock.elapsedRealtime();
        if(now>=expires){finish("TikTok layout or LIVE availability could not be confirmed. Open + → LIVE → Mobile Gaming manually; no broadcast was started by LiveAccent.");return;}
        if(now<nextClick){main.postDelayed(tick,350);return;}
        AccessibilityNodeInfo root;try{root=getRootInActiveWindow();}catch(RuntimeException unavailable){finish("TikTok window unavailable. Complete setup manually.");return;}
        if(root==null){main.postDelayed(tick,400);return;}
        try{
            if(!target.contentEquals(root.getPackageName()==null?"":root.getPackageName()))return;
            Screen controls=new Screen(root);
            try{
                TikTokNavPolicy.Action action=TikTokNavPolicy.action(stage,controls.create.unique(),controls.markers.size()>=2,
                    controls.live.unique(),controls.goLive,controls.gaming.unique(),controls.selectedGaming,controls.broadcasting);
                switch(action){
                    case STOP_ALREADY_LIVE:finish("An existing LIVE was detected. No TikTok controls were changed.");return;
                    case STOP_GAMING_SELECTED:finish("Mobile Gaming appears selected on the LIVE setup screen. Confirm device audio and microphone settings yourself.");return;
                    case CREATE:
                        if(controls.create.click()){stage=TikTokNavPolicy.Stage.CREATE_OPENED;nextClick=now+900;}break;
                    case LIVE:
                        if(controls.live.click()){stage=TikTokNavPolicy.Stage.LIVE_OPENED;nextClick=now+900;}break;
                    case GAMING:
                        // Stop after opening the mode selector. Selection and audio settings are not assumed.
                        if(controls.gaming.click()){finish("Mobile Gaming control opened. Confirm the mode, enable device audio, and mute the TikTok microphone. No broadcast was started.");return;}break;
                    default:break;
                }
            }finally{controls.close();}
        }catch(RuntimeException ignored){finish("TikTok navigation was unavailable. Complete setup manually.");}
        finally{root.recycle();if(active)main.postDelayed(tick,400);}
    }
    private static final class Target {
        AccessibilityNodeInfo node;boolean ambiguous;
        void add(AccessibilityNodeInfo candidate){
            if(candidate==null)return;
            if(node==null)node=candidate;
            else{if(!node.equals(candidate))ambiguous=true;candidate.recycle();}
        }
        boolean unique(){return node!=null&&!ambiguous;}
        boolean click(){return unique()&&node.isVisibleToUser()&&node.isEnabled()&&node.performAction(AccessibilityNodeInfo.ACTION_CLICK);}
        void close(){if(node!=null)node.recycle();}
    }
    private static final class Screen {
        final Target create=new Target(),live=new Target(),gaming=new Target();
        final Set<String> markers=new HashSet<>();
        boolean goLive,selectedGaming,broadcasting;
        Screen(AccessibilityNodeInfo root){
            Rect bounds=new Rect();root.getBoundsInScreen(bounds);
            if(bounds.width()<100||bounds.height()<100)return;
            ArrayDeque<AccessibilityNodeInfo> queue=new ArrayDeque<>();
            queue.add(AccessibilityNodeInfo.obtain(root));int visited=0;
            try{
                while(!queue.isEmpty()&&visited++<450){
                    AccessibilityNodeInfo n=queue.removeFirst();
                    try{
                        if(!n.isVisibleToUser()||n.isPassword()||n.isEditable())continue;
                        Rect rect=new Rect();n.getBoundsInScreen(rect);
                        boolean bottom=rect.centerY()>bounds.top+bounds.height()*.64;
                        boolean center=Math.abs(rect.centerX()-bounds.centerX())<bounds.width()*.23;
                        // Only compare known exact control labels; nothing from the window is persisted.
                        String[] labels={TikTokNavPolicy.label(n.getText()),TikTokNavPolicy.label(n.getContentDescription())};
                        for(String s:labels){
                            if(bottom&&TikTokNavPolicy.goLive(s)){AccessibilityNodeInfo button=clickableForMarker(n,bounds);if(button!=null){goLive=true;button.recycle();}}
                            if(TikTokNavPolicy.alreadyLive(s))broadcasting=true;
                            if(bottom&&TikTokNavPolicy.creatorMarker(s))markers.add(s);
                            if(bottom&&center&&TikTokNavPolicy.create(s))create.add(clickable(n,bounds));
                            if(bottom&&TikTokNavPolicy.liveTab(s))live.add(clickable(n,bounds));
                            if(TikTokNavPolicy.gaming(s)){
                                if(n.isSelected()||n.isCheckable()&&n.isChecked())selectedGaming=true;
                                gaming.add(clickable(n,bounds));
                            }
                        }
                        for(int i=0;i<n.getChildCount()&&queue.size()<450;i++){AccessibilityNodeInfo child=n.getChild(i);if(child!=null)queue.add(child);}
                    }finally{n.recycle();}
                }
            }finally{while(!queue.isEmpty())queue.remove().recycle();}
        }
        static AccessibilityNodeInfo clickableForMarker(AccessibilityNodeInfo n,Rect screen){
            AccessibilityNodeInfo current=AccessibilityNodeInfo.obtain(n);
            for(int depth=0;current!=null&&depth<3;depth++){
                Rect r=new Rect();current.getBoundsInScreen(r);
                if(current.isClickable()&&current.isVisibleToUser()&&current.isEnabled()&&r.width()>0&&r.height()>0&&r.height()<screen.height()*.35)return current;
                AccessibilityNodeInfo parent=current.getParent();current.recycle();current=parent;
            }
            if(current!=null)current.recycle();return null;
        }
        static AccessibilityNodeInfo clickable(AccessibilityNodeInfo n,Rect screen){
            AccessibilityNodeInfo current=AccessibilityNodeInfo.obtain(n);
            for(int depth=0;current!=null&&depth<3;depth++){
                Rect r=new Rect();current.getBoundsInScreen(r);
                if(current.isClickable()&&current.isVisibleToUser()&&current.isEnabled()&&r.width()>0&&r.height()>0&&r.height()<screen.height()*.35&&r.width()<screen.width()*.95){
                    // Reject parents whose own label is a broadcast action even if a child has a navigation label.
                    if(!TikTokNavPolicy.goLive(TikTokNavPolicy.label(current.getText()))&&!TikTokNavPolicy.goLive(TikTokNavPolicy.label(current.getContentDescription()))&&!TikTokNavPolicy.alreadyLive(TikTokNavPolicy.label(current.getText()))&&!TikTokNavPolicy.alreadyLive(TikTokNavPolicy.label(current.getContentDescription())))return current;
                    current.recycle();return null;
                }
                AccessibilityNodeInfo parent=current.getParent();current.recycle();current=parent;
            }
            if(current!=null)current.recycle();return null;
        }
        void close(){create.close();live.close();gaming.close();}
    }
}
