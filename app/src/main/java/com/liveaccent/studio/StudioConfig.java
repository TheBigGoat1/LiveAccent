package com.liveaccent.studio;

import java.util.Locale;

/** Pure preferences and route capabilities, shared with unit tests. */
final class StudioConfig {
    static final String[] ACCENT_NAMES = {"American English", "British English", "Australian English", "Canadian English", "Indian English"};
    static final String[] ACCENTS = {"en-US", "en-GB", "en-AU", "en-CA", "en-IN"};
    static final String[] ROUTES = {"Local voice preview", "TikTok Mobile Gaming / screen share", "Direct RTMP / RTMPS", "TikTok LIVE Studio / cast", "TikTok device camera LIVE", "External audio / hardware"};
    static final String[] ROUTE_GUIDES = {
        "Start speaking, pause briefly and listen to the transformed voice. No broadcast is active.",
        "In TikTok select Mobile Gaming LIVE. Enable device audio and disable TikTok mic audio if supported. Begin an authorized test LIVE, return to LiveAccent, enable camera if desired and start speaking. Ask a second device to confirm AI audio only. Screen sharing can expose on-screen content.",
        "Requires an authorized server URL and stream key. Direct audio/video encoding and publishing are not implemented in this release. Never share your stream key in chat.",
        "Requires an authorized LIVE Studio or cast session and a compatible receiver. Verify audio routing on the receiver; this release does not establish a cast connection.",
        "Android does not let LiveAccent replace TikTok's microphone input. Native camera LIVE remains unverified. Use the screen-share test or an authorized external audio route.",
        "Optional wired audio interface or another supported receiver. Check device compatibility and verify that only transformed media audio is sent. No hardware connection is automatically configured."
    };
    static int clampIndex(int index, int size) { return Math.max(0, Math.min(index,size-1)); }
    static int accentIndex(String tag) {
        for(int i=0;i<ACCENTS.length;i++) if(ACCENTS[i].equals(tag)) return i;
        return 0;
    }
    static Locale locale(String tag) { return Locale.forLanguageTag(ACCENTS[accentIndex(tag)]); }
    static boolean mediaCapture(int route) { return route==1 || route==3 || route==5; }
    static boolean audioOutput(int route, boolean monitor) { return monitor || mediaCapture(route); }
    static boolean directAvailable() { return false; }
}
