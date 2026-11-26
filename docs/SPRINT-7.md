# Sprint 7: Reminders & notifications

**Project:** Fitness Tracker (Android Development, Fall 2026)
**Team:** MD Mehedi Hasan & Mohammed Mustafa Siddiq
**Wireframe screens covered:** S8 reminder notification, S23 Reminders list, S24 new reminder
**GitHub issue:** [#7 Sprint 7: Reminders & notifications](https://github.com/MDMEHEDIHASA/Fitness-app-26/issues/7)
**Branch:** `sprint-7-11`
**Status:** Built locally. Not pushed until review.

---

## 1. Sprint goal

Scheduled workout reminders with Start now / Snooze, plus smart alerts.

**Done when:** a reminder set two minutes ahead fires, Start now opens a strength workout (with the template if one was picked), Snooze waits 15 minutes, and reminders survive a reboot.

---

## 2. What we built

| Area | Files |
|---|---|
| Model | `Reminder.kt` (`Reminder`, `SmartAlerts`) |
| Data | `ReminderRepository.kt` (`users/{uid}/reminders`, `users/{uid}/settings/smartAlerts`) |
| Alarms | `ReminderScheduler.kt`, `ReminderReceiver.kt`, `BootReceiver.kt` |
| Notify | `AppNotifier.kt` (channels: goals, reminders, smart, workout) |
| Jobs | `SmartAlertWorker.kt` (6-hour WorkManager: 6pm step nudge, 5pm inactivity, Sunday summary) |
| UI | `RemindersScreen.kt`, `ReminderDialogs.kt`, `RemindersViewModel.kt` |
| Home | Today's plan card uses the next enabled reminder for today |

Exact alarms use `SCHEDULE_EXACT_ALARM`. If the system refuses exact alarms, the scheduler falls back to inexact `setAndAllowWhileIdle`.

---

## 3. How to test

1. Allow notifications (and exact alarms if Android asks).
2. Reminders → FAB → set time two minutes ahead, all days, Test in 2 minutes also works.
3. When it fires, tap **Start now** — a strength workout opens. **Snooze 15m** should notify again later.
4. Reboot the emulator; the next reminder should still be scheduled.
5. With no workout today after 5pm, the inactivity smart alert can appear (worker runs about every 6 hours; force-run from App Inspection if needed).
