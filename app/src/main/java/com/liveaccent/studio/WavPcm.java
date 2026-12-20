package com.liveaccent.studio;

import java.io.IOException;

/** Strict, bounded PCM WAV reader for Android TTS files, producing mono PCM16. */
final class WavPcm {
    static final int MAX_BYTES=4*1024*1024, RATE=44100;
    static int u16(byte[] b,int p){return (b[p]&255)|((b[p+1]&255)<<8);}
    static long u32(byte[] b,int p){return (long)u16(b,p)|((long)u16(b,p+2)<<16);}
    static boolean tag(byte[] b,int p,String s){if(p<0||p+4>b.length)return false;for(int i=0;i<4;i++)if(b[p+i]!=s.charAt(i))return false;return true;}
    static short[] decode(byte[] b) throws IOException {
        if(b.length<44||b.length>MAX_BYTES||!tag(b,0,"RIFF")||!tag(b,8,"WAVE"))throw new IOException("Invalid WAV");
        int format=0,channels=0,rate=0,bits=0,align=0,start=-1,length=0;
        for(int p=12;p+8<=b.length;){
            long size=u32(b,p+4);int off=p+8;
            if(size>b.length-off)throw new IOException("Truncated WAV");
            if(tag(b,p,"fmt ")&&size>=16){format=u16(b,off);channels=u16(b,off+2);long hz=u32(b,off+4);if(hz>96000)throw new IOException("Sample rate");rate=(int)hz;align=u16(b,off+12);bits=u16(b,off+14);}
            if(tag(b,p,"data")){start=off;length=(int)size;}
            p=off+(int)size+((int)size&1);
        }
        if(format!=1||channels<1||channels>2||rate<8000||start<0||(bits!=8&&bits!=16)||align!=channels*bits/8||length%align!=0)throw new IOException("Unsupported WAV format");
        int samples=length/align;if(samples<=0||samples>rate*20)throw new IOException("Phrase length");
        short[] src=new short[samples];for(int i=0;i<samples;i++){int sum=0;for(int c=0;c<channels;c++){int p=start+i*align+c*bits/8;sum+=bits==16?(short)u16(b,p):((b[p]&255)-128)*256;}src[i]=(short)(sum/channels);}
        int n=(int)((long)samples*RATE/rate);short[] result=new short[n];
        for(int i=0;i<n;i++){long x=(long)i*rate;int a=(int)(x/RATE),f=(int)(x%RATE),z=Math.min(a+1,samples-1);result[i]=(short)(((long)src[a]*(RATE-f)+(long)src[z]*f)/RATE);}
        return result;
    }
}
