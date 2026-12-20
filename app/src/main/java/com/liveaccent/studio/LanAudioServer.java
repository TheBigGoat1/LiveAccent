package com.liveaccent.studio;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.*;
import java.util.concurrent.*;

/** Private, token-protected local test endpoint. Camera frames only when explicitly enabled; never raw microphone audio. */
final class LanAudioServer implements AutoCloseable {
    private final ServerSocket server;private final Thread worker;private final String path;
    private final String pairCode;private final long pairDeadline=System.nanoTime()+TimeUnit.MINUTES.toNanos(10);
    private int pairAttempts;private boolean paired;private volatile boolean pocketMode;private volatile long lastPcPoll;private volatile int pcPlayed;
    private final ArrayDeque<Clip> clips=new ArrayDeque<>();
    private int bytes,sequence;private volatile boolean closed;
    static final int MAX_FRAME=2*1024*1024;
    private volatile long lastVideoPoll;
    private long fpsStart;private int fpsCount;private volatile float measuredFps;
    private boolean videoEnabled;private long videoEpoch,frameSequence;private Frame frame;
    private volatile long pcStartDelayMs=-1;private volatile int pcStarted;
    private static final class Frame {final long id,created;final byte[] jpeg;Frame(long id,byte[] jpeg){this.id=id;this.jpeg=jpeg;this.created=System.nanoTime();}}
    private final java.util.concurrent.atomic.AtomicInteger received=new java.util.concurrent.atomic.AtomicInteger();
    private volatile int lastPlayed;private volatile long lastPollNanos;
    private final Set<Socket> sockets=Collections.synchronizedSet(new HashSet<>());
    private final ThreadPoolExecutor clients=new ThreadPoolExecutor(3,3,30,TimeUnit.SECONDS,new ArrayBlockingQueue<>(6),r->{Thread t=new Thread(r,"LiveAccent listener HTTP");t.setDaemon(true);return t;});
    private final ScheduledExecutorService deadlines=Executors.newSingleThreadScheduledExecutor(r->{Thread t=new Thread(r,"LiveAccent HTTP timeout");t.setDaemon(true);return t;});
    private static final class Clip { final int id;final byte[] wav;final boolean text;final long queued=System.nanoTime();Clip(int i,byte[] w,boolean t){id=i;wav=w;text=t;} }
    LanAudioServer(InetAddress address) throws IOException {
        byte[] token=new byte[16];new SecureRandom().nextBytes(token);StringBuilder id=new StringBuilder();for(byte b:token)id.append(String.format(Locale.ROOT,"%02x",b&255));path="/"+id+"/";
        pairCode=String.format(Locale.ROOT,"%08d",new SecureRandom().nextInt(100000000));server=new ServerSocket(0,8,address);worker=new Thread(this::serve,"LiveAccent private receiver");worker.setDaemon(true);worker.start();
    }
    static InetAddress wifiAddress() throws SocketException {
        Enumeration<NetworkInterface> interfaces=NetworkInterface.getNetworkInterfaces();
        while(interfaces.hasMoreElements()){NetworkInterface ni=interfaces.nextElement();if(!ni.isUp()||ni.isLoopback()||!(ni.getName().startsWith("wlan")||ni.getName().startsWith("eth")))continue;
            Enumeration<InetAddress> addresses=ni.getInetAddresses();while(addresses.hasMoreElements()){InetAddress ip=addresses.nextElement();if(ip instanceof Inet4Address&&ip.isSiteLocalAddress())return ip;}}
        throw new SocketException("No private Wi-Fi IPv4");
    }
    String address(){return server.getInetAddress().getHostAddress()+":"+server.getLocalPort();}
    String pairingCode(){return pairCode;}
    synchronized boolean claim(String code){if(closed||paired||System.nanoTime()>pairDeadline||pairAttempts>=8)return false;pairAttempts++;if(!pairCode.equals(code))return false;paired=true;return true;}
    boolean pcOnline(){return lastPcPoll!=0&&System.nanoTime()-lastPcPoll<TimeUnit.SECONDS.toNanos(25);}
    int pcPlayed(){return pcPlayed;}
    int pcStarted(){return pcStarted;}
    long pcStartDelayMs(){return pcStartDelayMs;}
    synchronized int pcQueueSize(){return clips.size();}
    private synchronized void recordStart(int id){for(Clip c:clips)if(c.id==id&&id>pcStarted){pcStarted=id;pcStartDelayMs=TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-c.queued);}}
    boolean videoReceiverOnline(){return lastVideoPoll!=0&&System.nanoTime()-lastVideoPoll<TimeUnit.SECONDS.toNanos(3);}
    synchronized long videoEpoch(){return videoEpoch;}
    synchronized boolean videoEnabled(){return videoEnabled;}
    synchronized void setVideoEnabled(boolean enabled){videoEnabled=enabled;frame=null;videoEpoch++;fpsStart=0;fpsCount=0;measuredFps=0;}
    synchronized void invalidateVideo(){frame=null;videoEpoch++;}
    synchronized boolean offerFrame(long epoch,byte[] jpeg){
        if(closed||!paired||!videoEnabled||!videoReceiverOnline()||epoch!=videoEpoch||jpeg==null||jpeg.length<4||jpeg.length>MAX_FRAME||(jpeg[0]&255)!=255||(jpeg[1]&255)!=216)return false;
        frame=new Frame(++frameSequence,jpeg.clone());
        long now=System.nanoTime();if(fpsStart==0)fpsStart=now;fpsCount++;
        if(now-fpsStart>=TimeUnit.SECONDS.toNanos(1)){measuredFps=fpsCount*1e9f/(now-fpsStart);fpsStart=now;fpsCount=0;}
        return true;
    }
    synchronized float cameraFps(){return frameState().equals("active")?measuredFps:0;}
    synchronized String frameState(){return !videoEnabled?"off":frame==null||System.nanoTime()-frame.created>TimeUnit.SECONDS.toNanos(2)?"waiting":"active";}
    private void replyFrame(OutputStream out,long after)throws IOException{
        Frame current;long epoch;String state;
        synchronized(this){state=frameState();current=frame;epoch=videoEpoch;}
        String extra="X-Camera-Epoch: "+epoch+"\r\nX-Camera-State: "+state+"\r\n";
        if(!state.equals("active")||current==null||current.id<=after)reply(out,"204 No Content","text/plain",new byte[0],extra);
        else reply(out,"200 OK","image/jpeg",current.jpeg,extra+"X-Frame: "+current.id+"\r\n");
    }
    boolean pocketMode(){return pocketMode;}
    synchronized boolean offerText(String text){if(closed||!pocketMode||!pcOnline()||text==null||text.trim().isEmpty())return false;byte[] value=text.getBytes(StandardCharsets.UTF_8);if(value.length>2048||clips.size()>=6)return false;clips.addLast(new Clip(++sequence,value,true));bytes+=value.length;return true;}
    private synchronized boolean activeClip(int id){for(Clip clip:clips)if(clip.id==id)return true;return false;}
    private synchronized void removePlayed(int id){while(!clips.isEmpty()&&clips.peekFirst().id<=id)bytes-=clips.removeFirst().wav.length;}
    String url(){return "http://"+server.getInetAddress().getHostAddress()+":"+server.getLocalPort()+path;}
    synchronized boolean offer(byte[] data){if(closed||pocketMode||data.length<44||data.length>WavPcm.MAX_BYTES)return false;if(paired&&(clips.size()>=12||bytes+data.length>12*1024*1024))return false;while(!clips.isEmpty()&&(clips.size()>=12||bytes+data.length>12*1024*1024))bytes-=clips.removeFirst().wav.length;clips.addLast(new Clip(++sequence,data.clone(),false));bytes+=data.length;return true;}
    int received(){return received.get();}
    int lastPlayed(){return lastPlayed;}
    boolean listenerOnline(){return lastPollNanos!=0&&System.nanoTime()-lastPollNanos<TimeUnit.SECONDS.toNanos(8);}
    synchronized void clear(){clips.clear();bytes=0;}
    synchronized int cursor(){return sequence;}
    synchronized void acknowledge(int id){if(id>0&&id<=sequence)lastPlayed=Math.max(lastPlayed,id);}
    private synchronized Clip next(int after){for(Clip c:clips)if(c.id>after)return c;return null;}
    private void serve(){
        while(!closed)try{
            Socket s=server.accept();
            if(closed){s.close();break;}
            sockets.add(s);
            try{
                clients.execute(()->{
                    ScheduledFuture<?> deadline=null;
                    try(Socket connection=s){
                        deadline=deadlines.schedule(()->{try{s.close();}catch(IOException ignored){}},5,TimeUnit.SECONDS);
                        s.setSoTimeout(1800);handle(s);
                    }catch(IOException|RuntimeException ignored){}finally{if(deadline!=null)deadline.cancel(false);sockets.remove(s);}
                });
            }catch(RejectedExecutionException e){sockets.remove(s);s.close();}
        }catch(IOException|RuntimeException ignored){}
    }
    private void handle(Socket s)throws IOException{
        InputStream in=s.getInputStream();ByteArrayOutputStream line=new ByteArrayOutputStream();int ch;
        while((ch=in.read())!=-1&&ch!='\n'&&line.size()<2048)line.write(ch);
        // Consume bounded headers before replying, preventing a TCP reset on close.
        int total=0;boolean blank=true;
        while((ch=in.read())!=-1 && total++<8192){
            if(ch=='\n'){if(blank)break;blank=true;}else if(ch!='\r'){blank=false;}
        }
        if(total>=8192)return;
        String request=line.toString("US-ASCII").trim();String[] parts=request.split(" ");
        OutputStream out=s.getOutputStream();
        if(parts.length!=3||!parts[0].equals("GET")){reply(out,"400 Bad Request","text/plain",new byte[0],"");return;}
        String target=parts[1];
        if(target.startsWith("/pair?code=")){
            if(claim(target.substring("/pair?code=".length())))reply(out,"200 OK","text/plain",path.getBytes(StandardCharsets.US_ASCII),"");
            else reply(out,"403 Forbidden","text/plain",new byte[0],"");
            return;
        }
        boolean pc=target.startsWith(path+"pc-");
        if(pc){
            synchronized(this){if(!paired){reply(out,"403 Forbidden","text/plain",new byte[0],"");return;}}
            target=path+target.substring((path+"pc-").length());
            if(target.startsWith(path+"frame?after=")){
                long after;try{after=Long.parseLong(target.substring((path+"frame?after=").length()));if(after<0)throw new NumberFormatException();}catch(NumberFormatException e){reply(out,"400 Bad Request","text/plain",new byte[0],"");return;}
                lastVideoPoll=System.nanoTime();replyFrame(out,after);return;
            }
            lastPcPoll=System.nanoTime();
        }
        if(pc&&target.equals(path+"engine?name=pocket")){
            synchronized(this){if(sequence!=0){reply(out,"409 Conflict","text/plain",new byte[0],"");return;}pocketMode=true;}
            reply(out,"204 No Content","text/plain",new byte[0],"");return;
        }
        if(pc&&target.startsWith(path+"start?id=")){
            int id;try{id=Integer.parseInt(target.substring((path+"start?id=").length()));}catch(NumberFormatException e){reply(out,"400 Bad Request","text/plain",new byte[0],"");return;}
            recordStart(id);reply(out,"204 No Content","text/plain",new byte[0],"");return;
        }
        if(pc&&target.startsWith(path+"valid?id=")){
            int id;try{id=Integer.parseInt(target.substring((path+"valid?id=").length()));}catch(NumberFormatException e){reply(out,"400 Bad Request","text/plain",new byte[0],"");return;}
            reply(out,activeClip(id)?"204 No Content":"410 Gone","text/plain",new byte[0],"");return;
        }
        if(target.equals(path)){reply(out,"200 OK","text/html; charset=utf-8",PAGE.getBytes(StandardCharsets.UTF_8),"");return;}
        if(target.equals(path+"cursor")){lastPollNanos=System.nanoTime();reply(out,"200 OK","text/plain",Integer.toString(cursor()).getBytes(StandardCharsets.US_ASCII),"");return;}
        if(target.startsWith(path+"ack?id=")){int id;try{id=Integer.parseInt(target.substring((path+"ack?id=").length()));}catch(NumberFormatException e){reply(out,"400 Bad Request","text/plain",new byte[0],"");return;}
            acknowledge(id);if(pc&&id>0&&activeClip(id)){pcPlayed=Math.max(pcPlayed,id);removePlayed(id);}lastPollNanos=System.nanoTime();reply(out,"204 No Content","text/plain",new byte[0],"");return;}
        if(target.startsWith(path+"next?after=")){int after;try{after=Integer.parseInt(target.substring((path+"next?after=").length()));if(after<0)throw new NumberFormatException();}catch(NumberFormatException e){reply(out,"400 Bad Request","text/plain",new byte[0],"");return;}
            lastPollNanos=System.nanoTime();Clip c=next(after);if(c==null||c.text&&!pc)reply(out,"204 No Content","text/plain",new byte[0],"");else{reply(out,"200 OK",c.text?"text/plain; charset=utf-8":"audio/wav",c.wav,"X-Phrase: "+c.id+"\r\n");received.incrementAndGet();}return;}
        reply(out,"404 Not Found","text/plain",new byte[0],"");
    }
    private void reply(OutputStream out,String code,String type,byte[] payload,String extra)throws IOException{
        out.write(("HTTP/1.1 "+code+"\r\nContent-Type: "+type+"\r\nContent-Length: "+payload.length+"\r\nCache-Control: no-store\r\nReferrer-Policy: no-referrer\r\nX-Content-Type-Options: nosniff\r\nConnection: close\r\n"+extra+"\r\n").getBytes(StandardCharsets.US_ASCII));out.write(payload);out.flush();
    }
    @Override public synchronized void close(){
        closed=true;try{server.close();}catch(IOException ignored){}
        synchronized(sockets){for(Socket s:sockets)try{s.close();}catch(IOException ignored){}sockets.clear();}
        clients.shutdownNow();deadlines.shutdownNow();clear();setVideoEnabled(false);
    }
    private static final String PAGE="""
<!doctype html><html><head><meta name="viewport" content="width=device-width,initial-scale=1"><title>LiveAccent listener</title><style>body{background:#090b16;color:#f7f8ff;font:18px system-ui;margin:0;padding:24px}main{max-width:480px;margin:10vh auto;background:#171c30;border:1px solid #323e62;padding:24px;border-radius:20px}h1{color:#53f2d8}button{width:100%;font:700 18px system-ui;padding:16px;border:0;border-radius:14px;color:white;background:linear-gradient(110deg,#7548ef,#2984c5)}p{line-height:1.5;color:#bbc5df}</style></head><body><main><h1>LiveAccent</h1><p>Private Wi-Fi voice test. Only generated speech is sent to this page. No camera or original microphone audio.</p><button id="play">Start listening</button><p id="status">Waiting for you to start.</p></main><script>
let run=false,last=0,a=null,session=0;const button=document.getElementById('play'),status=document.getElementById('status');let sleep=ms=>new Promise(r=>setTimeout(r,ms));
async function request(path){let ctl=new AbortController(),timer=setTimeout(()=>ctl.abort(),5500);try{return await fetch(path,{cache:'no-store',signal:ctl.signal})}finally{clearTimeout(timer)}}
button.onclick=async()=>{
 if(run){run=false;session++;if(a)await a.close();a=null;button.textContent='Start listening';status.textContent='Stopped.';return;}
 try{
  a=new (window.AudioContext||window.webkitAudioContext)();await a.resume();run=true;let mine=++session;button.textContent='Stop listening';
  // On a new connection skip stale phrases; playback starts from the next live phrase.
  let first=await request('cursor');if(!first.ok)throw Error();last=Number(await first.text());
  while(run&&mine===session){
   try{
    status.textContent='Connected · waiting for next phrase';
    let r=await request('next?after='+last);if(mine!==session)break;
    if(r.status===204){await sleep(180);continue;}if(!r.ok)throw Error();
    let id=Number(r.headers.get('X-Phrase')),wav=await r.arrayBuffer();if(mine!==session)break;
    let buf=await a.decodeAudioData(wav);if(mine!==session)break;
    let src=a.createBufferSource();src.buffer=buf;src.connect(a.destination);src.start();last=id;status.textContent='Playing AI phrase '+last;
    let played=await new Promise(resolve=>{src.onended=()=>resolve(true);setTimeout(()=>resolve(false),buf.duration*1000+1500)});
    if(played&&mine===session){try{await request('ack?id='+id)}catch(e){}}
   }catch(e){if(mine===session){status.textContent='Connection or playback interrupted · retrying';await sleep(950);}}
  }
 }catch(e){status.textContent='Audio unavailable. Check the link and Wi-Fi, then retry.';run=false;if(a)try{await a.close()}catch(e){}a=null;button.textContent='Start listening';}
};
</script></body></html>""";
}
