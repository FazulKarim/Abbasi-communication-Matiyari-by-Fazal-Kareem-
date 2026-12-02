package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.ShopRepository
import com.example.data.UiState
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.signOutFromShop
import com.example.ui.components.PinConfirmDialog
import com.example.ui.components.PinLockScreen
import com.example.ui.screens.*
import com.example.ui.theme.*
import com.example.viewmodel.ShopViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

sealed interface AppRoute {
    data object Dashboard : AppRoute
    data object NewPurchase : AppRoute
    data object UsedPurchase : AppRoute
    data class SellPhone(val preselectedPhoneId: String? = null) : AppRoute
    data object Stock : AppRoute
    data object Udhar : AppRoute
    data object Directory : AppRoute
    data object History : AppRoute
    data object Settings : AppRoute
    data class InvoiceView(val kind: InvoiceKind, val recordId: String) : AppRoute
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AbbasiPosTheme {
                AppRoot()
            }
        }
    }
}

@Composable
private fun AppRoot() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        val uid = user.uid
        key(uid) {
            AuthenticatedShopApp(currentUserId = uid)
        }
    }
}

@Composable
private fun AuthenticatedShopApp(currentUserId: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: ShopViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                ShopViewModel(ShopRepository(db), currentUserId)
            }
        }
    )

    val shopState by viewModel.shopState.collectAsStateWithLifecycle()
    val privacyMode by viewModel.privacyMode.collectAsStateWithLifecycle()
    val pinUnlocked by viewModel.pinUnlocked.collectAsStateWithLifecycle()
    val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()

    val backStack = remember { mutableStateListOf<AppRoute>(AppRoute.Dashboard) }
    val currentRoute = backStack.lastOrNull() ?: AppRoute.Dashboard

    fun navigateTo(route: AppRoute) {
        backStack.add(route)
    }

    fun popBack() {
        if (backStack.size > 1) {
            backStack.removeAt(backStack.lastIndex)
        }
    }

    fun replaceWith(route: AppRoute) {
        if (backStack.size > 1) {
            backStack[backStack.lastIndex] = route
        } else {
            backStack.add(route)
        }
    }

    // PIN verification gate for Edit & Delete actions
    var pendingPinAction by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }
    var lastToastIsError by remember { mutableStateOf(false) }

    LaunchedEffect(viewModel) {
        viewModel.toastEvents.collect { event ->
            lastToastIsError = event.isError
            snackbarHostState.currentSnackbarData?.dismiss()
            if (event.undoAction != null) {
                // 8-second bottom UNDO toast
                val dismissJob = launch {
                    delay(8000L)
                    snackbarHostState.currentSnackbarData?.dismiss()
                }
                val res = snackbarHostState.showSnackbar(
                    message = event.message,
                    actionLabel = event.undoAction.label,
                    duration = SnackbarDuration.Indefinite
                )
                dismissJob.cancel()
                if (res == SnackbarResult.ActionPerformed) {
                    event.undoAction.execute()
                        .onSuccess { viewModel.emitToast("Restored successfully") }
                        .onFailure { viewModel.emitToast(it.localizedMessage ?: "Restore failed", isError = true) }
                }
            } else {
                snackbarHostState.showSnackbar(
                    message = event.message,
                    duration = SnackbarDuration.Short
                )
            }
        }
    }

    when (val state = shopState) {
        UiState.Loading -> {
            Scaffold(containerColor = CanvasLightGray) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = EmeraldPrimary)
                        Spacer(Modifier.height(12.dp))
                        Text("Syncing Abbasi Communication POS...", style = MaterialTheme.typography.bodyMedium, color = SlateSecondary)
                    }
                }
            }
        }

        is UiState.Error -> {
            Scaffold(containerColor = CanvasLightGray) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Sync Error", style = MaterialTheme.typography.titleLarge, color = CrimsonUdhar)
                        Text(state.message, style = MaterialTheme.typography.bodyMedium, color = SlateSecondary)
                        OutlinedButton(
                            onClick = { signOutFromShop(credentialManager, scope) }
                        ) {
                            Text("Sign Out & Retry")
                        }
                    }
                }
            }
        }

        is UiState.Success -> {
            val snapshot = state.data
            val profile = snapshot.profile

            // App launch PIN lock screen
            if (profile.pinEnabled && profile.pinCode.length == 4 && !pinUnlocked) {
                PinLockScreen(
                    shopName = profile.shopName,
                    expectedPin = profile.pinCode,
                    onUnlocked = { viewModel.unlockPin() }
                )
                return
            }

            fun requestProtectedAction(actionLabel: String, action: () -> Unit) {
                if (profile.pinEnabled && profile.pinCode.length == 4) {
                    pendingPinAction = actionLabel to action
                } else {
                    action()
                }
            }

            if (pendingPinAction != null) {
                val (label, action) = pendingPinAction!!
                PinConfirmDialog(
                    expectedPin = profile.pinCode,
                    actionTitle = label,
                    onDismiss = { pendingPinAction = null },
                    onVerified = {
                        pendingPinAction = null
                        action()
                    }
                )
            }

            Box(modifier = Modifier.fillMaxSize()) {
                when (val route = currentRoute) {
                    AppRoute.Dashboard -> {
                        val metrics = remember(snapshot) { viewModel.computeDashboardMetrics(snapshot) }
                        DashboardScreen(
                            profile = profile,
                            metrics = metrics,
                            privacyMode = privacyMode,
                            onTogglePrivacy = { viewModel.togglePrivacyMode() },
                            onOpenSettings = { navigateTo(AppRoute.Settings) },
                            onNewPurchase = { navigateTo(AppRoute.NewPurchase) },
                            onUsedPurchase = { navigateTo(AppRoute.UsedPurchase) },
                            onSellPhone = { navigateTo(AppRoute.SellPhone()) },
                            onOpenStock = { navigateTo(AppRoute.Stock) },
                            onOpenUdhar = { navigateTo(AppRoute.Udhar) },
                            onOpenDirectory = { navigateTo(AppRoute.Directory) },
                            onOpenHistory = { navigateTo(AppRoute.History) }
                        )
                    }

                    AppRoute.NewPurchase -> {
                        NewPurchaseScreen(
                            snapshot = snapshot,
                            viewModel = viewModel,
                            isSaving = isSaving,
                            onBack = { popBack() },
                            onInvoiceCreated = { purId ->
                                replaceWith(AppRoute.InvoiceView(InvoiceKind.PURCHASE, purId))
                            }
                        )
                    }

                    AppRoute.UsedPurchase -> {
                        UsedPurchaseScreen(
                            snapshot = snapshot,
                            viewModel = viewModel,
                            isSaving = isSaving,
                            onBack = { popBack() },
                            onInvoiceCreated = { purId ->
                                replaceWith(AppRoute.InvoiceView(InvoiceKind.PURCHASE, purId))
                            }
                        )
                    }

                    is AppRoute.SellPhone -> {
                        SellPhoneScreen(
                            snapshot = snapshot,
                            viewModel = viewModel,
                            privacyMode = privacyMode,
                            isSaving = isSaving,
                            preselectedPhoneId = route.preselectedPhoneId,
                            onBack = { popBack() },
                            onInvoiceCreated = { saleId ->
                                replaceWith(AppRoute.InvoiceView(InvoiceKind.SALE, saleId))
                            }
                        )
                    }

                    AppRoute.Stock -> {
                        StockScreen(
                            snapshot = snapshot,
                            viewModel = viewModel,
                            privacyMode = privacyMode,
                            isSaving = isSaving,
                            onBack = { popBack() },
                            onSellPhone = { phoneId -> navigateTo(AppRoute.SellPhone(phoneId)) },
                            onRequestProtectedAction = ::requestProtectedAction
                        )
                    }

                    AppRoute.Udhar -> {
                        UdharScreen(
                            snapshot = snapshot,
                            viewModel = viewModel,
                            isSaving = isSaving,
                            onBack = { popBack() },
                            onOpenSaleInvoice = { saleId -> navigateTo(AppRoute.InvoiceView(InvoiceKind.SALE, saleId)) },
                            onOpenPaymentReceipt = { payId -> navigateTo(AppRoute.InvoiceView(InvoiceKind.PAYMENT, payId)) },
                            onRequestProtectedAction = ::requestProtectedAction
                        )
                    }

                    AppRoute.Directory -> {
                        DirectoryScreen(
                            snapshot = snapshot,
                            viewModel = viewModel,
                            onBack = { popBack() },
                            onOpenSaleInvoice = { saleId -> navigateTo(AppRoute.InvoiceView(InvoiceKind.SALE, saleId)) },
                            onOpenPurchaseInvoice = { purId -> navigateTo(AppRoute.InvoiceView(InvoiceKind.PURCHASE, purId)) },
                            onOpenPaymentReceipt = { payId -> navigateTo(AppRoute.InvoiceView(InvoiceKind.PAYMENT, payId)) }
                        )
                    }

                    AppRoute.History -> {
                        HistoryScreen(
                            snapshot = snapshot,
                            viewModel = viewModel,
                            privacyMode = privacyMode,
                            isSaving = isSaving,
                            onBack = { popBack() },
                            onOpenSaleInvoice = { saleId -> navigateTo(AppRoute.InvoiceView(InvoiceKind.SALE, saleId)) },
                            onOpenPurchaseInvoice = { purId -> navigateTo(AppRoute.InvoiceView(InvoiceKind.PURCHASE, purId)) },
                            onRequestProtectedAction = ::requestProtectedAction
                        )
                    }

                    AppRoute.Settings -> {
                        SettingsScreen(
                            snapshot = snapshot,
                            viewModel = viewModel,
                            isSaving = isSaving,
                            onBack = { popBack() },
                            onSignOut = { signOutFromShop(credentialManager, scope) }
                        )
                    }

                    is AppRoute.InvoiceView -> {
                        InvoiceViewerScreen(
                            kind = route.kind,
                            recordId = route.recordId,
                            snapshot = snapshot,
                            privacyMode = privacyMode,
                            onBack = { popBack() }
                        )
                    }
                }

                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(14.dp)
                ) { data ->
                    Snackbar(
                        snackbarData = data,
                        containerColor = if (lastToastIsError) CrimsonUdhar else SlateNavy,
                        contentColor = Color.White,
                        actionColor = Color(0xFF6EE7B7)
                    )
                }
            }
        }
    }
}
