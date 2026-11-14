# PLA TTS

TTS engine Android **offline** bahasa Indonesia.

## Cara pakai

1. Install APK → buka app **PLA TTS**.
2. Tekan **"Unduh Model Suara"** (~60 MB). Model diunduh langsung ke storage app.
3. Setelah selesai, buka **Settings Android → Text-to-speech output → pilih PLA TTS**.
4. Tekan "Listen to an example" → suara Bahasa Indonesia keluar.

Tidak perlu buka Chrome, tidak perlu taruh file manual.

## Kalau unduhan otomatis gagal

Layar download punya kolom **URL kustom**. Buka
https://huggingface.co/rhasspy/piper-voices
cari folder `id/id_ID/`, tempel URL `.onnx` ke kolom tersebut.

## Build

```bash
./gradlew assembleDebug