package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.MedicalServices
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.auth.UatTestAccount
import com.example.auth.attemptAutoSignIn
import com.example.auth.signOutSafely
import com.example.data.local.SagitaLocalDatabase
import com.example.data.local.SagitaUatSessionStore
import com.example.data.remote.SagitaRepository
import com.example.domain.export.ReportDatasetScope
import com.example.domain.export.SagitaZipReportExporter
import com.example.domain.model.UserRole
import com.example.ui.viewmodel.SagitaViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

const val ROUTE_DASHBOARD = "dashboard"
const val ROUTE_FLUID = "fluid"
const val ROUTE_CLINICAL = "clinical"
const val ROUTE_UNIT_ADMIN = "unit_admin"

private enum class SagitaDestination(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    DASHBOARD(ROUTE_DASHBOARD, R.string.nav_dashboard, Icons.Filled.Dashboard, Icons.Outlined.Dashboard),
    FLUID(ROUTE_FLUID, R.string.nav_fluid, Icons.Filled.WaterDrop, Icons.Outlined.WaterDrop),
    CLINICAL(ROUTE_CLINICAL, R.string.nav_clinical, Icons.Filled.MedicalServices, Icons.Outlined.MedicalServices),
    UNIT_ADMIN(ROUTE_UNIT_ADMIN, R.string.nav_unit, Icons.Filled.AdminPanelSettings, Icons.Outlined.AdminPanelSettings)
}

/**
 * Root Session Guard:
 * 1. Displays branded SAGITA Splash V3.1 while attempting silent Credential Manager restoration.
 * 2. Never composes Firestore repositories or listeners while unauthenticated.
 * 3. Supports live Google Sign-In Cloud Firestore sessions OR isolated 7-role UAT sandbox sessions,
 *    each scoped cleanly in key(sessionKey) + viewModel(key = sessionKey).
 */
@Composable
fun SagitaAppRoot() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    var activeUatAccount by remember { mutableStateOf<UatTestAccount?>(null) }
    var splashFinished by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    LaunchedEffect(Unit) {
        attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = { currentUser = Firebase.auth.currentUser },
            onUnauthenticated = { },
            scope = scope
        )
        delay(1300L)
        splashFinished = true
    }

    if (!splashFinished) {
        SplashScreen()
    } else if (currentUser != null) {
        val uid = currentUser!!.uid
        key("cloud_$uid") {
            AuthenticatedSagitaShell(
                sessionKey = "cloud_$uid",
                currentUserId = uid,
                uatAccount = null,
                onSignOut = {
                    signOutSafely(
                        credentialManager = credentialManager,
                        scope = scope,
                        onSignOutComplete = { currentUser = null }
                    )
                }
            )
        }
    } else if (activeUatAccount != null) {
        val uat = activeUatAccount!!
        key("uat_${uat.profile.uid}") {
            AuthenticatedSagitaShell(
                sessionKey = "uat_${uat.profile.uid}",
                currentUserId = uat.profile.uid,
                uatAccount = uat,
                onSignOut = { activeUatAccount = null }
            )
        }
    } else {
        LoginScreen(
            onAuthSuccess = {
                activeUatAccount = null
                currentUser = Firebase.auth.currentUser
            },
            onUatLoginSuccess = { matched ->
                activeUatAccount = matched
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthenticatedSagitaShell(
    sessionKey: String,
    currentUserId: String,
    uatAccount: UatTestAccount?,
    onSignOut: () -> Unit
) {
    val viewModel: SagitaViewModel = viewModel(
        key = sessionKey,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                if (uatAccount != null) {
                    val dao = SagitaLocalDatabase.getInstance(app.applicationContext).pendingWriteDao()
                    SagitaViewModel(
                        repository = null,
                        currentUserId = currentUserId,
                        uatAccount = uatAccount,
                        uatStore = SagitaUatSessionStore.getShared(dao)
                    )
                } else {
                    SagitaViewModel(
                        repository = SagitaRepository(app.applicationContext),
                        currentUserId = currentUserId
                    )
                }
            }
        }
    )

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var activeRoute by rememberSaveable(sessionKey) { mutableStateOf(ROUTE_DASHBOARD) }
    val snackbarHostState = remember { SnackbarHostState() }

    val zipExportScope = if (state.isUatSandbox) {
        ReportDatasetScope.UAT_SIMULATION
    } else {
        ReportDatasetScope.PRODUCTION_CLINICAL
    }

    val zipExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val snapshot = state
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val out = context.contentResolver.openOutputStream(uri)
                        ?: error("Tidak dapat membuka berkas tujuan ZIP.")
                    out.use {
                        SagitaZipReportExporter.writeZipReport(
                            state = snapshot,
                            outputStream = it,
                            scope = zipExportScope
                        )
                    }
                }
            }
            val msg = if (result.isSuccess) {
                if (snapshot.isUatSandbox) {
                    "Laporan UAT berhasil diekspor ke ZIP (terpisah dari dataset tesis ADDIE)."
                } else {
                    "Laporan klinis SAGITA berhasil diekspor ke berkas ZIP."
                }
            } else {
                "Gagal mengekspor ZIP: ${result.exceptionOrNull()?.localizedMessage ?: "error IO"}"
            }
            snackbarHostState.showSnackbar(msg)
        }
    }

    val launchZipExport: () -> Unit = {
        zipExportLauncher.launch(SagitaZipReportExporter.suggestedFileName(scope = zipExportScope))
    }

    val availableDestinations = remember(state.effectiveRole) {
        if (state.effectiveRole == UserRole.PASIEN) {
            listOf(SagitaDestination.DASHBOARD, SagitaDestination.FLUID, SagitaDestination.CLINICAL)
        } else {
            SagitaDestination.entries
        }
    }

    LaunchedEffect(availableDestinations) {
        if (availableDestinations.none { it.route == activeRoute }) {
            activeRoute = ROUTE_DASHBOARD
        }
    }

    LaunchedEffect(state.feedbackMessage, state.errorMessage) {
        val msg = state.errorMessage ?: state.feedbackMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearMessages()
        }
    }

    BackHandler(enabled = activeRoute != ROUTE_DASHBOARD) {
        activeRoute = ROUTE_DASHBOARD
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp
        val modeTag = if (state.isUatSandbox) " [UAT]" else ""

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                CenterAlignedTopAppBar(
                    title = {
                        Text(
                            text = "SAGITA V3.1 • ${state.effectiveRole.labelId}$modeTag",
                            style = MaterialTheme.typography.titleMedium
                        )
                    },
                    actions = {
                        if (state.effectiveRole != UserRole.PASIEN) {
                            IconButton(
                                onClick = launchZipExport,
                                modifier = Modifier.testTag("top_bar_export_zip_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Archive,
                                    contentDescription = "Ekspor laporan klinis ZIP"
                                )
                            }
                        }
                        IconButton(
                            onClick = onSignOut,
                            modifier = Modifier.testTag("sign_out_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.Logout,
                                contentDescription = stringResource(R.string.action_sign_out)
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        titleContentColor = MaterialTheme.colorScheme.onSurface
                    )
                )
            },
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar(windowInsets = WindowInsets.navigationBars) {
                        availableDestinations.forEach { dest ->
                            val selected = activeRoute == dest.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { activeRoute = dest.route },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes)
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                modifier = Modifier.testTag("nav_bar_${dest.route}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail) {
                    NavigationRail(
                        modifier = Modifier.fillMaxHeight(),
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        availableDestinations.forEach { dest ->
                            val selected = activeRoute == dest.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { activeRoute = dest.route },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes)
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                modifier = Modifier.testTag("nav_rail_${dest.route}")
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    val contentModifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 880.dp)

                    when (activeRoute) {
                        ROUTE_DASHBOARD -> DashboardTab(
                            state = state,
                            onSelectPatient = viewModel::selectPatient,
                            onOpenFluidTab = { activeRoute = ROUTE_FLUID },
                            onOpenClinicalTab = { activeRoute = ROUTE_CLINICAL },
                            onOpenUnitAdminTab = { activeRoute = ROUTE_UNIT_ADMIN },
                            onFloorFilterChange = viewModel::setFloorFilter,
                            onPreviewRoleChange = viewModel::setPreviewRole,
                            onSeedInitialData = viewModel::seedInitialUnitData,
                            modifier = contentModifier
                        )

                        ROUTE_FLUID -> FluidIntakeTab(
                            state = state,
                            onSelectPatient = viewModel::selectPatient,
                            onLogFluidIntake = viewModel::logFluidIntake,
                            onDeleteFluidLog = viewModel::deleteFluidLog,
                            modifier = contentModifier
                        )

                        ROUTE_CLINICAL -> ClinicalTab(
                            state = state,
                            onSubmitBbk = viewModel::submitBbkValidation,
                            onDecideBbk = viewModel::decideBbkValidation,
                            onCreateOrder = viewModel::createClinicalOrder,
                            onVerifyOrderPharmacy = viewModel::verifyClinicalOrderPharmacy,
                            modifier = contentModifier
                        )

                        ROUTE_UNIT_ADMIN -> UnitAdminTab(
                            state = state,
                            onCreatePatient = viewModel::createPatient,
                            onDeletePatient = viewModel::deletePatient,
                            onCreateStaff = viewModel::createStaffAccount,
                            onDeleteUser = viewModel::deleteUserAccount,
                            onCreateKaruCall = viewModel::createKaruNonRegulerCall,
                            onExportZipReport = launchZipExport,
                            modifier = contentModifier
                        )
                    }
                }
            }
        }
    }
}
