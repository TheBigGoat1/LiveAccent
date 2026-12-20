import unittest,io,wave,threading
from http.server import BaseHTTPRequestHandler,ThreadingHTTPServer
from bridge import server_address,pair,wav_to_pcm,Receiver,get
from camera_view import FrameBuffer,fetch_camera
from PIL import Image
from unittest.mock import patch

def sample():
    b=io.BytesIO()
    with wave.open(b,'wb') as w:
        w.setnchannels(1);w.setsampwidth(2);w.setframerate(24000);w.writeframes(b'\x10\x00'*240)
    return b.getvalue()

class BridgeTest(unittest.TestCase):
    def test_address_validation(self):
        self.assertEqual(server_address('192.168.1.12:8080'),'http://192.168.1.12:8080/')
        for bad in ('https://192.168.1.1:80','8.8.8.8:80','http://user@192.168.1.1:80','192.168.1.1:80/other'):
            with self.assertRaises(ValueError):server_address(bad)
    def test_audio_resample(self):
        pcm=wav_to_pcm(sample(),48000,2)
        self.assertIn(len(pcm),(1916,1920))
        self.assertEqual(pcm[:4],b'\x10\x00\x10\x00')
    def test_three_second_camera_delay_at_30fps(self):
        b=FrameBuffer();jpeg=b'\xff\xd8ok'
        for i in range(100):b.ingest(1,'active',i+1,jpeg,now=i/30)
        frame=b.current(3000,now=99/30)
        self.assertIsNotNone(frame);self.assertLessEqual(frame[1],11)
    def test_bad_wav(self):
        with self.assertRaises((ValueError,EOFError,wave.Error)):wav_to_pcm(b'not audio',48000,2)
    def test_real_http_pair_play_ack(self):
        stop=threading.Event();calls=[];writes=[];token='/0123456789abcdef0123456789abcdef/'
        class Handler(BaseHTTPRequestHandler):
            def log_message(self,*args):pass
            def do_GET(self):
                calls.append(self.path)
                if self.path=='/pair?code=12345678':body=token.encode();code=200
                elif self.path==token+'pc-cursor':body=b'0';code=200
                elif self.path==token+'pc-next?after=0':body=sample();code=200
                elif self.path==token+'pc-ack?id=1':body=b'';code=204;stop.set()
                else:body=b'';code=404
                self.send_response(code)
                if 'pc-next' in self.path:self.send_header('Content-Type','audio/wav');self.send_header('X-Phrase','1')
                self.send_header('Content-Length',str(len(body)));self.end_headers();self.wfile.write(body)
        class Device:
            def __init__(self,**kw):self.settings=kw
            def __enter__(self):return self
            def __exit__(self,*args):pass
            def write(self,data):writes.append(data)
            def stop(self):calls.append('drained')
            def abort(self):pass
        with ThreadingHTTPServer(('127.0.0.1',0),Handler) as server:
            t=threading.Thread(target=server.serve_forever,daemon=True);t.start()
            base=pair(f'127.0.0.1:{server.server_port}','12345678')
            Receiver(base,2,48000,2,stop,lambda _:None,Device).run()
            server.shutdown()
        self.assertTrue(writes)
        self.assertLess(calls.index('drained'),calls.index(token+'pc-ack?id=1'))
    def test_expressive_stream_and_ack(self):
        stop=threading.Event();calls=[];writes=[];token='/0123456789abcdef0123456789abcdef/'
        class Handler(BaseHTTPRequestHandler):
            def log_message(self,*args):pass
            def do_GET(self):
                calls.append(self.path)
                if self.path==token+'pc-engine?name=pocket':code=204;body=b''
                elif self.path==token+'pc-cursor':code=200;body=b'0'
                elif self.path==token+'pc-next?after=0':code=200;body=b'Hello!'
                elif self.path==token+'pc-valid?id=1':code=204;body=b''
                elif self.path==token+'pc-ack?id=1':code=204;body=b'';stop.set()
                else:code=404;body=b''
                self.send_response(code);self.send_header('Content-Type','text/plain; charset=utf-8')
                self.send_header('X-Phrase','1');self.send_header('Content-Length',str(len(body)));self.end_headers();self.wfile.write(body)
        class Voice:
            rate=24000
            def chunks(self,text):
                assert text=='Hello!'
                yield b'\x10\x00'*240
                assert writes, 'Audio must start before full synthesis'
                yield b'\x20\x00'*240
        class Device:
            def __init__(self,**kw):pass
            def __enter__(self):return self
            def __exit__(self,*a):pass
            def write(self,pcm):writes.append(pcm)
            def stop(self):calls.append('drained')
            def abort(self):calls.append('aborted')
        with ThreadingHTTPServer(('127.0.0.1',0),Handler) as server:
            t=threading.Thread(target=server.serve_forever,daemon=True);t.start()
            Receiver(f'http://127.0.0.1:{server.server_port}'+token,1,48000,2,stop,lambda _:None,Device,Voice()).run()
            server.shutdown()
        self.assertGreaterEqual(len(writes),2)
        self.assertLess(calls.index('drained'),calls.index(token+'pc-ack?id=1'))
    def test_expressive_cancelled_before_playback(self):
        class Voice:
            rate=24000
            def chunks(self,text):
                raise AssertionError('cancelled speech must not synthesize')
        calls=[]
        class Device:
            def __init__(self,**kw):pass
            def __enter__(self):return self
            def __exit__(self,*a):pass
            def abort(self):calls.append('aborted')
        r=Receiver('http://127.0.0.1:1234/',1,24000,1,threading.Event(),lambda _:None,Device,Voice())
        with patch.object(r,'active',return_value=False):
            self.assertFalse(r.play_text(1,'Hello'))
        self.assertEqual(calls,['aborted'])
    def test_camera_delay_and_cancel(self):
        b=io.BytesIO()
        Image.new('RGB',(90,160),(42,180,200)).save(b,format='JPEG')
        jpeg=b.getvalue();f=FrameBuffer()
        f.ingest(1,'active',1,jpeg,now=10.0)
        f.ingest(1,'active',2,jpeg,now=11.0)
        self.assertEqual(f.current(0,now=11.0)[1],2)
        self.assertEqual(f.current(1000,now=11.0)[1],1)
        self.assertIsNone(f.current(0,now=14.0))
        f.ingest(2,'off',0,None,now=11.1)
        self.assertIsNone(f.current(1000,now=11.2))
        self.assertEqual(f.bytes,0)
    def test_camera_receiver_network_image(self):
        b=io.BytesIO();Image.new('RGB',(90,160),(211,90,120)).save(b,format='JPEG');jpeg=b.getvalue()
        stop=threading.Event();calls=[];notice=[];buf=FrameBuffer()
        class Handler(BaseHTTPRequestHandler):
            def log_message(self,*args):pass
            def do_GET(self):
                calls.append(self.path)
                self.send_response(200 if len(calls)==1 else 204)
                self.send_header('X-Camera-State','active' if len(calls)==1 else 'off')
                self.send_header('X-Camera-Epoch','1' if len(calls)==1 else '2')
                self.send_header('X-Frame','7')
                self.send_header('Content-Type','image/jpeg')
                self.send_header('Content-Length',str(len(jpeg) if len(calls)==1 else 0))
                self.end_headers()
                if len(calls)==1:self.wfile.write(jpeg)
                else:stop.set()
        with ThreadingHTTPServer(('127.0.0.1',0),Handler) as server:
            thread=threading.Thread(target=server.serve_forever,daemon=True);thread.start()
            fetch_camera(f'http://127.0.0.1:{server.server_port}/token/',buf,stop,get,notice.append)
            server.shutdown()
        self.assertEqual(calls,['/token/pc-frame?after=0','/token/pc-frame?after=7'])
        self.assertFalse(notice);self.assertIsNone(buf.current(0))
if __name__=='__main__':unittest.main()
