# Clear Liquid Glass UI update

- Replaced the previous milky/opaque white glass gradient with a clear, smoke-tinted translucent glass surface across every component using `Modifier.liquidGlass`.
- Updated the shared app palette to a dark camera-friendly base with bright, readable foreground text.
- Updated tool-panel labels/icons and mode labels for consistent contrast on the transparent surfaces.
- Updated selected settings chips to use translucent blue-grey glass instead of pale opaque fills.
- Text weights remain medium/semibold (not extra-bold); shared typography already uses medium and semibold weights.
- Kept the lightweight gradient + rim implementation; no real-time backdrop blur or camera pipeline changes were introduced, protecting preview performance on Android 8–12 devices.
