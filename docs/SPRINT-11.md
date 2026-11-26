# Sprint 11: Polish, export/delete, tests

**Project:** Fitness Tracker (Android Development, Fall 2026)
**Team:** MD Mehedi Hasan & Mohammed Mustafa Siddiq
**Wireframe screens covered:** S28 export/delete, splash, Help already present
**GitHub issue:** [#11 Sprint 11: Polish, testing & submission](https://github.com/MDMEHEDIHASA/Fitness-app-26/issues/11)
**Branch:** `sprint-7-11`
**Status:** Built locally. Not pushed until review.

---

## 1. Sprint goal

Export or delete account data, splash screen, unit tests, and docs so the rest of the project can be reviewed.

---

## 2. What we built

- Profile → Export / delete my data: JSON share sheet via `FileProvider`, or wipe known subcollections + the user document + Firebase Auth.
- Splash: `Theme.FitnessTracker.Splash` + `installSplashScreen()`.
- Unit tests: reminder next-trigger, calories, GPS filters/pace, personal records, goal progress.
- Docs: `docs/SPRINT-7.md` … `docs/SPRINT-11.md`, README status.

Account delete may ask the user to sign in again if Firebase requires recent login.

---

## 3. How to test

1. Profile → Export / delete my data → Export JSON. A share sheet should offer the file.
2. Delete everything (confirm) removes Firestore data and signs the user out.
3. Cold start shows the splash, then log-in or Home.
4. `./gradlew testDebugUnitTest assembleDebug` succeeds.
