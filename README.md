# LiveAccent v0.8.0 — mobile voice studio
Native Android app for Samsung Galaxy S21. New gaming-inspired interface, real microphone meter, CameraX portrait preview with fit/fill and tap-to-focus, persistent settings for input English variety, output accent, installed voice, speed, tone, offline recognition, camera framing and integration route. The system recognizes English in phrases and generates a synthetic voice; it does not yet preserve original vocal identity or translate languages.
 
## Test
1. Start speaking, pause, hear generated voice. A true end-of-phrase to playback-start delay is shown when playback is prepared.
2. Enable front camera, flip to rear, select Fit to see uncropped frame or Fill to crop to portrait. Verify orientation, proportions, focus, and stop/resume behavior.
3. Save a voice and route in Settings, relaunch, and verify persistence.
4. For TikTok Mobile Gaming, enable device audio and mute TikTok mic if supported, return to LiveAccent, test with a remote viewer. Screen capture and microphone coexistence depend on TikTok and device. No direct streaming engine is included. No stream keys collected.
5. App stops microphone and releases camera when it leaves the foreground. Transformed audio is temporary and cleared when stopping. Android speech engine may use network unless offline recognition is selected; voice labels distinguish local and online.

CI runs unit tests, compiles the Android package and verifies APK signature. Device-level camera, audio quality and remote LIVE tests require actual hardware.
