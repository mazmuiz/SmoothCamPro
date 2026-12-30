# GEOCAM — Obsidian Silver UI + Live Object Scan

## UI redesign
- Replaced the blue/rainbow UI palette with Obsidian Silver: graphite surfaces, neutral silver rims, warm-neutral white text, and restrained status green.
- Reworked the quick ToolPanel into one compact horizontal swipe row. Tool tiles use spring scale feedback when pressed/active and a short 7–8 dp vertical footprint.
- Changed the camera settings panel from a tall horizontal two-row carousel to a 76%-height vertical two-column scroll grid. Section headings span both columns; cards fill their cells instead of being clipped horizontally.
- Reduced bottom camera control padding and panel radius to expose more of the live preview.
- Updated splash screen and device scan screen to the same dark neutral visual system.

## Live object scan
- Reused the project's existing on-device ML Kit streaming ObjectDetector in `SubjectTracker`; no new heavyweight model was added.
- Renamed the quick control to `SCAN OBJEK`. When enabled, ImageAnalysis runs at 640x480 with KEEP_ONLY_LATEST and tracks a selected object for autofocus.
- Exposes the first ML Kit classification label (or `Objek terdeteksi`) to a compact live pill at the top of the camera preview.
- The feature remains opt-in because continuous ML inference consumes CPU and battery on the 4 GB OPPO target.
- ML Kit classification labels are broad categories and are not guaranteed to identify every object or read text. No OCR is claimed.

## Preserved behavior
- Existing capture modes, settings callbacks, photo AI processing, LUT import/selection, CameraX capture and recording, focus, gallery, and preset actions are retained.
- This is a UI and scan presentation update; it does not replace the Hybrid iPhone + Xiaomi Leica photo/video processing profile.

## Validation
- Source ZIP extracted and updated; Kotlin source and resource files retained.
- ZIP integrity checked after packaging.
- Android Gradle compilation and on-device runtime tests remain required; this environment has no Gradle wrapper or installed Gradle/Android SDK.
