package com.liveaccent.studio;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.*;

/** Private, token-protected local test endpoint. No microphone or camera stream. */
final class LanAudioServer implements AutoCloseable {
    private final ServerSocket server;private final Thread worker;private final String path;
    private final ArrayDeque<Clip> clips=new ArrayDeque<>();
    private int bytes,sequence;private volatile boolean closed;private volatile int received;
    private static final class Clip { final int id;final byte[] wav;Clip(int i,byte[] w){id=i;wav=w;} }
    LanAudioServer(InetAddress address) throws IOException {
        byte[] token=new byte[16];new SecureRandom().nextBytes(token);StringBuilder id=new StringBuilder();for(byte b:token)id.append(String.format(Locale.ROOT,"%02x",b&255));path="/"+id+"/";
        server=new ServerSocket(0,8,address);worker=new Thread(this::serve,"LiveAccent private receiver");worker.setDaemon(true);worker.start();
    }
    static InetAddress wifiAddress() throws SocketException {
        Enumeration<NetworkInterface> interfaces=NetworkInterface.getNetworkInterfaces();
        while(interfaces.hasMoreElements()){NetworkInterface ni=interfaces.nextElement();if(!ni.isUp()||ni.isLoopback()||!(ni.getName().startsWith("wlan")||ni.getName().startsWith("eth")))continue;
            Enumeration<InetAddress> addresses=ni.getInetAddresses();while(addresses.hasMoreElements()){InetAddress ip=addresses.nextElement();if(ip instanceof Inet4Address&&ip.isSiteLocalAddress())return ip;}}
        throw new SocketException("No private Wi-Fi IPv4");
    }
    String url(){return "http://"+server.getInetAddress().getHostAddress()+":"+server.getLocalPort()+path;}
    synchronized boolean offer(byte[] data){if(closed||data.length<44||data.length>WavPcm.MAX_BYTES)return false;while(!clips.isEmpty()&&(clips.size()>=12||bytes+data.length>12*1024*1024))bytes-=clips.removeFirst().wav.length;clips.addLast(new Clip(++sequence,data.clone()));bytes+=data.length;return true;}
    int received(){return received;}
    private synchronized Clip next(int after){for(Clip c:clips)if(c.id>after)return c;return null;}
    private void serve(){while(!closed){try(Socket s=server.accept()){s.setSoTimeout(1800);handle(s);}catch(IOException|RuntimeException ignored){}}}
    private void handle(Socket s)throws IOException{
        InputStream in=s.getInputStream();ByteArrayOutputStream line=new ByteArrayOutputStream();int ch;
        while((ch=in.read())!=-1&&ch!='\n'&&line.size()<2048)line.write(ch);
        // Consume bounded headers before replying, preventing a TCP reset on close.
        int total=0,previous=0;boolean blank=true;
        while((ch=in.read())!=-1 && total++<8192){
            if(ch=='\n'){if(blank)break;blank=true;}else if(ch!='\r'){blank=false;}
        }
        if(total>=8192)return;
        String request=line.toString("US-ASCII").trim();String[] parts=request.split(" ");
        OutputStream out=s.getOutputStream();
        if(parts.length!=3||!parts[0].equals("GET")){reply(out,"400 Bad Request","text/plain",new byte[0],"");return;}
        String target=parts[1];
        if(target.equals(path)){reply(out,"200 OK","text/html; charset=utf-8",PAGE.getBytes(StandardCharsets.UTF_8),"");return;}
        if(target.startsWith(path+"next?after=")){int after;try{after=Integer.parseInt(target.substring((path+"next?after=").length()));if(after<0)throw new NumberFormatException();}catch(NumberFormatException e){reply(out,"400 Bad Request","text/plain",new byte[0],"");return;}
            Clip c=next(after);if(c==null)reply(out,"204 No Content","text/plain",new byte[0],"");else{reply(out,"200 OK","audio/wav",c.wav,"X-Phrase: "+c.id+"\r\n");received++;}return;}
        reply(out,"404 Not Found","text/plain",new byte[0],"");
    }
    private void reply(OutputStream out,String code,String type,byte[] payload,String extra)throws IOException{
        out.write(("HTTP/1.1 "+code+"\r\nContent-Type: "+type+"\r\nContent-Length: "+payload.length+"\r\nCache-Control: no-store\r\nReferrer-Policy: no-referrer\r\nX-Content-Type-Options: nosniff\r\nConnection: close\r\n"+extra+"\r\n").getBytes(StandardCharsets.US_ASCII));out.write(payload);out.flush();
    }
    @Override public synchronized void close(){closed=true;try{server.close();}catch(IOException ignored){}clips.clear();bytes=0;}
    private static final String PAGE="""
<!doctype html><html><head><meta name="viewport" content="width=device-width,initial-scale=1"><title>LiveAccent listener</title><style>body{background:#090b16;color:#f7f8ff;font:18px system-ui;margin:0;padding:24px}main{max-width:480px;margin:10vh auto;background:#171c30;border:1px solid #323e62;padding:24px;border-radius:20px}h1{color:#53f2d8}button{width:100%;font:700 18px system-ui;padding:16px;border:0;border-radius:14px;color:white;background:linear-gradient(110deg,#7548ef,#2984c5)}p{line-height:1.5;color:#bbc5df}</style></head><body><main><h1>LiveAccent</h1><p>Private Wi-Fi voice test. Only generated speech is sent to this page. No camera or original microphone audio.</p><button id="play">Start listening</button><p id="status">Waiting for you to start.</p></main><script>
let run=false,last=0,a=null,session=0;const button=document.getElementById('play'),status=document.getElementById('status');let sleep=ms=>new Promise(r=>setTimeout(r,ms));
button.onclick=async()=>{if(run){run=false;session++;if(a)await a.close();a=null;button.textContent='Start listening';status.textContent='Stopped.';return;}try{a=new (window.AudioContext||window.webkitAudioContext)();await a.resume();run=true;let mine=++session;button.textContent='Stop listening';while(run&&mine===session){try{status.textContent='Connected · waiting for next phrase';let r=await fetch('next?after='+last,{cache:'no-store'});if(mine!==session)break;if(r.status===204){await sleep(400);continue;}if(!r.ok)throw Error();let id=Number(r.headers.get('X-Phrase')),wav=await r.arrayBuffer();if(mine!==session)break;let buf=await a.decodeAudioData(wav);if(mine!==session)break;let src=a.createBufferSource();src.buffer=buf;src.connect(a.destination);src.start();last=id;status.textContent='Playing AI phrase '+last;await new Promise(resolve=>{src.onended=resolve;setTimeout(resolve,buf.duration*1000+1000)});}catch(e){if(mine===session){status.textContent='Connection or playback interrupted · retrying';await sleep(1200);}}}}catch(e){status.textContent='Audio unavailable. Try Chrome on the same Wi-Fi.';run=false;button.textContent='Start listening';}};
</script></body></html>""";
}
