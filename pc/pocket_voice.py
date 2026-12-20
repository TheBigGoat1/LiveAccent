"""Optional local CPU speech engine. No API calls or microphone capture during synthesis."""
import time
import wave

class PocketVoice:
    def __init__(self):
        from pocket_tts import TTSModel
        import torch
        torch.set_num_threads(min(4, max(1, torch.get_num_threads())))
        self.model = TTSModel.load_model(language="english")
        self.state = self.model.get_state_for_audio_prompt("michael")
        self.rate = int(self.model.sample_rate)
        if not 8000 <= self.rate <= 96000:
            raise ValueError("Unexpected Pocket TTS sample rate")
    def chunks(self, text):
        # Clip/convert floating point PCM to little-endian signed 16-bit samples.
        for chunk in self.model.generate_audio_stream(self.state, text):
            samples = chunk.detach().cpu().numpy().reshape(-1)
            if not samples.size:
                continue
            yield (samples.clip(-1, 1) * 32767).astype("<i2").tobytes()
    def warm(self):
        for _ in self.chunks("Hello, welcome."):
            pass

def sample(path):
    voice=PocketVoice()
    voice.warm()
    start=time.monotonic()
    size=0;first=None
    with wave.open(path, "wb") as out:
        out.setnchannels(1);out.setsampwidth(2);out.setframerate(voice.rate)
        for pcm in voice.chunks("Hey everyone, welcome to my live stream! How are you doing today? Let me show you something really exciting."):
            if first is None:first=time.monotonic()-start
            size+=len(pcm);out.writeframesraw(pcm)
    elapsed=time.monotonic()-start
    duration=size/2/voice.rate
    assert first is not None and duration>1
    with wave.open(path,"rb") as w:
        assert any(w.readframes(w.getnframes()))
    print(f"Pocket TTS Michael: first PCM {first:.3f}s; audio {duration:.2f}s; total {elapsed:.2f}s")

if __name__=="__main__":
    import sys
    sample(sys.argv[1])
