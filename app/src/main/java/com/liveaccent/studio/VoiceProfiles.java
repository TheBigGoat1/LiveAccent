package com.liveaccent.studio;

/** Documented Kokoro v0.19 speaker IDs, not inferred Android voice genders. */
final class VoiceProfiles {
    static boolean neural(String accent){return "en-US".equals(accent)||"en-GB".equals(accent);}
    static int speaker(String accent,String name){
        if("en-GB".equals(accent))return "kokoro-lewis".equals(name)?10:9;
        if("en-US".equals(accent))return "kokoro-adam".equals(name)?5:6;
        throw new IllegalArgumentException("No neural voice for selected accent");
    }
    static String[] ids(String accent){return "en-GB".equals(accent)?new String[]{"kokoro-george","kokoro-lewis"}:new String[]{"kokoro-michael","kokoro-adam"};}
    static String[] names(String accent){return "en-GB".equals(accent)?new String[]{"George • British male","Lewis • British male"}:new String[]{"Michael • American male","Adam • American male"};}
    static String label(String accent,String name){
        if(!neural(accent))return "Android voice • audition to confirm male";
        String[] ids=ids(accent),names=names(accent);return ids[1].equals(name)?names[1]:names[0];
    }
    static String normalize(String text){
        text=text.trim().replaceAll("\\s+"," ");
        if(!text.isEmpty()&&!text.matches("(?s).*[.!?…]$"))text+=".";
        return text;
    }
}
