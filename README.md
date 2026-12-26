# TegraGrid
Minimal launcher for the Galaxy Tab 10.1 (GT-P7510, Android 4.0).
Swipe right: app drawer. Swipe left: home. Hold an app: hide/unhide.
Home shows assets/wall.png with no timers or receivers; a short glitch plays on resume and page change.

Build: `sh build.sh` -> `out/TegraGrid.apk`
Measure: `adb shell dumpsys meminfo com.miro.tegragrid`
