# Sprint 8: Outdoor GPS tracking

**Project:** Fitness Tracker (Android Development, Fall 2026)
**Team:** MD Mehedi Hasan & Mohammed Mustafa Siddiq
**Wireframe screens covered:** S13–S16 outdoor ready / tracking / finish / summary
**GitHub issue:** [#8 Sprint 8: Outdoor GPS tracking](https://github.com/MDMEHEDIHASA/Fitness-app-26/issues/8)
**Branch:** `sprint-7-11`
**Status:** Built locally. Not pushed until review.

---

## 1. Sprint goal

Track outdoor runs, walks, and rides with a live route, distance, pace, and splits.

**Done when:** a simulated route draws live, pause/resume freeze and restart stats, and the workout saves with route and splits on history and detail.

---

## 2. What we built

| Area | Files |
|---|---|
| Model | `Workout.route`, `Workout.splits`, `RoutePoint`, `Split` |
| Session | `OutdoorSession.kt`, `GpsMath.kt` |
| Service | `LocationTrackingService.kt` (foreground, location type) |
| UI | `OutdoorWorkoutScreen.kt`, `OutdoorViewModel.kt`, `RouteMap.kt` |
| History | Outdoor rows show distance; detail shows map + splits |

`RouteMap` uses Google Maps Compose when `google_maps_key` in `strings.xml` is filled in. If the key is empty, it draws the same polyline on a Canvas so the phone still builds and demos.

---

## 3. How to test

1. Start → Outdoor run (or walk / cycle). Allow location.
2. Emulator: Extended controls → Location → Routes, play a GPX/KML path.
3. Confirm distance and pace move, Pause freezes them, Resume continues, Lock ignores Pause/Finish.
4. Finish & Save. Open Workouts → the new outdoor session. Detail should show the route and splits.
5. Optional: paste a Maps SDK for Android key into `google_maps_key` for a real map.
