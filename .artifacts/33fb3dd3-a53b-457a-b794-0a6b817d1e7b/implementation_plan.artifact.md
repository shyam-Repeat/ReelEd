# Improve Media Detection with Audio Heuristics

Detect apps like Instagram and TikTok that bypass `MediaSession` by using `AudioPlaybackConfiguration` and UID-to-package mapping.

## User Review Required

> [!IMPORTANT]
> This change relies on `AudioManager.getActivePlaybackConfigurations()`, which is available from API 26+. Since the project targets modern Android, this is compatible.

## Proposed Changes

### Media Detection Layer

#### [MODIFY] [MediaSessionAppDetector.kt](file:///C:/Users/ELCOT/StudioProjects/ReelEd/app/src/main/java/com/reeled/quizoverlay/trigger/MediaSessionAppDetector.kt)
- Add `AudioManager` and `PackageManager` dependencies.
- Update `getSnapshot` to include `audioPlaybackPackages` by querying `getActivePlaybackConfigurations()`.
- Implement `getPackagesFromAudioConfigs()` to map client UIDs to package names.
- Update `selectBestSessionPackage` to prioritize `MediaSession` (if available) and fall back to `AudioPlaybackConfiguration` if a target app is producing sound.

#### [MODIFY] [VideoPlaybackDetector.kt](file:///C:/Users/ELCOT/StudioProjects/ReelEd/app/src/main/java/com/reeled/quizoverlay/trigger/VideoPlaybackDetector.kt)
- Update `getInterruptScore` to leverage the enhanced `Snapshot` from `MediaSessionAppDetector`.
- Ensure it handles the case where an app is in the foreground AND producing audio, even without a media session.

## Verification Plan

### Manual Verification
1. **YouTube Test:** Verify that `MediaSession` is still the primary detection method (provides full state).
2. **Instagram Reels Test:** Verify that ReelEd now detects Instagram as "Playing" when a Reel starts, even though it lacks a `MediaSession`.
3. **Mute Test:** Verify behavior when a video is playing but muted (Instagram often stops the Audio Output when muted).
