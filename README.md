# TegraGrid
Minimal launcher for the Galaxy Tab 10.1 (GT-P7510, Android 4.0).
Swipe right: app drawer. Swipe left: home. Hold an app: hide/unhide.
The home screen draws its own background and animates only for a few frames
(on resume, page change and each minute).

Build: `sh build.sh` -> `out/TegraGrid.apk`
Measure: `adb shell dumpsys meminfo com.miro.tegragrid`
