"""Paired, latest-frame camera receiver. No microphone, no files, no third-party service."""
from collections import deque
import io
import threading
import time
from PIL import Image, ImageOps, ImageTk

MAX_FRAME=2*1024*1024

class FrameBuffer:
    def __init__(self):
        self.lock=threading.Lock();self.frames=deque();self.epoch=None
        self.last=0;self.bytes=0;self.state='waiting';self.received_at=0.0
    def ingest(self,epoch,state,seq,data,now=None):
        now=time.monotonic() if now is None else now
        with self.lock:
            if epoch!=self.epoch or state!='active':
                self.frames.clear();self.bytes=0
                if epoch!=self.epoch:self.last=0
                self.epoch=epoch
            self.state=state
            if state!='active' or data is None:return
            if seq<=self.last or not 4<=len(data)<=MAX_FRAME or data[:2]!=b'\xff\xd8':
                raise ValueError('Invalid camera frame')
            self.last=seq;self.received_at=now
            self.frames.append((now,seq,data));self.bytes+=len(data)
            while len(self.frames)>112 or self.bytes>48*1024*1024 or now-self.frames[0][0]>4.0:
                self.bytes-=len(self.frames.popleft()[2])
    def current(self,delay_ms,now=None):
        now=time.monotonic() if now is None else now
        with self.lock:
            if self.state!='active' or now-self.received_at>2.5:return None
            cutoff=now-max(0,min(3000,delay_ms))/1000
            for item in reversed(self.frames):
                if item[0]<=cutoff:return (self.epoch,item[1],item[2])
            return None
    def clear(self):
        with self.lock:self.frames.clear();self.bytes=0;self.state='waiting';self.received_at=0;self.last=0;self.epoch=None

def fetch_camera(base,buffer,stop,get,notice):
    after=0
    try:
        while not stop.is_set():
            status,headers,data=get(base+f'pc-frame?after={after}',MAX_FRAME)
            state=headers.get('X-Camera-State','')
            if status not in (200,204) or state not in ('active','off','waiting'):
                raise ValueError('Camera support requires updated phone app.')
            epoch=int(headers['X-Camera-Epoch'])
            if status==200:
                if headers.get('Content-Type','').split(';')[0]!='image/jpeg':raise ValueError('Unexpected camera response')
                seq=int(headers['X-Frame'])
                if seq<=after:raise ValueError('Invalid camera frame sequence')
                # Check format and dimensions before admitting untrusted compressed data.
                with Image.open(io.BytesIO(data)) as photo:
                    if photo.format!='JPEG' or not 1<=photo.width<=1920 or not 1<=photo.height<=1920 or photo.width*photo.height>2073600:
                        raise ValueError('Unsupported camera frame dimensions')
                    photo.verify()
                buffer.ingest(epoch,state,seq,data)
                after=seq
            else:buffer.ingest(epoch,state,0,None)
            stop.wait(.025 if state=='active' else .15)
    except Exception as e:
        if not stop.is_set():notice('Phone camera stopped: '+str(e))
    finally:buffer.clear()

class CameraWindow:
    def __init__(self,root,base,get,delay,notice,on_close):
        import tkinter as tk
        self.root=root;self.delay=delay;self.buffer=FrameBuffer();self.stop=threading.Event()
        self.last_key=None;self.photo=None;self.open=True
        self.win=tk.Toplevel(root);self.win.title('LiveAccent Phone Camera')
        height=min(800,max(450,root.winfo_screenheight()-120))
        self.win.geometry(f'{round(height*9/16)}x{height}');self.win.minsize(225,400)
        self.win.configure(bg='black')
        self.label=tk.Label(self.win,bg='black',fg='#91a6bd',text='Waiting for phone camera',font=('Segoe UI',12))
        self.label.pack(fill='both',expand=True)
        self.on_close=on_close;self.win.protocol('WM_DELETE_WINDOW',self.close)
        self.worker=threading.Thread(target=fetch_camera,args=(base,self.buffer,self.stop,get,notice),daemon=True);self.worker.start()
        self.tick()
    def tick(self):
        if not self.open:return
        frame=self.buffer.current(self.delay())
        size=(max(1,self.label.winfo_width()),max(1,self.label.winfo_height()))
        if frame is None:
            if self.last_key is not None:
                self.label.configure(image='',text='Waiting for phone camera');self.photo=None;self.last_key=None
        else:
            key=(frame[0],frame[1],size)
            if key!=self.last_key:
                try:
                    with Image.open(io.BytesIO(frame[2])) as source:
                        preview=ImageOps.contain(source.convert('RGB'),size,Image.Resampling.LANCZOS)
                    self.photo=ImageTk.PhotoImage(preview)
                    self.label.configure(image=self.photo,text='');self.last_key=key
                except Exception:
                    self.buffer.clear()
                    self.label.configure(image='',text='Invalid camera frame');self.photo=None;self.last_key=None
        self.win.after(33,self.tick)
    def close(self):
        if not self.open:return
        self.open=False;self.stop.set();self.buffer.clear();self.win.destroy();self.on_close()
