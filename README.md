# GlassCast

Tinycast-inspired **Android Launcher + Keyboard (IME)** built in Kotlin & Jetpack Compose.

## What's in v0.1
- **Home Launcher (`LauncherActivity`)** — dark-glass translucent palette over your wallpaper with:
  - Fuzzy app search & instant launch
  - Built-in calculator (`125 * 1.23`, `(40 + 8) / 2`, etc.)
  - Shared clipboard history & expandable snippets (`;date`, `;now`, `;shrug`, `;pl`)
  - Quick web search fallback & one-tap keyboard/launcher setup
- **Polish/English Keyboard (`GlassCastImeService`)** — Compose IME sharing the same core engine:
  - Top Tinycast toolbar (`Cast`, `Clip`, `Snip`, `PL`)
  - Inline **Cast** command palette inside any app (calculate, paste clipboard, expand snippets, or jump to apps without leaving your keyboard)
  - Polish diacritics via long-press (`a c e l n o s z x` → `ą ć ę ł ń ó ś ż ź`) + toggleable quick `PL` row

## Build & Install
```bash
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```
