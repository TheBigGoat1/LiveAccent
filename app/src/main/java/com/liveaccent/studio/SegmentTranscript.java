package com.liveaccent.studio;
import java.util.Locale;

/** Reconcile a provider's terminal full result with already spoken, committed segments. */
final class SegmentTranscript {
    private final StringBuilder committed=new StringBuilder();
    boolean hasSegments(){return committed.length()>0;}
    String segment(String text){
        String value=text==null?"":text.trim();
        if(value.isEmpty())return "";
        if(committed.length()>0)committed.append(' ');
        committed.append(value);
        return value;
    }
    String finalRemainder(String text){
        String value=text==null?"":text.trim();
        if(value.isEmpty()||!hasSegments())return value;
        String[] prior=committed.toString().split("\\s+"),all=value.split("\\s+");
        if(all.length<=prior.length)return "";
        for(int i=0;i<prior.length;i++){
            if(!normalize(prior[i]).equals(normalize(all[i])))return "";
        }
        return String.join(" ",java.util.Arrays.copyOfRange(all,prior.length,all.length));
    }
    private static String normalize(String word){return word.toLowerCase(Locale.ROOT).replaceAll("[\\p{Punct}\\p{P}]","");}
}
