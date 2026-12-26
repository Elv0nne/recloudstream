# Product Definition — CloudStream (recloudstream)

## Overview

CloudStream (`recloudstream`) is a free, open-source, ad-free, extension-based multimedia streaming and tracking client for Android phones, Android TV / Google TV (including high-refresh QD-Mini LED TVs such as TCL 65C7K), and cross-platform Compose Multiplatform desktop targets (`CloudStream 4`).

By default, CloudStream ships with no media sources; users install external `.cs3` DEX plugins/extensions compiled against the stable `:library` API surface.

## Target Users & Platforms

- **Android Phone & Tablet users** (Material 3 / XML Views gradually migrating to Compose Multiplatform MVI).
- **Android TV & Google TV users** (D-pad navigation, 10-foot UI, hardware-decoded 4K HDR/Dolby Vision/Atmos playback, RAM-constrained 2–3 GB TV SoCs such as MediaTek Pentonic 700 / MT9653).
- **Extension developers** relying on binary-compatible `:library` APIs (`checkKotlinAbi` / `classes.jar`).

## Core Product Goals

1. **Responsive, jank-free UI** on both touch devices and resource-constrained Android TV hardware.
2. **Smooth, resilient online & offline media playback** via Media3/ExoPlayer, Cronet/OkHttp, NextLib FFmpeg, and Libass subtitles.
3. **Strict backwards compatibility** for external `.cs3` extensions (no breaking ABI changes, no R8 stripping of plugin-callable APIs).
4. **Compact APK footprint** via per-ABI splits (`arm64-v8a`, `armeabi-v7a`, `x86_64`, plus `universal`) and optimized media assets.
