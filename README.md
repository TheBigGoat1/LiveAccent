# LiveAccent v0.8.0 — mobile voice studio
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
