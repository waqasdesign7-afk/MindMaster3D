# Product Photo Studio

A fresh native Android application project, separate from the previous MindMaster 3D app source.

## Included in this first implementation
- Compose-based studio UI
- Android system photo picker
- Product preview with bounded image decoding
- Three distinct style selections: Clean Studio, Luxury, Lifestyle
- High-quality JPEG export to Pictures/Product Photo Studio using MediaStore
- Android share sheet
- Build workflow for a debug APK

## AI integration status
AI background removal and scene generation are not enabled yet. The app is designed to call a secure backend; the Knockout API key must remain in server-side secrets and must never be embedded in the APK. The exact Knockout request/response contract must be verified before implementing the adapter.

## Build
Run `gradle assembleDebug` from this directory with Android SDK and JDK 17 installed.
