package com.unh.fitnesstracker

import android.app.Application
import android.content.Context
import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.unh.fitnesstracker.data.progress.GoalCompletionTracker
import com.unh.fitnesstracker.data.repository.AuthRepository
import com.unh.fitnesstracker.data.repository.ExerciseRepository
import com.unh.fitnesstracker.data.repository.ExportRepository
import com.unh.fitnesstracker.data.repository.GoalRepository
import com.unh.fitnesstracker.data.repository.HealthRepository
import com.unh.fitnesstracker.data.repository.ProgressRepository
import com.unh.fitnesstracker.data.repository.ReminderRepository
import com.unh.fitnesstracker.data.repository.TemplateRepository
import com.unh.fitnesstracker.data.repository.UserRepository
import com.unh.fitnesstracker.data.repository.WatchRepository
import com.unh.fitnesstracker.data.repository.WorkoutRepository
import com.unh.fitnesstracker.data.session.ActiveWorkoutSession
import com.unh.fitnesstracker.data.session.OutdoorSession
import com.unh.fitnesstracker.ui.notify.AppNotifier
import com.unh.fitnesstracker.ui.notify.GoalNotifier
import com.unh.fitnesstracker.ui.notify.ReminderScheduler
import com.unh.fitnesstracker.ui.notify.SessionStore
import com.unh.fitnesstracker.ui.notify.SmartAlertWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class FitnessApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        SmartAlertWorker.enqueue(this)
        container.watchRepository.start()
        container.authRepository.currentUser?.uid?.let { uid ->
            SessionStore.saveUid(this, uid)
            container.healthRepository.start(uid)
        }
    }
}

/** Creates each repository once and shares it with every screen. */
class AppContainer(context: Context) {

    private val appContext = context.applicationContext

    /** Lives as long as the app, for writes that must finish even if the screen closes. */
    val appScope = CoroutineScope(SupervisorJob())

    private val firestore by lazy { FirebaseFirestore.getInstance() }

    val authRepository by lazy { AuthRepository(FirebaseAuth.getInstance()) }
    val userRepository by lazy { UserRepository(firestore) }
    val workoutRepository by lazy { WorkoutRepository(firestore) }
    val exerciseRepository by lazy { ExerciseRepository(firestore) }
    val templateRepository by lazy { TemplateRepository(firestore) }
    val progressRepository by lazy { ProgressRepository(firestore) }
    val goalRepository by lazy { GoalRepository(firestore) }
    val reminderRepository by lazy { ReminderRepository(firestore) }
    val healthRepository by lazy { HealthRepository(appContext, firestore, appScope) }
    val watchRepository by lazy { WatchRepository(appContext) }
    val exportRepository by lazy { ExportRepository(firestore, userRepository) }

    val appNotifier by lazy { AppNotifier(appContext) }
    val reminderScheduler by lazy { ReminderScheduler(appContext) }
    val goalNotifier by lazy { GoalNotifier(appContext) }
    val goalCompletionTracker by lazy { GoalCompletionTracker(goalRepository, goalNotifier) }

    /** The strength workout in progress, shared by S9–S12 and Home. */
    val workoutSession = ActiveWorkoutSession(appContext, CoroutineScope(SupervisorJob() + Dispatchers.Default))
    val outdoorSession = OutdoorSession(CoroutineScope(SupervisorJob() + Dispatchers.Default))

    /** Set by a reminder "Start now" action so Home can open the matching template. */
    val pendingStartTemplateId = MutableStateFlow("")

    fun onSignedIn(uid: String) {
        SessionStore.saveUid(appContext, uid)
        healthRepository.start(uid)
        watchRepository.refresh()
        appScope.launch {
            runCatching {
                reminderScheduler.scheduleAll(reminderRepository.allReminders(uid))
            }
        }
    }

    fun onSignedOut() {
        SessionStore.saveUid(appContext, null)
        healthRepository.stop()
        pendingStartTemplateId.value = ""
        outdoorSession.discard()
        workoutSession.discard()
        workoutSession.clearLastSaved()
    }

    fun markOnboardingComplete(uid: String) {
        appScope.launch {
            runCatching { userRepository.setOnboardingComplete(uid) }
                .onFailure { Log.w("AppContainer", "Could not save onboarding flag", it) }
        }
    }
}
