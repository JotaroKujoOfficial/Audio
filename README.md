# Audio Studio — Android native prototype

Native Kotlin + Jetpack Compose project. No HTML/WebView, no runtime permissions needed for file import/export (Storage Access Framework).

## Current implementation
- Import PCM WAV (16-bit, mono/stereo).
- Read sample rate, channel count and duration.
- Analyze peak dBFS, RMS dBFS, clipped sample percentage, peak/RMS ratio, DC offset and a 32-band FFT visualization.
- Apply a conservative local DSP chain: high-pass/DC removal, gentle low-pass, soft-knee-style peak compression and peak limiting.
- Export processed PCM WAV through Android's document picker.
- Preset profiles: Video, Podcast, Vocal, Clean Voice.

## Known limitations — do not mistake these for implemented features
- MP3/AAC/M4A decoding is not implemented yet.
- No live microphone recording/monitoring yet.
- No neural denoiser, dereverberation, voice identity model, LUFS meter or calibrated microphone identification.
- The current FFT display is a coarse spectrum visualization, not a full acoustic diagnosis.
- This is a first functional prototype, not a claim of studio-equivalent sound.

## Build
Open this project in Android Studio and run `:app:assembleDebug`, or push to GitHub and run the `Android APK` workflow. The workflow uploads the debug APK as an Actions artifact.
