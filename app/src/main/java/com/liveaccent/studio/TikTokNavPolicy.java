package com.liveaccent.studio;

import java.util.Locale;

/** A finite, deterministic navigation plan. No action can start a LIVE. */
final class TikTokNavPolicy {
    enum Stage { START, CREATE_OPENED, LIVE_OPENED, DONE }
    enum Action { WAIT, CREATE, LIVE, GAMING, STOP_ALREADY_LIVE, STOP_GAMING_SELECTED }
    static boolean allowedPackage(String pkg){return "com.zhiliaoapp.musically".equals(pkg)||"com.ss.android.ugc.trill".equals(pkg);}
    static String label(CharSequence text){return text==null?"":text.toString().trim().toLowerCase(Locale.ROOT).replaceAll("\\s+"," ");}
    static boolean create(String s){return s.equals("add post")||s.equals("create")||s.equals("new post")||s.equals("+");}
    static boolean liveTab(String s){return s.equals("live");}
    static boolean gaming(String s){return s.equals("mobile gaming")||s.equals("mobile game")||s.equals("screen share")||s.equals("screen sharing");}
    static boolean goLive(String s){return s.equals("go live")||s.equals("start live");}
    static boolean alreadyLive(String s){return s.equals("end live")||s.equals("end livestream")||s.equals("end live stream");}
    static boolean creatorMarker(String s){return s.equals("post")||s.equals("photo")||s.equals("video")||s.equals("story")||s.equals("templates")||s.equals("15s")||s.equals("60s")||s.equals("10m");}
    static Action action(Stage stage,boolean matchedCreate,boolean creatorScreen,boolean matchedLiveTab,
                         boolean launchButton,boolean matchedGaming,boolean gamingSelected,boolean broadcasting){
        if(stage==Stage.DONE)return Action.WAIT;
        if(broadcasting)return Action.STOP_ALREADY_LIVE;
        if(launchButton){
            if(gamingSelected)return Action.STOP_GAMING_SELECTED;
            if(matchedGaming)return Action.GAMING;
            return Action.WAIT;
        }
        if(stage!=Stage.LIVE_OPENED&&creatorScreen&&matchedLiveTab)return Action.LIVE;
        if(stage==Stage.START&&!creatorScreen&&matchedCreate)return Action.CREATE;
        return Action.WAIT;
    }
}
