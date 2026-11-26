package com.unh.fitnesstracker.ui.main

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.unh.fitnesstracker.AppContainer
import com.unh.fitnesstracker.data.model.UnitSystem
import com.unh.fitnesstracker.data.model.WorkoutType
import com.unh.fitnesstracker.ui.components.LogOutDialog
import com.unh.fitnesstracker.ui.goals.GoalsScreen
import com.unh.fitnesstracker.ui.goals.GoalsViewModel
import com.unh.fitnesstracker.ui.home.HomeScreen
import com.unh.fitnesstracker.ui.home.HomeViewModel
import com.unh.fitnesstracker.ui.navigation.OutdoorType
import com.unh.fitnesstracker.ui.navigation.Routes
import com.unh.fitnesstracker.ui.outdoor.OutdoorViewModel
import com.unh.fitnesstracker.ui.outdoor.OutdoorWorkoutScreen
import com.unh.fitnesstracker.ui.profile.ProfileScreen
import com.unh.fitnesstracker.ui.profile.ProfileViewModel
import com.unh.fitnesstracker.ui.reminders.RemindersScreen
import com.unh.fitnesstracker.ui.reminders.RemindersViewModel
import com.unh.fitnesstracker.ui.progress.ProgressScreen
import com.unh.fitnesstracker.ui.progress.ProgressViewModel
import com.unh.fitnesstracker.ui.progress.RecordsScreen
import com.unh.fitnesstracker.ui.watch.SmartwatchScreen
import com.unh.fitnesstracker.ui.watch.SmartwatchViewModel
import com.unh.fitnesstracker.ui.workout.ActiveWorkoutScreen
import com.unh.fitnesstracker.ui.workout.ActiveWorkoutViewModel
import com.unh.fitnesstracker.ui.workout.AddExerciseScreen
import com.unh.fitnesstracker.ui.workout.AddExerciseViewModel
import com.unh.fitnesstracker.ui.workout.StartWorkoutSheet
import com.unh.fitnesstracker.ui.workout.StartWorkoutViewModel
import com.unh.fitnesstracker.ui.workout.WorkoutDetailScreen
import com.unh.fitnesstracker.ui.workout.WorkoutDetailViewModel
import com.unh.fitnesstracker.ui.workout.WorkoutSummaryScreen
import com.unh.fitnesstracker.ui.workout.WorkoutsScreen
import com.unh.fitnesstracker.ui.workout.WorkoutsViewModel
import kotlinx.coroutines.launch

/**
 * The logged-in part of the app: drawer (S6), bottom tabs, start-workout sheet (S7) and
 * log-out dialog (S29) around an inner NavHost holding every main screen.
 */
@Composable
fun MainScreen(container: AppContainer, onLoggedOut: () -> Unit) {
    val context = LocalContext.current
    val uid = container.authRepository.currentUser?.uid
    if (uid == null) {
        LaunchedEffect(Unit) { onLoggedOut() }
        return
    }

    LaunchedEffect(uid) {
        container.onSignedIn(uid)
        val user = container.authRepository.currentUser ?: return@LaunchedEffect
        runCatching {
            container.userRepository.ensureProfile(
                uid = uid,
                fullName = user.displayName.orEmpty(),
                email = user.email.orEmpty(),
            )
        }
    }

    val profileViewModel: ProfileViewModel = viewModel {
        ProfileViewModel(
            uid,
            container.userRepository,
            container.authRepository,
            container.progressRepository,
            container.workoutRepository,
            container.exportRepository,
        )
    }
    val profile by profileViewModel.profile.collectAsStateWithLifecycle()
    val startWorkoutViewModel: StartWorkoutViewModel = viewModel {
        StartWorkoutViewModel(uid, container.templateRepository, container.workoutSession)
    }
    val templates by startWorkoutViewModel.templates.collectAsStateWithLifecycle()
    val activeWorkout by startWorkoutViewModel.activeWorkout.collectAsStateWithLifecycle()
    val units = profile?.unitSystem ?: UnitSystem.METRIC

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val onTab = currentRoute in bottomTabRoutes

    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    var showStartSheet by rememberSaveable { mutableStateOf(false) }
    var showLogOutDialog by rememberSaveable { mutableStateOf(false) }

    val watchStatus by container.watchRepository.status.collectAsStateWithLifecycle()
    val watchConnected = watchStatus.connected
    val pendingTemplateId by container.pendingStartTemplateId.collectAsStateWithLifecycle()

    val openDrawer: () -> Unit = { scope.launch { drawerState.open() } }
    val goBack: () -> Unit = { navController.popBackStack() }
    val openStartSheet: () -> Unit = { showStartSheet = true }
    val openStrengthWorkout: () -> Unit = { navController.navigate(Routes.STRENGTH_WORKOUT) { launchSingleTop = true } }
    val openOutdoorResume: () -> Unit = {
        val type = when (container.outdoorSession.state.value?.type) {
            WorkoutType.WALK -> OutdoorType.WALK
            WorkoutType.CYCLE -> OutdoorType.CYCLE
            else -> OutdoorType.RUN
        }
        navController.navigate(Routes.outdoorWorkout(type)) { launchSingleTop = true }
    }

    LaunchedEffect(pendingTemplateId, templates) {
        val id = pendingTemplateId
        if (id.isEmpty()) return@LaunchedEffect
        val template = templates.firstOrNull { it.id == id }
        container.pendingStartTemplateId.value = ""
        startWorkoutViewModel.startStrength(profile, template)
        openStrengthWorkout()
    }

    BackHandler(enabled = drawerState.isOpen) { scope.launch { drawerState.close() } }

    ModalNavigationDrawer(
        drawerState = drawerState,
        // Swipe-to-open only on the tab screens, so it doesn't fight with ← screens.
        gesturesEnabled = onTab || drawerState.isOpen,
        drawerContent = {
            AppDrawer(
                profile = profile,
                currentRoute = currentRoute,
                watchConnected = watchConnected,
                onItemClick = { route ->
                    scope.launch { drawerState.close() }
                    navController.navigateFromAnywhere(route)
                },
                onLogOutClick = {
                    scope.launch { drawerState.close() }
                    showLogOutDialog = true
                },
            )
        },
    ) {
        Scaffold(
            bottomBar = {
                if (onTab) BottomBar(currentRoute) { navController.navigateToTab(it) }
            },
            contentWindowInsets = WindowInsets(0),
        ) { padding ->
            NavHost(
                navController = navController,
                startDestination = Routes.HOME,
                modifier = Modifier
                    .padding(padding)
                    .then(if (onTab) Modifier else Modifier.navigationBarsPadding()),
            ) {
                composable(Routes.HOME) {
                    val vm: HomeViewModel = viewModel {
                        HomeViewModel(
                            uid,
                            container.userRepository,
                            container.workoutRepository,
                            container.goalRepository,
                            container.reminderRepository,
                            container.healthRepository,
                            container.watchRepository,
                            container.workoutSession,
                            container.outdoorSession,
                            container.goalCompletionTracker,
                        )
                    }
                    HomeScreen(
                        viewModel = vm,
                        onMenuClick = openDrawer,
                        onAvatarClick = { navController.navigateToTab(Routes.PROFILE) },
                        onWatchClick = { navController.navigate(Routes.SMARTWATCH) },
                        onMetricClick = { navController.navigateToTab(Routes.PROGRESS) },
                        onGoalsClick = { navController.navigate(Routes.GOALS) },
                        onRemindersClick = { navController.navigate(Routes.REMINDERS) },
                        onStartWorkout = openStartSheet,
                        onResumeWorkout = {
                            if (container.outdoorSession.isActive) openOutdoorResume() else openStrengthWorkout()
                        },
                    )
                }
                composable(Routes.WORKOUTS) {
                    val vm: WorkoutsViewModel = viewModel {
                        WorkoutsViewModel(uid, container.userRepository, container.workoutRepository)
                    }
                    WorkoutsScreen(
                        viewModel = vm,
                        onMenuClick = openDrawer,
                        onStartWorkout = openStartSheet,
                        onOpenWorkout = { navController.navigate(Routes.workoutDetail(it)) },
                    )
                }
                composable(Routes.PROGRESS) {
                    val vm: ProgressViewModel = viewModel {
                        ProgressViewModel(
                            uid,
                            container.userRepository,
                            container.workoutRepository,
                            container.progressRepository,
                            container.goalRepository,
                            container.healthRepository,
                        )
                    }
                    ProgressScreen(
                        viewModel = vm,
                        onMenuClick = openDrawer,
                        onOpenRecords = { navController.navigate(Routes.RECORDS) },
                    )
                }
                composable(Routes.RECORDS) {
                    val vm: ProgressViewModel = viewModel {
                        ProgressViewModel(
                            uid,
                            container.userRepository,
                            container.workoutRepository,
                            container.progressRepository,
                            container.goalRepository,
                            container.healthRepository,
                        )
                    }
                    RecordsScreen(viewModel = vm, onBack = goBack)
                }
                composable(Routes.PROFILE) {
                    ProfileScreen(
                        viewModel = profileViewModel,
                        onMenuClick = openDrawer,
                        onNavigate = { navController.navigate(it) },
                        onLogOutClick = { showLogOutDialog = true },
                    )
                }
                composable(Routes.GOALS) {
                    val vm: GoalsViewModel = viewModel {
                        GoalsViewModel(
                            uid,
                            container.userRepository,
                            container.workoutRepository,
                            container.progressRepository,
                            container.goalRepository,
                            container.goalCompletionTracker,
                        )
                    }
                    GoalsScreen(viewModel = vm, onBack = goBack)
                }
                composable(Routes.REMINDERS) {
                    val vm: RemindersViewModel = viewModel {
                        RemindersViewModel(
                            uid,
                            container.reminderRepository,
                            container.templateRepository,
                            container.reminderScheduler,
                            context.applicationContext,
                        )
                    }
                    RemindersScreen(viewModel = vm, onBack = goBack)
                }
                composable(Routes.SMARTWATCH) {
                    val vm: SmartwatchViewModel = viewModel {
                        SmartwatchViewModel(container.watchRepository)
                    }
                    SmartwatchScreen(viewModel = vm, onBack = goBack)
                }
                composable(Routes.HELP) {
                    HelpScreen(onBack = goBack)
                }
                composable(Routes.STRENGTH_WORKOUT) {
                    val vm: ActiveWorkoutViewModel = viewModel {
                        ActiveWorkoutViewModel(
                            uid,
                            container.workoutSession,
                            container.workoutRepository,
                            container.templateRepository,
                            container.progressRepository,
                        )
                    }
                    ActiveWorkoutScreen(
                        viewModel = vm,
                        onAddExercise = { navController.navigate(Routes.ADD_EXERCISE) { launchSingleTop = true } },
                        onFinished = {
                            navController.navigate(Routes.WORKOUT_SUMMARY) {
                                popUpTo(Routes.STRENGTH_WORKOUT) { inclusive = true }
                            }
                        },
                        onClose = goBack,
                    )
                }
                composable(Routes.ADD_EXERCISE) {
                    val vm: AddExerciseViewModel = viewModel {
                        AddExerciseViewModel(uid, container.exerciseRepository, container.workoutSession)
                    }
                    AddExerciseScreen(viewModel = vm, onBack = goBack)
                }
                composable(
                    route = Routes.WORKOUT_DETAIL,
                    arguments = listOf(navArgument(Routes.WORKOUT_ID_ARG) { type = NavType.StringType }),
                ) { entry ->
                    val workoutId = entry.arguments?.getString(Routes.WORKOUT_ID_ARG).orEmpty()
                    val vm: WorkoutDetailViewModel = viewModel(key = workoutId) {
                        WorkoutDetailViewModel(
                            uid = uid,
                            workoutId = workoutId,
                            workoutRepository = container.workoutRepository,
                            templateRepository = container.templateRepository,
                            session = container.workoutSession,
                            userRepository = container.userRepository,
                        )
                    }
                    WorkoutDetailScreen(
                        viewModel = vm,
                        onBack = goBack,
                        onRepeat = openStrengthWorkout,
                    )
                }
                composable(Routes.WORKOUT_SUMMARY) {
                    WorkoutSummaryScreen(
                        uid = uid,
                        session = container.workoutSession,
                        workoutRepository = container.workoutRepository,
                        units = units,
                        onDone = goBack,
                    )
                }
                composable(
                    route = Routes.OUTDOOR_WORKOUT,
                    arguments = listOf(navArgument(Routes.OUTDOOR_TYPE_ARG) { type = NavType.StringType }),
                ) { entry ->
                    val type = OutdoorType.valueOf(entry.arguments?.getString(Routes.OUTDOOR_TYPE_ARG) ?: OutdoorType.RUN.name)
                    val vm: OutdoorViewModel = viewModel(key = type.name) {
                        OutdoorViewModel(
                            appContext = context.applicationContext,
                            uid = uid,
                            type = type,
                            session = container.outdoorSession,
                            workoutRepository = container.workoutRepository,
                            progressRepository = container.progressRepository,
                            healthRepository = container.healthRepository,
                            watchRepository = container.watchRepository,
                            bodyWeightKg = profile?.weightKg,
                        )
                    }
                    OutdoorWorkoutScreen(viewModel = vm, units = units, onDone = goBack)
                }
            }
        }
    }

    if (showStartSheet) {
        StartWorkoutSheet(
            watchConnected = watchConnected,
            templates = templates,
            workoutInProgress = activeWorkout != null || container.outdoorSession.isActive,
            onDismiss = { showStartSheet = false },
            onStrengthClick = {
                showStartSheet = false
                startWorkoutViewModel.startStrength(profile)
                openStrengthWorkout()
            },
            onTemplateClick = { template ->
                showStartSheet = false
                startWorkoutViewModel.startStrength(profile, template)
                openStrengthWorkout()
            },
            onOutdoorClick = { type ->
                showStartSheet = false
                navController.navigate(Routes.outdoorWorkout(type))
            },
        )
    }

    if (showLogOutDialog) {
        LogOutDialog(
            onConfirm = {
                showLogOutDialog = false
                container.onSignedOut()
                container.authRepository.signOut()
                onLoggedOut()
            },
            onDismiss = { showLogOutDialog = false },
        )
    }
}

/** Switches bottom tabs, keeping one back stack per tab (the standard bottom-navigation behavior). */
private fun NavHostController.navigateToTab(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

private fun NavHostController.navigateFromAnywhere(route: String) {
    if (route in bottomTabRoutes) navigateToTab(route) else navigate(route) { launchSingleTop = true }
}
