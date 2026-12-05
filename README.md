# ColorNova Launcher

A custom Android Home Launcher built for **ColorOS 17** (`minSdk 26` / `targetSdk 35`) that merges **ColorOS 17 Luminous/Liquid Glass animations & signature features** with **Nova Launcher's deep power-user customization**.

---

## Download & Install
- **Direct APK (No `.zip`):** Download `ColorNovaLauncher-v1.1.2.apk` from **[Releases → Latest](../../releases/latest)** and tap to install, or update directly inside **ColorNova Settings → Setup & OTA**.

---

## UI Previews

| Home & Glass Widgets | Frosted Context Popup | Blurred App Drawer | Recents RAM & Settings |
| :---: | :---: | :---: | :---: |
| ![Home & Widgets UI Preview](docs/screenshots/home-desktop.svg) | ![Context Popup UI Preview](docs/screenshots/context-popup.svg) | ![Blurred App Drawer UI Preview](docs/screenshots/app-drawer.svg) | ![Recents & Settings UI Preview](docs/screenshots/recents-settings.svg) |

---

## ColorOS 17 Features & Physics Animations
- **Parallel Interruptible Spring Engine (`SpringPhysicsEngine`):** Physics-based damped springs (`DynamicAnimation`) for app launches, interruptible swipe-up app drawer drag with velocity handoff, folder morphs, and home edit mode zoom.
- **Luminous RenderEffect Blur (`BlurHelper`):** Hardware-accelerated Android 12–17 `RenderEffect` backdrop blur and translucent Liquid Glass surfaces across the Dock, Search Bar, App Drawer, Folders, and Fluid Cloud.
- **ColorOS Large Folders (`2×2` & `3×3`):** Expandable home screen folders where primary icons launch directly on single tap without opening a modal, plus a mini-cluster button to expand the full blurred folder.
- **Fluid Cloud Live Pill (`FluidCloudView`):** Dynamic top capsule displaying live media playback, ongoing notifications, or charging/battery status; expands smoothly on tap with quick actions.
- **Smart Shelf (`-1` Page):** Swipe right from the first home screen for a Flux clock, suggested apps, live RAM/storage telemetry, and persistent Quick Notes.
- **Edge Icon Pull-Down (`IconPullDownOverlay`):** Swipe down along the lower outer edges (or trigger via gesture) to fan home icons into the lower thumb zone for one-handed launching.
- **ColorOS Pebble Adaptive Icon Shaping:** Superellipse (`n=3.4`) ColorOS Pebble, Squircle, Circle, Rounded Square, Teardrop, or System shapes.

## Nova Launcher Power-User Features
- **Custom Grid & Desktop:** Configurable rows (`4–12`), columns (`3–10`), padding, icon scale (`70%–140%`), multi-page management, default home page selection, wallpaper scroll (`On` / `Off` / `Reverse`), and **8 scroll transitions** (*ColorOS Spring*, *Simple*, *Card Stack*, *Cube Out*, *Cube In*, *Accordion*, *Wipe*, *Zoom Fade*).
- **Multi-Page Dock & Persistent Search Bar:** `1–5` dock pages, `3–8` icons per page, `ColorOS Liquid Pill` / `Full Glass` / `Card` / `Transparent` styles, and search bar placement (`Above Dock`, `Below Dock`, `Top of Desktop`, `Hidden`).
- **Custom Icon Packs & Per-App Editing:** Loads ADW/Nova/Apex icon packs (`appfilter.xml`), supports per-app custom labels, custom icon drawables, and **Swipe-Up Actions on individual icons & folders**.
- **App Drawer Customization:** `Vertical Grid`, `Horizontal Paged`, and `List View` layouts; custom user-created drawer tabs; hidden apps manager; suggested apps row; top/bottom search bar; A–Z fast scroller; adjustable background opacity.
- **Sesame-Style Universal Search:** Fuzzy + initials app matching, `LauncherApps` dynamic shortcuts, inline math calculator (`25*14+8`), quick launcher actions, and web search fallback.
- **Gestures & Inputs:** Configurable Double Tap, Swipe Up/Down, Two-Finger Swipe Up/Down, Pinch In/Out, and Home Button actions mapped to App Drawer, Universal Search, Notifications, Quick Settings, Lock Screen, Recents, Icon Pull-Down, Smart Shelf, Edit Mode, or any installed app.
- **Dynamic Notification Badges:** Real-time counts via `NotificationListenerService` with vibrant badge color extracted from each app's icon via `Palette`.
- **Backup & Restore:** Export and import the complete launcher layout, folders, dock, tabs, and settings as a `.json` file.
- **AppWidgets & Built-in Glass Widgets:** Full `AppWidgetHost` support (`W-/W+/H-/H+` span resizing) plus 4 built-in Liquid Glass widgets (*Flux Clock & Date*, *Live RAM & Storage Monitor*, *Search & Battery Pill*, *Quick Note*).
- **Status Bar Tint & Frosted Context Popups:** Theme-matched rounded frosted long-press popups (`ContextPopupOverlay`), ColorOS 17 blurred wallpaper App Drawer (`All | Categories` pill, bottom search capsule), and Status Bar Tint styles (*Smooth Fade Gradient*, *Uniform Translucent Bar*, *Frosted Glass Strip*) with **Wallpaper Accent** and transparency controls.

---

## ColorOS 17 Non-Root Platform Notes
- **System Home Gesture Morphing:** On non-rooted ColorOS 17, the system navigation gesture bar's app-to-icon recents animation is bound to the stock system launcher (`Quickstep`). ColorNova provides full spring physics and clip-reveal launch/return animations inside the launcher, while optional **Accessibility Service** (`ColorNova Gesture Actions`) enables Lock Screen, Notifications, Quick Settings, and Recents from gestures without root.
- **Notification Badges & Fluid Cloud:** Grant **Notification Access** in *ColorNova Settings → Setup & OTA* to enable live notification counts and Fluid Cloud alerts.

---

## Building
Built automatically via GitHub Actions (`.github/workflows/build.yml`), publishing direct signed `.apk` releases and `update.json` for in-app OTA:
```bash
gradle assembleRelease --no-daemon
```
