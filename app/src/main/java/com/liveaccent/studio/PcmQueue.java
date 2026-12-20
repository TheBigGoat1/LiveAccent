package com.liveaccent.studio;

/** Bounded PCM ring. No raw microphone data enters this queue. */
final class PcmQueue {
    private final short[] ring;private int head,size;
    PcmQueue(int capacity){ring=new short[capacity];}
    synchronized boolean offer(short[] phrase){if(phrase.length==0||phrase.length>ring.length-size)return false;for(short s:phrase){ring[(head+size)%ring.length]=s;size++;}return true;}
    synchronized int size(){return size;}
    synchronized byte[] read(int samples){byte[] out=new byte[samples*2];int n=Math.min(samples,size);for(int i=0;i<n;i++){short s=ring[head];head=(head+1)%ring.length;size--;out[2*i]=(byte)s;out[2*i+1]=(byte)(s>>8);}return out;}
    synchronized void clear(){head=0;size=0;}
}
