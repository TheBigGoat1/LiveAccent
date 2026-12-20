package com.liveaccent.studio;

import java.util.Locale;

/** Pure preferences and route capabilities, shared with unit tests. */
final class StudioConfig {
    static final String[] ACCENT_NAMES = {"American English", "British English", "Australian English", "Canadian English", "Indian English", "Arabic", "Mandarin Chinese", "Hindi", "Japanese", "Korean", "Spanish", "French", "German", "Swahili", "Portuguese (Brazil)"};
    static final String[] ACCENTS = {"en-US", "en-GB", "en-AU", "en-CA", "en-IN", "ar", "zh-CN", "hi-IN", "ja-JP", "ko-KR", "es-ES", "fr-FR", "de-DE", "sw", "pt-BR"};
    static final String[] ROUTES = {"Local voice preview", "TikTok Mobile Gaming / screen share", "Direct RTMP / RTMPS", "TikTok LIVE Studio / cast", "TikTok device camera LIVE", "External audio / hardware", "Private Wi-Fi listener test", "TikTok LIVE Studio • PC bridge"};
    static final String[] ROUTE_GUIDES = {
        "Start speaking, pause briefly and listen to the transformed voice. No broadcast is active.",
        "In TikTok select Mobile Gaming LIVE. Enable device audio and disable TikTok mic audio if supported. Begin an authorized test LIVE, return to LiveAccent, enable camera if desired and start speaking. Ask a second device to confirm AI audio only. Screen sharing can expose on-screen content.",
        "Requires an authorized RTMP/RTMPS server and stream key. Connect from the LIVE card, then start speaking. Sends portrait camera video and synthesized speech (silence between phrases), not the raw mic. Test with a remote viewer before going public.",
        "Requires an authorized LIVE Studio or cast session and a compatible receiver. Verify audio routing on the receiver; this release does not establish a cast connection.",
        "Android does not let LiveAccent replace TikTok's microphone input. Native camera LIVE remains unverified. Use the screen-share test or an authorized external audio route.",
        "Optional wired audio interface or another supported receiver. Check device compatibility and verify that only transformed media audio is sent. No hardware connection is automatically configured.",
        "Connect two devices to the same trusted Wi-Fi. Start private test, open the generated link on the second device, tap Start listening, then Start speaking here. Voice-only; no TikTok broadcast.",
        "Recommended for TikTok LIVE Studio on Windows. Start PC bridge; enter the phone address and pairing code in LiveAccent PC Bridge. Select VB-Audio CABLE Input on PC, then CABLE Output as LIVE Studio microphone. Share the phone camera and open Phone Camera on PC. In LIVE Studio add Window Capture and mute physical mic and desktop audio. Verify picture, meter and remote listener before going public."
    };
    static int clampIndex(int index, int size) { return Math.max(0, Math.min(index,size-1)); }
    static int accentIndex(String tag) {
        for(int i=0;i<ACCENTS.length;i++) if(ACCENTS[i].equals(tag)) return i;
        return 0;
    }
    static Locale locale(String tag) { return Locale.forLanguageTag(ACCENTS[accentIndex(tag)]); }
    static String language(String tag){return locale(tag).getLanguage();}
    static boolean needsTranslation(String source,String target){return !language(source).equals(language(target));}
    static boolean sameVoiceLocale(Locale wanted,Locale actual){
        return wanted.getLanguage().equals(actual.getLanguage())&&(wanted.getCountry().isEmpty()||wanted.getCountry().equals(actual.getCountry()));
    }
    static boolean fastPipeline(int route,boolean monitor,boolean repeat,boolean fast){return remote(route)&&!monitor&&repeat&&fast;}
    static boolean mediaCapture(int route) { return route==1 || route==3 || route==5; }
    static boolean audioOutput(int route, boolean monitor) { return monitor || mediaCapture(route); }
    static boolean remote(int route) { return route==2 || route==6 || route==7; }
    static boolean directAvailable() { return true; }
}
