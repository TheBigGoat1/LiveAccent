# LiveAccent PC Bridge — Windows / TikTok LIVE Studio

**No stream key needed if your account already has TikTok LIVE Studio access.**
This does not modify the TikTok app. It plays the phone's generated speech into a virtual Windows recording device.

1. Install VB-CABLE from https://vb-audio.com/Cable/ and reboot. Do not download drivers from unofficial sites.
2. Start TikTok LIVE Studio. Add the LiveAccent Phone Camera window as the video source after pairing, as described below. Add/select microphone **CABLE Output (VB-Audio Virtual Cable)**. Mute/remove your real microphone, webcam mic, desktop audio and any other unwanted audio sources. Do not go public yet.
3. On your Galaxy S21 open LiveAccent. Download the 103 MB male neural voice on trusted Wi-Fi once. Choose American English / Michael or Adam (or British / George or Lewis).
4. Open **Connect TikTok LIVE → Windows LIVE Studio → Start PC bridge**. Ensure PC and phone use the same private network.
5. On PC run LiveAccent-PC-Bridge.exe. Enter the phone address and eight-digit code; choose **CABLE Input (VB-Audio Virtual Cable)**. Confirm microphone setup and click Pair & Connect.
6. Tap **Send AI voice test (no mic)** on the phone. Verify the LIVE Studio mixer meter moves. Test audio in a recording or with a trusted remote viewer before starting an actual broadcast.
7. Tap Start speaking; speak short phrases and pause. The bridge plays synthetic WAV only; it never opens your physical PC mic. Keep LiveAccent open on the phone. To test the original voice is excluded, speak a distinctive phrase, pause and have a remote listener confirm no original speech was heard, only generated speech.
8. Stop speaking and disconnect bridge when finished. If pairing expires or a connection is lost, end the phone connection and start again for a new code.

With v0.13 and later, the paired PC bridge can receive phone camera video as described below. Older builds were audio-only. Audio transport is over trusted local Wi-Fi (HTTP, one-time code). Do not use public Wi-Fi. A playback acknowledgment means the Windows output completed, not that a TikTok viewer heard it. You must confirm actual LIVE Studio routing. Voice conversion is phrase-based, not yet continuous or lip-synchronized.

Developer launch (Windows with Python 3.11): `pip install -r requirements.txt`, then `python bridge.py`.


## Expressive voice mode (v0.12+)

- On Windows 64-bit install Python 3.11 from https://www.python.org/downloads/ (the Python launcher must be present). Extract the complete PC package.
- Double-click **Start Expressive Voice.cmd**. It creates a private Python environment, installs pinned Pocket TTS 4.0.1 and sounddevice, then opens the bridge. First installation/model loading requires Internet and may use significant disk space. Wait until the model is ready before generating the phone pairing code.
- In LiveAccent select **American English** as output, connect Windows LIVE Studio, then enter the phone pairing code. The PC announces expressive readiness; phone neural voice download is not required for this mode. Tap **Send AI voice test** and audition the actual PC output through LIVE Studio. The phone sends UTF-8 recognized/translated text over trusted private Wi-Fi, not its original microphone audio. The PC generates and plays streaming PCM from Pocket TTS's built-in Michael (American) voice. The standard EXE remains the phone-generated WAV receiver; do not mix the two modes.
- VB-CABLE and LIVE Studio configuration remains the same. Keep LiveAccent foreground; the separate Open TikTok button does not inject audio into TikTok's microphone. Never go LIVE without a remote listener test.
- This reduces model synthesis wait, but recognized text still arrives phrase-by-phrase. PC speed, phone ASR and network latency vary. Voice model loads locally; no paid API or account is intended for the published built-in profile. No cloning of a person's voice is needed.
- Attribution: Pocket TTS by Kyutai (https://github.com/kyutai-labs/pocket-tts; model CC BY 4.0); built-in Michael derives from University of Edinburgh CSTR VCTK corpus p360 (https://datashare.ed.ac.uk/handle/10283/3443), via https://huggingface.co/kyutai/tts-voices. Audition for accent and naturalness before broadcast.

## Integrated phone camera (v0.13+)

The phone camera and microphone are both still on the Galaxy S21. No Scrcpy,
USB debugging, second camera app or extra video driver is required for this mode.
Phone and PC must be on the same trusted private Wi-Fi.

1. Open the standard bridge EXE (in the dist folder), or **Start Expressive Voice.cmd**
   for Pocket TTS. The expressive launcher requires Python 3.11 as described above.
2. Pair it from LiveAccent → Connect TikTok LIVE → Windows LIVE Studio.
3. In LiveAccent tap **Share phone camera with PC**; grant camera permission.
4. On PC click **Open Phone Camera**. A separate portrait video-only window named
   **LiveAccent Phone Camera** opens. Flip cameras and zoom/focus on the Samsung.
5. In TikTok LIVE Studio, add a Window Capture source and choose that window.
   Size it into a portrait scene; select CABLE Output as the only desired mic.
   Disable desktop audio and the physical microphone. Keep LiveAccent foreground.
6. Tap **Send AI voice test (no mic)** and inspect the Studio mixer. Start speaking
   and make a local recording. If the video leads the transformed audio, adjust
   the PC's **Video delay (ms)** by trial and error (0–3000 ms).
7. Have a trusted remote viewer confirm both audio and picture before going public.
   Use **Stop sharing phone camera** to blank video; End connection stops both paths.

This is a latest-frame JPEG feed targeting approximately 12–15 fps (device/network
dependent). The phone requests high or standard camera resolution, not guaranteed
1080p. Actual captured window resolution depends on Windows display scaling and
window size. Video delay is a manual calibration, not automatic lip synchronization.
The phone explicitly enables sharing, and only a paired PC can receive frames.
Private-LAN HTTP is not encrypted; don't use untrusted networks.
No original microphone audio is sent to the bridge. Android speech recognition may
use the configured speech service unless on-device recognition is enabled.

## 1.0.0 RC1 recommended acceptance sequence

Use the matching APK and Windows package. Choose **American English** and **Start Expressive Voice.cmd** for the strongest male voice option. Pair the bridge, send the AI-only test, and confirm playback acknowledgement and CABLE Output meter. Share phone camera, open Phone Camera, and select it in LIVE Studio. On the phone, tap **Prepare continuous English** (74 MB, one-time download), wait for ready, then **Start speaking**. Continuous recognition keeps the mic open while confirmed text is synthesized; the raw mic is not sent across the LAN. The standard EXE uses phone-generated Kokoro WAV instead. Smooth mode targets 720p/30 fps, Detail targets 1080p/20 fps; performance is hardware dependent. The phone reports its accepted JPEG frame rate. Manual video delay is not automatic lip sync.

Acceptance: test a local recording; then use a trusted remote viewer to verify only AI voice, both cameras, intelligibility, delay, and reconnect/stop behavior in a ten-minute session. Do not consider the system production-verified until this succeeds on your actual devices and TikTok account.
