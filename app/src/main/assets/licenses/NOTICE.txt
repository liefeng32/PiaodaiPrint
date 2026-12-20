# Notices

Piaodai Print (飘带打印)  
Copyright 2026 Piaodai Print contributors

This repository is an **independent, unofficial open-source project**. It is not
affiliated with, endorsed by, or sponsored by 福道科技, NMark, or the authors of any
reference Android application. "FD4022" and "NMark" are used only to describe hardware
and protocol compatibility. This repository contains no vendor APK, decompiled code,
proprietary fonts, or vendor artwork.

## Project license

The project source is licensed under the Apache License, Version 2.0. A copy is at
`LICENSE` and is also packaged inside the APK at `assets/licenses/APACHE-2.0.txt`.

## Third-party software

The Android application is built with AndroidX, Jetpack Compose, Kotlin and
kotlinx.coroutines, which are distributed under the Apache License, Version 2.0.
JUnit 4 and org.json are used only for JVM unit tests and are not part of the APK.
Their licenses are available from their respective upstream projects.

## Fonts

All bundled fonts are distributed under the SIL Open Font License, Version 1.1. The
fonts are bundled unmodified with their license texts under
`app/src/main/assets/fonts/`. See `FONT-LICENSES.md` for the font list and provenance.

## Printing protocol

The FD4022-compatible graphics protocol implementation in this repository was written
for interoperability. It is based on observed device behavior and on the behavior of
printer-control software available on the project device. The protocol is not claimed
to be an official specification. Use it at your own risk.
