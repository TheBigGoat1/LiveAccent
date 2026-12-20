package com.liveaccent.studio;
import java.util.ArrayDeque;

/** Main-thread FIFO: bound the pipeline rather than silently accumulate stale speech. */
final class PhraseQueue {
    static final class Phrase {
        final String text;final long endedAt;
        Phrase(String text,long endedAt){this.text=text;this.endedAt=endedAt;}
    }
    private final int capacity;private final ArrayDeque<Phrase> queue=new ArrayDeque<>();
    PhraseQueue(int capacity){this.capacity=capacity;}
    boolean offer(String text,long endedAt){
        if(text==null||text.trim().isEmpty()||full())return false;
        queue.addLast(new Phrase(text.trim(),endedAt));return true;
    }
    Phrase poll(){return queue.pollFirst();}
    boolean full(){return queue.size()>=capacity;}
    int size(){return queue.size();}
    void clear(){queue.clear();}
}
