# Changelog

## v1.1.0
- Fixed crash when selecting ColorNova as the default Home launcher (`SmartShelfView` child re-attachment & lifecycle guards)
- Redesigned UI with modern ColorOS 17 Liquid Glass multi-stop gradients, custom pill toggles, drawer drag handle pill, and visual RAM/Storage bars
- Converted ColorNova Settings into a clean horizontal pill tab-based layout (*Setup & OTA*, *ColorOS 17*, *Home & Dock*, *Drawer & Folders*, *Look & Badges*, *Gestures & RAM*, *Backup*)
- Added in-app OTA Updater (checks GitHub Releases `update.json`, downloads APK with live progress, and installs via `FileProvider`)
- Added ColorNova Recents & RAM Overview with toggleable Free & Used RAM breakdown bar, background RAM cleanup, recent apps, and System Recents shortcut
