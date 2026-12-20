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
