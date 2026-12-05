# Changelog

## v1.1.1
- Fixed App Drawer scrolling bug (tracked top pull-to-close cleanly via `OnItemTouchListener` + fixed-size `RecyclerView` + interactive drag A–Z scroller)
- Fixed choppy app open/close & drawer blur lag with hardware-layered `SpringPhysicsEngine`, `postOnAnimation` return springs, quantized/cached `RenderEffect` blur, async `Palette` badge colors, and eliminating redundant desktop rebuilds on notifications
- Added **Overlap Stack Cards** style to Recents alongside Free & Used RAM breakdown and Clean RAM button
- Moved Settings category pill tabs to the bottom for one-handed ColorOS ergonomics and added **Theme Style** (*ColorOS Liquid Glass*, *Material You*, *Frosted Blur Glass*, *Pure Minimal*), **Material Dynamic Accent**, **Glass Borders**, **Glass Opacity**, and **Status Bar Blue Background & Intensity** controls
- Upgraded long-press icon & folder menus: rename, delete/uninstall, add to folder, and a searchable 4-column **Visual Icon Pack Grid Picker** for both apps and Nova-style custom folder icons
- Added persistent `CrashLogManager` with View, Share, Export `.txt`, and Clear controls in *Setup & OTA*
