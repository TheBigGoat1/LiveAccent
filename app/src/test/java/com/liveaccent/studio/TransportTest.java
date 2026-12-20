package com.liveaccent.studio;
import org.junit.Test;
import static org.junit.Assert.*;
import java.net.*;
import java.nio.*;
import java.io.*;

public class TransportTest {
    byte[] wave(short... samples){
        ByteBuffer b=ByteBuffer.allocate(44+samples.length*2).order(ByteOrder.LITTLE_ENDIAN);
        b.put("RIFF".getBytes()).putInt(b.capacity()-8).put("WAVEfmt ".getBytes()).putInt(16).putShort((short)1).putShort((short)1).putInt(44100).putInt(88200).putShort((short)2).putShort((short)16).put("data".getBytes()).putInt(samples.length*2);
        for(short sample:samples)b.putShort(sample);return b.array();
    }
    @Test public void pcmDecodeAndSilence() throws Exception {
        short[] samples={-32768,0,32767};assertArrayEquals(samples,WavPcm.decode(wave(samples)));
        PcmQueue queue=new PcmQueue(4);assertTrue(queue.offer(samples));assertFalse(queue.offer(new short[]{1,2}));assertArrayEquals(new byte[]{0,-128,0,0,-1,127,0,0},queue.read(4));assertEquals(0,queue.size());
    }
    @Test public void queueWraps(){PcmQueue q=new PcmQueue(3);assertTrue(q.offer(new short[]{1,2,3}));assertArrayEquals(new byte[]{1,0,2,0},q.read(2));assertTrue(q.offer(new short[]{4,5}));assertArrayEquals(new byte[]{3,0,4,0,5,0},q.read(3));q.clear();assertEquals(0,q.size());}
    @Test(expected=IOException.class) public void malformedWav() throws Exception {WavPcm.decode(new byte[44]);}
    @Test(expected=IOException.class) public void truncatedWav() throws Exception {byte[] data=wave((short)1);data[40]=100;WavPcm.decode(data);}
    @Test public void resample22k() throws Exception {
        byte[] data=wave((short)0,(short)1000);ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN).putInt(24,22050).putInt(28,44100);assertArrayEquals(new short[]{0,500,1000,1000},WavPcm.decode(data));
    }
    @Test public void endpoints(){assertEquals("rtmps://example.com/live/key",StreamEndpoint.make("rtmps://example.com/live/","key"));try{StreamEndpoint.make("https://example.com","key");fail();}catch(IllegalArgumentException expected){}try{StreamEndpoint.make("rtmp://example.com/app","");fail();}catch(IllegalArgumentException expected){}}
    HttpURLConnection get(String url)throws Exception {HttpURLConnection c=(HttpURLConnection)new URL(url).openConnection();c.setConnectTimeout(2000);c.setReadTimeout(3000);return c;}
    @Test public void tokenAndPrivateDelivery() throws Exception {
        try(LanAudioServer server=new LanAudioServer(InetAddress.getByName("127.0.0.1"))){
            String url=server.url();URL u=new URL(url);
            HttpURLConnection missing=get("http://127.0.0.1:"+u.getPort()+"/");assertEquals(404,missing.getResponseCode());missing.disconnect();
            HttpURLConnection page=get(url);assertEquals(200,page.getResponseCode());assertTrue(new String(page.getInputStream().readAllBytes()).contains("Start listening"));page.disconnect();
            HttpURLConnection empty=get(url+"next?after=0");assertEquals(204,empty.getResponseCode());empty.disconnect();
            byte[] wav=wave((short)124);assertTrue(server.offer(wav));
            HttpURLConnection audio=get(url+"next?after=0");assertEquals(200,audio.getResponseCode());assertEquals("1",audio.getHeaderField("X-Phrase"));assertArrayEquals(wav,audio.getInputStream().readAllBytes());audio.disconnect();
            HttpURLConnection done=get(url+"next?after=1");assertEquals(204,done.getResponseCode());done.disconnect();assertEquals(1,server.received());
        }
    }

    @Test public void listenerCursorAckAndClear() throws Exception{
        try(LanAudioServer receiver=new LanAudioServer(InetAddress.getByName("127.0.0.1"))){
            String url=receiver.url();assertTrue(receiver.offer(wave((short)44)));
            HttpURLConnection cursor=get(url+"cursor");assertEquals("1",new String(cursor.getInputStream().readAllBytes()));cursor.disconnect();
            assertTrue(receiver.listenerOnline());assertEquals(0,receiver.lastPlayed());
            HttpURLConnection ack=get(url+"ack?id=1");assertEquals(204,ack.getResponseCode());ack.disconnect();assertEquals(1,receiver.lastPlayed());
            HttpURLConnection bad=get(url+"ack?id=999");assertEquals(204,bad.getResponseCode());bad.disconnect();assertEquals(1,receiver.lastPlayed());
            receiver.clear();HttpURLConnection cleared=get(url+"next?after=0");assertEquals(204,cleared.getResponseCode());cleared.disconnect();
            assertTrue(receiver.offer(wave((short)77)));HttpURLConnection next=get(url+"next?after=1");assertEquals(200,next.getResponseCode());assertEquals("2",next.getHeaderField("X-Phrase"));next.getInputStream().close();next.disconnect();
        }
    }

    @Test public void pcPairingAndPlaybackAck() throws Exception{
        try(LanAudioServer receiver=new LanAudioServer(InetAddress.getByName("127.0.0.1"))){
            String root="http://"+receiver.address();
            HttpURLConnection denied=get(receiver.url()+"pc-cursor");assertEquals(403,denied.getResponseCode());denied.disconnect();
            String wrong=receiver.pairingCode().equals("00000000")?"11111111":"00000000";
            HttpURLConnection bad=get(root+"/pair?code="+wrong);assertEquals(403,bad.getResponseCode());bad.disconnect();
            HttpURLConnection pair=get(root+"/pair?code="+receiver.pairingCode());assertEquals(200,pair.getResponseCode());assertEquals(new URL(receiver.url()).getPath(),new String(pair.getInputStream().readAllBytes()));pair.disconnect();
            HttpURLConnection duplicate=get(root+"/pair?code="+receiver.pairingCode());assertEquals(403,duplicate.getResponseCode());duplicate.disconnect();
            HttpURLConnection cursor=get(receiver.url()+"pc-cursor");assertEquals(200,cursor.getResponseCode());cursor.disconnect();assertTrue(receiver.pcOnline());
            byte[] audio=wave((short)123);assertTrue(receiver.offer(audio));
            HttpURLConnection next=get(receiver.url()+"pc-next?after=0");assertEquals(200,next.getResponseCode());assertArrayEquals(audio,next.getInputStream().readAllBytes());next.disconnect();
            HttpURLConnection ack=get(receiver.url()+"pc-ack?id=1");assertEquals(204,ack.getResponseCode());ack.disconnect();assertEquals(1,receiver.pcPlayed());
        }
    }
}
