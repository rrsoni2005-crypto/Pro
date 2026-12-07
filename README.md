# PRO-CUT STUDIO

**Create. Edit. Perfect.**

PRO-CUT STUDIO is a native Android manual multi-track video editing application built with **Kotlin**, **Jetpack Compose (Material 3)**, **Jetpack Media3 (ExoPlayer / CompositionPlayer / Transformer / Effects)**, **OpenGL ES 2.0**, **Room**, **DataStore**, and **WorkManager**.

## Architecture

- **Domain (`com.example.domain`)**: Immutable `Project`, `TimelineTrack`, `TimelineClip`, `ColorAdjustments`, `TransitionSpec`, `TextProperties`, `Keyframe` models; `TimelineEngine` (trim, split, move with magnetic snap, speed retiming, ripple delete, track lock/hide/mute); `KeyframeEvaluator` (linear & smoothstep easing); and `HistoryManager` (multi-step undo/redo).
- **Data (`com.example.data`)**: Room database (`ProCutDatabase`, `ProjectDao`, `ProjectEntity`) with `kotlinx.serialization` project persistence, autosave recovery drafts, project duplication/rename/JSON backup, and Jetpack DataStore preferences (`AppSettingsRepository`).
- **Media (`com.example.media`)**:
  - `MediaInspector`: SAF + Photo Picker inspection (`MediaMetadataRetriever`, `MediaExtractor`, `BitmapFactory`) without copying large source files and preserving URI permissions.
  - `ThumbnailCacheManager`: Bounded `LruCache` + disk frame cache using `getScaledFrameAtTime` so 4K clips never load into heap.
  - `WaveformExtractor`: `MediaExtractor` + `MediaCodec` PCM peak sampler for real audio waveforms.
  - `DeviceCapabilitiesDetector`: Probes `MediaCodecList` for H.264/H.265, 1440p, 4K, and 60 FPS encoder limits plus `StatFs` free storage.
- **Engine (`com.example.engine`)**:
  - `ColorGradingAndTransitionGlEffect` & `TransitionMatrixEffect`: Real OpenGL ES fragment shaders & matrix transformations for 11 manual color adjustments, 8 filter presets, and 10 transitions rendered in both live preview and exported MP4.
  - `TimedOverlayCompositor`: Renders animated text layers (`Fade`, `Slide`, `Zoom`, `Typewriter`, `Pop Up`) and keyframed image/watermark overlays into Media3 `OverlayEffect`.
  - `VolumeAndFadeAudioProcessor`: Custom PCM audio processor applying track mute, clip volume, fade-in/fade-out, keyframed volume, and soft-tanh anti-clipping limiter.
  - `CompositionBuilder`, `VideoPreviewController`, `VideoExportEngine`, and `ExportForegroundWorker`.
- **UI (`com.example.ui`)**: All 12 Material 3 dark studio screens including Home, New Project, Media Picker, Multi-Track Video Editor, Text Editor, Audio Mixer, Filters, Transitions, Export Settings, Export Progress, Project Settings, and App Settings.

## Building & Testing

```bash
# Run unit and Robolectric integration tests
gradle :app:testDebugUnitTest

# Build Debug APK
gradle :app:assembleDebug

# Build Release APK / AAB (with release signing env vars configured)
gradle :app:assembleRelease
gradle :app:bundleRelease
```

## Platform Notes

- Uses Android Photo Picker (`PickMultipleVisualMedia`) and Storage Access Framework (`OpenMultipleDocuments`) with zero broad storage permission declarations (`READ_EXTERNAL_STORAGE` / `READ_MEDIA_*` are not requested).
- 1440p, 4K, 60 FPS, and H.265/HEVC export options are dynamically gated based on the host device's `MediaCodecList` encoder capabilities.
- Exported MP4 files are completely watermark-free and can be saved directly to `Movies/ProCutStudio` via `MediaStore` or shared via `FileProvider`.
