"""LiveAccent PC Bridge — paired portrait video and AI speech; never opens a microphone."""
import audioop
import io
import ipaddress
import queue
import re
import threading
import time
import urllib.error
import urllib.request
import urllib.parse
import wave
import sys

MAX_WAV = 4 * 1024 * 1024

class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, *args, **kwargs):
        return None

OPENER = urllib.request.build_opener(urllib.request.ProxyHandler({}), NoRedirect())

def server_address(value):
    value = value.strip()
    if '://' not in value:
        value = 'http://' + value
    u = urllib.parse.urlsplit(value)
    if u.scheme != 'http' or u.username or u.password or u.query or u.fragment or u.path not in ('','/') or not u.port:
        raise ValueError('Enter the phone address as IP:port.')
    ip = ipaddress.IPv4Address(u.hostname)
    if not (ip.is_private or ip.is_loopback):
        raise ValueError('Use a trusted private Wi-Fi address.')
    return f'http://{ip}:{u.port}/'

def get(url, limit=MAX_WAV):
    with OPENER.open(urllib.request.Request(url,headers={'Cache-Control':'no-store'}),timeout=5) as r:
        data = r.read(limit+1)
        if len(data)>limit:
            raise ValueError('Receiver sent an oversized response')
        return r.status, r.headers, data

def pair(address, code):
    root=server_address(address)
    if not re.fullmatch(r'[0-9]{8}',code.strip()):
        raise ValueError('Enter the eight-digit code shown on the phone.')
    status,_,data=get(root+'pair?code='+code.strip(),128)
    token=data.decode('ascii')
    if status!=200 or not re.fullmatch(r'/[0-9a-f]{32}/',token):
        raise ValueError('Pairing denied. Restart the phone bridge for a new code.')
    return root.rstrip('/')+token

def wav_to_pcm(data, rate, channels):
    with wave.open(io.BytesIO(data),'rb') as w:
        width, source_channels, source_rate=w.getsampwidth(),w.getnchannels(),w.getframerate()
        if width not in (1,2) or source_channels not in (1,2) or not 8000<=source_rate<=96000 or not 0<w.getnframes()<=source_rate*20:
            raise ValueError('Unsupported or oversized generated audio')
        pcm=w.readframes(w.getnframes())
        if len(pcm)!=w.getnframes()*width*source_channels:
            raise ValueError('Truncated audio')
    if width==1:
        pcm=audioop.bias(pcm,1,-128)
        pcm=audioop.lin2lin(pcm,1,2)
    if source_channels==2:
        pcm=audioop.tomono(pcm,2,.5,.5)
    if source_rate!=rate:
        pcm,_=audioop.ratecv(pcm,2,1,source_rate,rate,None)
    if channels==2:
        pcm=audioop.tostereo(pcm,2,1,1)
    return pcm

def convert_pcm(pcm, source_rate, rate, channels, state):
    if len(pcm)%2:
        raise ValueError('Incomplete PCM sample')
    if source_rate!=rate:
        pcm,state=audioop.ratecv(pcm,2,1,source_rate,rate,state)
    if channels==2:
        pcm=audioop.tostereo(pcm,2,1,1)
    return pcm,state

class Receiver:
    def __init__(self,base,output,rate,channels,stop,notice,audio_factory,pocket=None):
        self.base,self.output,self.rate,self.channels=base,output,rate,channels
        self.stop,self.notice,self.audio_factory=stop,notice,audio_factory
        self.pocket=pocket

    def active(self,seq):
        try:
            status,_,_=get(self.base+f'pc-valid?id={seq}',64)
            return status==204
        except urllib.error.HTTPError as e:
            if e.code==410:return False
            if e.code==404:return True
            raise

    def report_start(self,seq):
        try:get(self.base+f'pc-start?id={seq}',64)
        except urllib.error.HTTPError as e:
            if e.code!=404:raise
    def play_text(self,seq,text):
        if not self.pocket or not text.strip() or len(text.encode('utf-8'))>2048:
            raise ValueError('Invalid expressive speech request')
        start=time.monotonic();check=start;state=None;first=True
        with self.audio_factory(samplerate=self.rate,channels=self.channels,dtype='int16',device=self.output) as stream:
            if not self.active(seq):stream.abort();return False
            for source in self.pocket.chunks(text):
                if self.stop.is_set():stream.abort();return False
                if time.monotonic()-check>=.25:
                    if not self.active(seq):stream.abort();return False
                    check=time.monotonic()
                pcm,state=convert_pcm(source,self.pocket.rate,self.rate,self.channels,state)
                step=1024*self.channels*2
                for i in range(0,len(pcm),step):
                    if self.stop.is_set():stream.abort();return False
                    stream.write(pcm[i:i+step])
                    if first:
                        self.notice(f'Expressive AI phrase #{seq} • first audio {time.monotonic()-start:.2f}s')
                        first=False
                        self.report_start(seq)
            if first:raise ValueError('Voice model returned no audio')
            if not self.active(seq):stream.abort();return False
            stream.stop()
        return not self.stop.is_set()

    def run(self):
        if self.pocket:
            get(self.base+'pc-engine?name=pocket',64)
        _,_,data=get(self.base+'pc-cursor',64)
        last=int(data)
        self.notice('Connected • expressive Pocket TTS ready' if self.pocket else 'Connected • waiting for AI speech')
        while not self.stop.is_set():
            status,h,wav=get(self.base+f'pc-next?after={last}')
            if status==204:
                self.stop.wait(.065)
                continue
            kind=h.get('Content-Type','').split(';')[0]
            if status!=200 or kind not in ('audio/wav','text/plain'):
                raise ValueError('Invalid audio from phone')
            seq=int(h['X-Phrase'])
            if seq<=last:
                raise ValueError('Invalid audio sequence')
            if self.pocket:
                if kind!='text/plain':raise ValueError('Expressive voice needs LiveAccent v0.12 or newer and American English')
                played=self.play_text(seq,wav.decode('utf-8'))
                last=seq
                if not played:continue
                get(self.base+f'pc-ack?id={seq}',64)
                self.notice(f'AI phrase #{seq} delivered • confirm LIVE Studio meter')
                continue
            if kind!='audio/wav':raise ValueError('Choose the Expressive PC launcher for text synthesis')
            pcm=wav_to_pcm(wav,self.rate,self.channels)
            self.notice(f'Playing generated phrase #{seq} into selected output')
            with self.audio_factory(samplerate=self.rate,channels=self.channels,dtype='int16',device=self.output) as stream:
                step=1024*self.channels*2;check=time.monotonic();cancelled=not self.active(seq)
                for i in range(0,len(pcm),step):
                    if cancelled:break
                    if self.stop.is_set():
                        stream.abort();return
                    if time.monotonic()-check>=.25:
                        check=time.monotonic()
                        if not self.active(seq):cancelled=True;break
                    stream.write(pcm[i:i+step])
                    if i==0:self.report_start(seq)
                if cancelled or not self.active(seq):
                    stream.abort();last=seq;continue
                stream.stop()
            if self.stop.is_set():return
            get(self.base+f'pc-ack?id={seq}',64)
            last=seq
            self.notice(f'AI phrase #{seq} delivered • confirm the LIVE Studio meter')

def main():
    import tkinter as tk
    from tkinter import ttk, messagebox
    import webbrowser
    import sounddevice as sd
    root=tk.Tk();root.title('LiveAccent • TikTok LIVE Studio Bridge');root.geometry('710x785');root.minsize(635,740)
    root.configure(bg='#101426')
    style=ttk.Style(root);style.theme_use('clam')
    style.configure('TFrame',background='#101426');style.configure('TLabel',background='#101426',foreground='#e8edf9',font=('Segoe UI',11));style.configure('TButton',font=('Segoe UI',11,'bold'),padding=8);style.configure('TCheckbutton',background='#101426',foreground='#e8edf9',font=('Segoe UI',10))
    panel=ttk.Frame(root,padding=22);panel.pack(fill='both',expand=True)
    tk.Label(panel,text='LiveAccent',font=('Segoe UI',28,'bold'),fg='#53f2d8',bg='#101426').pack(anchor='w')
    ttk.Label(panel,text='Samsung camera + AI voice → TikTok LIVE Studio',wraplength=600).pack(anchor='w',pady=(0,16))
    expressive='--pocket' in sys.argv
    pocket=None
    ttk.Label(panel,text='Expressive mode • Michael (American English) • local CPU' if expressive else 'Standard mode • phone-generated audio',wraplength=620).pack(anchor='w',pady=(0,6))
    address=tk.StringVar();code=tk.StringVar();selected=tk.StringVar();status=tk.StringVar(value='Start PC bridge on your phone first.')
    devices={};events=queue.Queue();stop=threading.Event();worker=None
    paired_base=None;camera_window=None;video_delay=tk.IntVar(value=0)
    def field(label,var):
        ttk.Label(panel,text=label).pack(anchor='w');e=ttk.Entry(panel,textvariable=var,font=('Segoe UI',12));e.pack(fill='x',pady=(2,10));return e
    address_entry=field('Phone address (from LiveAccent)',address)
    code_entry=field('Eight-digit pairing code',code)
    ttk.Label(panel,text='Audio output — choose CABLE Input (VB-Audio Virtual Cable)').pack(anchor='w')
    device_box=ttk.Combobox(panel,textvariable=selected,state='readonly',font=('Segoe UI',10));device_box.pack(fill='x',pady=(2,8))
    row=ttk.Frame(panel);row.pack(fill='x')
    def refresh():
        devices.clear()
        try:
            for index,d in enumerate(sd.query_devices()):
                if d['max_output_channels']>0:
                    host=sd.query_hostapis(d['hostapi'])['name']
                    devices[f"{d['name']}  [{host}] #{index}"]=(index,d)
        except Exception as e:status.set('Audio device list failed: '+str(e));return
        opts=list(devices);device_box['values']=opts
        cables=[o for o in opts if 'CABLE Input' in o and 'VB-Audio' in o]
        if cables:
            wasapi=[c for c in cables if 'WASAPI' in c];selected.set((wasapi or cables)[0])
        else:selected.set('');status.set('Install VB-CABLE and reboot, then Refresh outputs.')
    ttk.Button(row,text='Refresh outputs',command=refresh).pack(side='left')
    ttk.Button(row,text='VB-CABLE official download',command=lambda:webbrowser.open('https://vb-audio.com/Cable/')).pack(side='left',padx=8)
    confirmed=tk.BooleanVar(value=False)
    ttk.Checkbutton(panel,text='LIVE Studio physical microphone and other audio sources are muted',variable=confirmed).pack(anchor='w',pady=9)
    def show(message):events.put(message)
    def start():
        nonlocal worker,stop,pocket
        if worker and worker.is_alive():return
        if selected.get() not in devices:messagebox.showerror('Output required','Choose the virtual audio cable output.');return
        if not confirmed.get():messagebox.showwarning('Before connecting','Mute physical microphone and other audio sources in LIVE Studio. Then confirm.');return
        if 'CABLE Input' not in selected.get() or 'VB-Audio' not in selected.get():
            messagebox.showwarning('Virtual cable required','Select VB-Audio CABLE Input. Speakers are not a reliable custom microphone.');return
        idx,dev=devices[selected.get()]
        try:
            rate=int(dev['default_samplerate']);channels=2 if dev['max_output_channels']>=2 else 1
            sd.check_output_settings(device=idx,channels=channels,dtype='int16',samplerate=rate)
        except Exception as e:messagebox.showerror('Output unavailable',str(e));return
        a,c=address.get(),code.get()
        stop=threading.Event();current=stop
        start_btn.configure(state='disabled');stop_btn.configure(state='normal');device_box.configure(state='disabled')
        status.set('Pairing with phone…')
        def work():
            try:
                nonlocal pocket
                if expressive and pocket is None:
                    show('Loading Pocket TTS and Michael voice. First launch downloads model files; please wait…')
                    from pocket_voice import PocketVoice
                    candidate=PocketVoice();candidate.warm()
                    if current.is_set():return
                    pocket=candidate
                if current.is_set():return
                base=pair(a,c)
                if current.is_set():return
                events.put(('paired',base))
                receiver=Receiver(base,idx,rate,channels,current,show,sd.RawOutputStream,pocket if expressive else None)
                receiver.run()
            except Exception as e:
                if not current.is_set():show('Stopped: '+str(e)+'. Restart phone bridge if pairing expired.')
            finally:events.put(None)
        worker=threading.Thread(target=work,daemon=True);worker.start()
    def halt():
        stop.set();status.set('Stopping…')
        if camera_window:camera_window.close()
    def camera_closed():
        nonlocal camera_window
        camera_window=None
        camera_btn.configure(text='OPEN PHONE CAMERA')
    def open_camera():
        nonlocal camera_window
        if not paired_base:return
        if camera_window:
            camera_window.win.lift();return
        from camera_view import CameraWindow
        camera_window=CameraWindow(root,paired_base,get,video_delay.get,show,camera_closed)
        camera_btn.configure(text='SHOW PHONE CAMERA')

    buttons=ttk.Frame(panel);buttons.pack(fill='x',pady=(4,10))
    start_btn=ttk.Button(buttons,text='PAIR & CONNECT',command=start);start_btn.pack(side='left',fill='x',expand=True)
    stop_btn=ttk.Button(buttons,text='Disconnect',command=halt,state='disabled');stop_btn.pack(side='left',padx=(10,0))
    camera_row=ttk.Frame(panel);camera_row.pack(fill='x',pady=(0,8))
    camera_btn=ttk.Button(camera_row,text='OPEN PHONE CAMERA',command=open_camera,state='disabled');camera_btn.pack(side='left',fill='x',expand=True)
    ttk.Button(camera_row,text='Open LIVE Studio site',command=lambda:webbrowser.open('https://www.tiktok.com/studio/download')).pack(side='left',padx=(8,0))
    delay_row=ttk.Frame(panel);delay_row.pack(fill='x')
    ttk.Label(delay_row,text='Video delay (ms)').pack(side='left')
    ttk.Scale(delay_row,from_=0,to=3000,variable=video_delay,orient='horizontal').pack(side='left',fill='x',expand=True,padx=8)
    ttk.Label(delay_row,textvariable=video_delay,width=5).pack(side='left')
    ttk.Label(panel,text='Window Capture → LiveAccent Phone Camera. Adjust preview delay only after a recorded sync test.',wraplength=620).pack(anchor='w',pady=(4,8))
    tk.Label(panel,textvariable=status,fg='#53f2d8',bg='#1b243a',font=('Segoe UI',11),wraplength=590,justify='left',padx=12,pady=14).pack(fill='x')
    ttk.Label(panel,text='In LIVE Studio add CABLE Output as the microphone. Verify the meter and a remote viewer before a public LIVE. This app never opens the PC microphone.',wraplength=590).pack(anchor='w',pady=12)
    def poll():
        nonlocal paired_base
        while True:
            try:v=events.get_nowait()
            except queue.Empty:break
            if isinstance(v,tuple) and v[0]=='paired':
                paired_base=v[1];camera_btn.configure(state='normal')
                continue
            if v is None:
                paired_base=None;camera_btn.configure(state='disabled')
                if camera_window:camera_window.close()
                start_btn.configure(state='normal');stop_btn.configure(state='disabled');device_box.configure(state='readonly')
                if stop.is_set():status.set('Disconnected')
            else:status.set(v)
        root.after(100,poll)
    def close():
        stop.set()
        if camera_window:camera_window.close()
        root.destroy()
    if expressive:
        status.set('Prepare the voice model before starting a phone pairing code.')
        start_btn.configure(state='disabled')
        def prepare():
            nonlocal pocket
            try:
                from pocket_voice import PocketVoice
                events.put('Preparing local Pocket TTS • first use downloads weights…')
                candidate=PocketVoice();candidate.warm();pocket=candidate
                events.put('Voice prepared • start PC bridge on phone, then enter pairing code.')
            except Exception as e:
                events.put('Pocket TTS setup failed: '+str(e))
            finally:events.put(None)
        worker=threading.Thread(target=prepare,daemon=True);worker.start()
    root.protocol('WM_DELETE_WINDOW',close);refresh();root.after(100,poll);root.mainloop()

if __name__=='__main__':
    if '--self-test' in sys.argv:
        import sounddevice as sd
        assert sd.get_portaudio_version()[0]>0
        assert server_address('127.0.0.1:8080')=='http://127.0.0.1:8080/'
        from camera_view import FrameBuffer
        from PIL import Image
        assert Image.new('RGB',(9,16)).size==(9,16)
        assert FrameBuffer().current(0) is None
    else:main()

