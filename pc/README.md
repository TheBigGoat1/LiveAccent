# LiveAccent PC Bridge — Windows / TikTok LIVE Studio

**No stream key needed if your account already has TikTok LIVE Studio access.**
This does not modify the TikTok app. It plays the phone's generated speech into a virtual Windows recording device.

1. Install VB-CABLE from https://vb-audio.com/Cable/ and reboot. Do not download drivers from unofficial sites.
2. Start TikTok LIVE Studio. Select your PC camera or another authorized video source. Add/select microphone **CABLE Output (VB-Audio Virtual Cable)**. Mute/remove your real microphone, webcam mic, desktop audio and any other unwanted audio sources. Do not go public yet.
3. On your Galaxy S21 open LiveAccent. Download the 103 MB male neural voice on trusted Wi-Fi once. Choose American English / Michael or Adam (or British / George or Lewis).
4. Open **Connect TikTok LIVE → Windows LIVE Studio → Start PC bridge**. Ensure PC and phone use the same private network.
5. On PC run LiveAccent-PC-Bridge.exe. Enter the phone address and eight-digit code; choose **CABLE Input (VB-Audio Virtual Cable)**. Confirm microphone setup and click Pair & Connect.
6. Tap **Send AI voice test (no mic)** on the phone. Verify the LIVE Studio mixer meter moves. Test audio in a recording or with a trusted remote viewer before starting an actual broadcast.
7. Tap Start speaking; speak short phrases and pause. The bridge plays synthetic WAV only; it never opens your physical PC mic. Keep LiveAccent open on the phone. To test the original voice is excluded, speak a distinctive phrase, pause and have a remote listener confirm no original speech was heard, only generated speech.
8. Stop speaking and disconnect bridge when finished. If pairing expires or a connection is lost, end the phone connection and start again for a new code.

PC app and phone bridge do not transmit phone video. PC LIVE Studio can use a PC webcam or its supported screen/camera source. Audio transport is over trusted local Wi-Fi (HTTP, one-time code). Do not use public Wi-Fi. A playback acknowledgment means the Windows output completed, not that a TikTok viewer heard it. You must confirm actual LIVE Studio routing. Voice conversion is phrase-based, not yet continuous or lip-synchronized.

Developer launch (Windows with Python 3.11): `pip install -r requirements.txt`, then `python bridge.py`.


## Expressive voice mode (v0.12+)

- On Windows 64-bit install Python 3.11 from https://www.python.org/downloads/ (the Python launcher must be present). Extract the complete PC package.
- Double-click **Start Expressive Voice.cmd**. It creates a private Python environment, installs pinned Pocket TTS 4.0.1 and sounddevice, then opens the bridge. First installation/model loading requires Internet and may use significant disk space. Wait until the model is ready before generating the phone pairing code.
- In LiveAccent select **American English** as output, connect Windows LIVE Studio, then enter the phone pairing code. The PC announces expressive readiness; phone neural voice download is not required for this mode. Tap **Send AI voice test** and audition the actual PC output through LIVE Studio. The phone sends UTF-8 recognized/translated text over trusted private Wi-Fi, not its original microphone audio. The PC generates and plays streaming PCM from Pocket TTS's built-in Michael (American) voice. The standard EXE remains the phone-generated WAV receiver; do not mix the two modes.
- VB-CABLE and LIVE Studio configuration remains the same. Keep LiveAccent foreground; the separate Open TikTok button does not inject audio into TikTok's microphone. Never go LIVE without a remote listener test.
- This reduces model synthesis wait, but recognized text still arrives phrase-by-phrase. PC speed, phone ASR and network latency vary. Voice model loads locally; no paid API or account is intended for the published built-in profile. No cloning of a person's voice is needed.
- Attribution: Pocket TTS by Kyutai (https://github.com/kyutai-labs/pocket-tts; model CC BY 4.0); built-in Michael derives from University of Edinburgh CSTR VCTK corpus p360 (https://datashare.ed.ac.uk/handle/10283/3443), via https://huggingface.co/kyutai/tts-voices. Audition for accent and naturalness before broadcast.
