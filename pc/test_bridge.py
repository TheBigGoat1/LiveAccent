import unittest,io,wave,threading
from http.server import BaseHTTPRequestHandler,ThreadingHTTPServer
from bridge import server_address,pair,wav_to_pcm,Receiver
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
if __name__=='__main__':unittest.main()
