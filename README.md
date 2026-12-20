# LiveAccent 1.0.0 RC1 — Android + Windows LIVE studio
Native Android app for Samsung Galaxy S21. New gaming-inspired interface, real microphone meter, CameraX portrait preview with fit/fill and tap-to-focus, persistent settings for input English variety, output accent, installed voice, speed, tone, offline recognition, camera framing and integration route. The system recognizes English in phrases and generates a synthetic voice; it does not yet preserve original vocal identity or translate languages.
 
## Test
1. Start speaking, pause, hear generated voice. A true end-of-phrase to playback-start delay is shown when playback is prepared.
2. Enable front camera, flip to rear, select Fit to see uncropped frame or Fill to crop to portrait. Verify orientation, proportions, focus, and stop/resume behavior.
3. Save a voice and route in Settings, relaunch, and verify persistence.
4. For TikTok Mobile Gaming, enable device audio and mute TikTok mic if supported, return to LiveAccent, test with a remote viewer. Screen capture and microphone coexistence depend on TikTok and device. No direct streaming engine is included. No stream keys collected.
5. App stops microphone and releases camera when it leaves the foreground. Transformed audio is temporary and cleared when stopping. Android speech engine may use network unless offline recognition is selected; voice labels distinguish local and online.

CI runs unit tests, compiles the Android package and verifies APK signature. Device-level camera, audio quality and remote LIVE tests require actual hardware.

## v0.9.0 — remote voice delivery
- Select **Private Wi-Fi listener test** in Settings and save. On the LIVE card, start the test. Open the generated private link on a second phone connected to the same trusted Wi-Fi; tap Start listening. Then start speaking in LiveAccent. The test serves synthesized WAV phrases only, not video or microphone PCM. It stops when LiveAccent leaves the foreground. The random URL grants access to the audio during the session; share it only with your intended tester.
- Select **Direct RTMP / RTMPS** if you have an authorized streaming server URL and key. Tap Connect direct stream, enter credentials, and connect. The portrait camera and H.264/AAC encoder use RootEncoder; the audio input is an isolated synthetic PCM queue with silence between phrases, not the microphone. The stream key is not persisted by LiveAccent. Prefer RTMPS.
- Verify sound and framing with a remote viewer. Server acceptance is not proof of remote playback. The app does not request TikTok credentials or stream keys automatically and cannot substitute the native TikTok microphone. Speech conversion is still phrase-based, not a continuous voice-to-voice or lip-sync engine.
- Use headphones or disable local playback for the remote routes. For TikTok screen sharing follow the existing guide and confirm that the device media audio is actually captured.
- Unit tests cover route policy, WAV parsing/resampling, PCM buffering, endpoint validation, and an actual local HTTP receiver exchange.

## v0.10.0 — Creator View, multilingual voices, faster remote pipeline
- Settings now supports English accent variants and Arabic, Mandarin Chinese, Hindi, Japanese, Korean, Spanish, French, German, Swahili and Brazilian Portuguese. Select spoken language and output language separately. For different languages, use **Prepare languages over Wi-Fi** before the session; Google ML Kit downloads the translation models. Actual speech recognition and TTS depend on installed Android engines and languages. The model can make translation mistakes. English accents use the original text, with no translation.
- **Fast remote phrase pipeline** overlaps the next phrase's recognition with translation, synthesis and delivery of earlier phrases only on private Wi-Fi/direct routes when local playback is disabled and repeat is enabled. The bounded queue prevents unbounded latency. This is not a continuous timbre-preserving voice converter.
- **Creator View** puts the camera front and center for screen-share sessions. Flip, focus, pinch to zoom, optionally show translated captions; tap the back control to return. Camera quality requests 1080p or 720p depending on settings; actual preview resolution is shown as supplied by CameraX. Direct streaming uses the corresponding encoder profile. If the 1080p direct encoder fails, select 720p and retry.
- Private test shows a QR link, listener poll status and browser playback completion acknowledgment. Acknowledgment confirms browser playback finished, not that a person heard it. A new listener skips old audio. Stop speaking clears pending phrases and local transmitter buffers; media already fetched/encoded cannot be recalled. Keep the app in the foreground.
- Voice prep delay measures end-of-phrase to local playback start or remote queue acceptance; it is not full viewer latency. For screen share, only a remote TikTok viewer can verify media routing.

CI now builds the ARM64 package for the Galaxy S21 by default to omit unnecessary native libraries. Use `-Puniversal` for a universal developer/emulator build.

## v0.11.0 — real Windows custom-microphone route
- **Connect TikTok LIVE → Windows LIVE Studio:** the phone sends only synthesized WAV to the PC receiver. The Windows bridge selects VB-CABLE's playback endpoint; LIVE Studio uses the corresponding recording endpoint. Phone and PC must be on the same trusted Wi-Fi; eight-digit one-time pairing plus token. See [PC setup](pc/README.md). The PC bridge intentionally does not open any microphone. LIVE Studio and its source/mute settings remain user-controlled.
- **Neural male voices:** Kokoro v0.19 int8, documented Michael/Adam (US) and George/Lewis (UK) speaker IDs. Download the 103 MB pack once (verified SHA-256, extracted into private app storage); synthesis runs offline. No paid API key or separate TTS app. Other languages use Android voices with manual male audition confirmation for broadcast routes. Pitch adjustment is not applied to neural profiles; natural pace is the default. Neural engine speed and recognition quality depend on phone performance.
- Mobile Gaming retains a manual device-audio/mic-muted checklist, no unsupported native TikTok microphone replacement. Direct RTMP still requires authorized credentials. A PC playback acknowledgment is not proof of TikTok audience audio; always perform an actual viewer test.
- Neural sources: sherpa-onnx v1.13.0 (https://github.com/k2-fsa/sherpa-onnx), Kokoro (https://huggingface.co/hexgrad/Kokoro-82M; voice mapping https://k2-fsa.github.io/sherpa/onnx/tts/all/English/kokoro-en-v0_19.html), and upstream eSpeak NG phonemizer source (https://github.com/espeak-ng/espeak-ng). Model archive includes its upstream notices.


### v0.12: expressive PC voice + TikTok handoff
- Optional Pocket TTS on Windows (American Michael voice): streaming PCM directly into VB-CABLE from CPU model, with private paired text-only delivery and bounded queue. See [PC setup](pc/README.md). Requires Python 3.11 and first-use local model download. No paid API or raw mic audio to the PC. The standard Kokoro mode is retained.
- Open TikTok app from the home LIVE card. Mobile Gaming setup opens installed TikTok and reopens the manual audio checklist on return. No guaranteed deep link into LIVE creation, no automatic broadcast, no native mic replacement. Switching apps stops an active LiveAccent connection to avoid misleading LIVE status.

### v0.13: integrated PC camera + responsive recognition
- Explicit paired phone camera sharing, latest-frame portrait JPEG transport, separate Windows Camera window for LIVE Studio Window Capture, front/rear selection, zoom/focus, adjustable PC preview delay (0–3000 ms). No Scrcpy for this route.
- Camera sharing is off by default and ends when the phone connection stops. Video requests cannot keep a failed audio connection marked online. Readiness indicators show queued audio, acknowledged playback and text/WAV queue-to-first-PC-write latency, not viewer latency.
- Android 13+ expressive sessions may request committed recognition segments using the speech service's segmented-session API; no speculative partial transcripts are spoken. Provider-dependent support with regular phrase fallback. Not guaranteed continuous speech or sub-second end-to-end latency.
- Live Studio remains an external authorized broadcaster. Phone-only native TikTok microphone replacement remains unsupported; verify a real remote listener and actual Samsung camera before public LIVE.

## v1.0.0 RC1 — release candidate / end-to-end hardware acceptance

**Primary route:** Samsung phone camera + continuous English microphone recognition → private paired text → expressive male synthesis on Windows → VB-CABLE → TikTok LIVE Studio. No raw microphone PCM is sent to the PC. In standard bridge mode only synthesized WAV is sent. Authorized direct RTMP/RTMPS remains available with an account-issued endpoint and key. Native TikTok microphone replacement is not supported.

- Continuous English ASR uses the streaming Zipformer transducer from sherpa-onnx (Apache 2.0, pinned model revision; model files verified with SHA-256). Download ~74 MB once from the app, then tap Start speaking again. The microphone remains open while confirmed phrases are queued; short pauses trigger generation. No paid API. Settings can disable continuous mode to revert to the Android recognizer. Other spoken languages still use Android recognition/ML Kit translation when necessary.
- Smooth camera mode targets 720p/30 fps; Detail targets 1080p/20 fps. Actual device capabilities, encoding/network/PC speed limit frame rates. Phone reports measured accepted JPEG frame rate, not TikTok video FPS. The PC keeps a bounded manual delay buffer.
- The connection card shows pairing, actual PC test playback acknowledgment, and camera status. These checks do not establish TikTok audience reception.
- Follow the [PC guide](pc/README.md) for one-time setup. Keep phone foreground. Test the full system with a local LIVE Studio recording and a separate remote listener, confirm both video cameras and no original voice, test ten minutes of continuous speech, check delay and interruption behavior, then approve for stable v1.0.0. The app is a debug-signed test candidate, not a production-certified store release.
- Continuous ASR recognizes words and synthesizes a new voice, not waveform-to-waveform conversion or guaranteed emotion/prosody preservation. No guaranteed lip sync or subsecond end-to-end latency. Direct native TikTok use without PC requires an authorized direct streaming endpoint or supported device audio hardware. Screen share remains experimental.
- ASR attribution: https://huggingface.co/csukuangfj/sherpa-onnx-streaming-zipformer-en-2023-06-26 and https://github.com/k2-fsa/sherpa-onnx.
