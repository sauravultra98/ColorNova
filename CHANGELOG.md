# Changelog

## v1.1.2
- Fixed ColorOS 17 double-`HOME` intent stutter (`280ms` debounce on `onNewIntent HOME`) and `ViewPager2` state restore crash (`isSaveEnabled = false`)
- Eliminated swipe/selection choppiness: moved `WallpaperManager.setWallpaperOffsets` Binder IPC off the UI thread with delta throttling and added dirty-cached App Drawer loading so swipe-up opens with zero frame drops
- Added real wallpaper behind-blur (`FLAG_BLUR_BEHIND` + quantized `blurBehindRadius` on Android 12–17) behind overlays and App Drawer
- Replaced plain `AlertDialog` long-press menus with ColorOS 17-style theme-tinted rounded frosted `ContextPopupOverlay` featuring shortcut icons, hairline dividers, red `Uninstall`, and highlighted icon preview
- Redesigned App Drawer to ColorOS 17 blurred style: centered `All | Categories` pill switcher + `⋮` menu, transparent suggested strip with divider, 5-column grid, interactive `A–Z` scroller, and bottom frosted `Search` pill + Settings button
- Added 4 built-in Liquid Glass desktop widgets (*Flux Clock & Date*, *Live RAM & Storage Monitor*, *Search & Battery Pill*, *Quick Note*) in both the `+ Widget` picker and default Home Page 0
- Upgraded Status Bar Background controls with **Tint Style** (*Smooth Fade Gradient*, *Uniform Translucent Bar*, *Frosted Glass Strip*), **Wallpaper Accent** preset, and **Transparency / Intensity** slider
- Published direct `.apk` + `update.json` on GitHub Releases (no `.zip` workflow artifact)

## v1.1.1
- Fixed App Drawer scrolling bug (tracked top pull-to-close cleanly via `OnItemTouchListener` + fixed-size `RecyclerView` + interactive drag A–Z scroller)
- Fixed choppy app open/close & drawer blur lag with hardware-layered `SpringPhysicsEngine`, `postOnAnimation` return springs, quantized/cached `RenderEffect` blur, async `Palette` badge colors, and eliminating redundant desktop rebuilds on notifications
- Added **Overlap Stack Cards** style to Recents alongside Free & Used RAM breakdown and Clean RAM button
- Moved Settings category pill tabs to the bottom for one-handed ColorOS ergonomics and added **Theme Style** (*ColorOS Liquid Glass*, *Material You*, *Frosted Blur Glass*, *Pure Minimal*), **Material Dynamic Accent**, **Glass Borders**, **Glass Opacity**, and **Status Bar Blue Background & Intensity** controls
- Upgraded long-press icon & folder menus: rename, delete/uninstall, add to folder, and a searchable 4-column **Visual Icon Pack Grid Picker** for both apps and Nova-style custom folder icons
- Added persistent `CrashLogManager` with View, Share, Export `.txt`, and Clear controls in *Setup & OTA*
