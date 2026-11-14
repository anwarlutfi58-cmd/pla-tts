# PLA TTS

TTS engine Android **offline** untuk bahasa Indonesia — suara natural (Piper/VITS),
prosodi & emosi yang bisa diatur, ramah untuk aplikasi berat seperti TikTok.

## Status

- [x] **Minggu 1** — Skeleton engine, muncul di *Settings → Text-to-speech output*, dummy tone, emoji reader, cache LRU, streaming PCM
- [ ] **Minggu 2** — Integrasi Piper `id_ID` via ONNX Runtime Mobile (model INT8, warm-up, streaming)
- [ ] **Minggu 3** — Text normalizer angka lengkap + Sonic pitch/rate + UI Settings
- [ ] **Minggu 4** — Settings UI final (slider volume/nada/kecepatan, toggle emoji/tanda baca, pilih gaya)
- [ ] **Level 3 (opsional)** — Emotional TTS (model terpisah, fase lanjut)

## Fitur

- Bahasa Indonesia (Piper `id_ID`)
- Suara AI natural, 100% offline
- Emoji dibacakan (bisa di-toggle)
- Tanda baca dibaca / hanya jeda (bisa di-toggle)
- Angka → kata ("Rp50.000" → "lima puluh ribu rupiah")
- Volume, nada, kecepatan bisa diatur
- Gaya prosodi: netral, ceria, serius, tegas, lembut
- Ringan & responsif — cocok untuk TikTok/Reels dengan banyak teks pendek

## Build

1. Buka folder ini di **Android Studio Hedgehog (2023.1.1) atau lebih baru**
2. Tunggu Gradle sync selesai
3. `./gradlew assembleDebug`
4. Install APK di HP
5. Buka **Settings → System → Languages & input → Text-to-speech output**
6. Pilih **PLA TTS** sebagai engine default

## Lisensi

Aplikasi ini akan merilis di bawah lisensi MIT (bisa diubah).
Model Piper memiliki lisensinya sendiri — akan dicatat di folder `assets/voices/` saat integrasi minggu 2.