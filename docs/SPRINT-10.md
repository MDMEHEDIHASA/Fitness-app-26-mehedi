# Sprint 10: Wear OS (phone side)

**Project:** Fitness Tracker (Android Development, Fall 2026)
**Team:** MD Mehedi Hasan & Mohammed Mustafa Siddiq
**Wireframe screens covered:** S25–S27 Smartwatch, S5 watch chip, S7 HR-from-watch toggle
**GitHub issue:** [#10 Sprint 10: Wear OS smartwatch app](https://github.com/MDMEHEDIHASA/Fitness-app-26/issues/10)
**Branch:** `sprint-7-11`
**Status:** Built locally. Not pushed until review.

---

## 1. Sprint goal

Phone pairing screens and Data Layer commands so a Wear OS watch can start a workout and stream heart rate. A separate `:wear` module was **not** added in this pass so `assembleDebug` for the phone stays reliable; the phone UI and Data Layer client are ready for a watch APK that advertises capability `fitness_tracker_watch`.

---

## 2. What we built

| Area | Files |
|---|---|
| Data Layer | `WatchRepository.kt` (capability, messages `/workout/start|pause|stop`, `/watch/vibrate`, HR data items) |
| UI | `SmartwatchScreen.kt` — connected node, last HR, battery, Start on watch, Buzz watch, pairing steps |
| Home / drawer | Watch chip and drawer badge use live `WatchStatus.connected` |

Without a watch, every screen still works. Heart rate on Home prefers the watch, then Health Connect.

---

## 3. How to test

1. Drawer → Smartwatch. With no watch: "No watch connected" and disabled remote buttons.
2. Pair a Wear OS emulator (Device Manager → Wear OS) with the phone emulator.
3. Refresh pairing. If the watch app is installed and advertises `fitness_tracker_watch`, the chip turns on.
4. Start on watch / Buzz watch send Data Layer messages.
