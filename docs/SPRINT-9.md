# Sprint 9: Health sensors

**Project:** Fitness Tracker (Android Development, Fall 2026)
**Team:** MD Mehedi Hasan & Mohammed Mustafa Siddiq
**Wireframe screens covered:** S5 Home steps/HR, S19 steps and resting HR, S4 Health Connect
**GitHub issue:** [#9 Sprint 9: Health sensors](https://github.com/MDMEHEDIHASA/Fitness-app-26/issues/9)
**Branch:** `sprint-7-11`
**Status:** Built locally. Not pushed until review.

---

## 1. Sprint goal

Replace Home `--` placeholders with phone step-counter and Health Connect data.

---

## 2. What we built

`HealthRepository` reads `TYPE_STEP_COUNTER` live, then overlays Health Connect steps, heart rate, and resting heart rate when those permissions are granted. Totals are merged into `users/{uid}/dailyStats/{yyyy-MM-dd}` so Progress charts can plot Steps and Resting HR.

Home and goal completion now pass today's steps into `GoalProgressCalculator`.

---

## 3. How to test

1. Onboarding (or Profile → Permissions) → allow Activity recognition and Health Connect.
2. Walk with the phone or use emulator virtual sensors. Home Steps should leave `--`.
3. Add Health Connect sample heart rate; Home Heart rate should show bpm.
4. Progress → metric Steps / Resting HR for the week.
