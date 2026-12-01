package io.github.yzard.momento.app

import io.github.yzard.momento.R
import io.github.yzard.momento.app.designsystem.MomentoBrandMark
import io.github.yzard.momento.app.designsystem.momentoArtworkKnockoutWhite
import android.view.autofill.AutofillManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Screenshot
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemColors
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import io.github.yzard.momento.core.ui.LocalMediaOrigin
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.autofill.AutofillType
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalAutofill
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.yzard.momento.BuildConfig
import io.github.yzard.momento.app.designsystem.LocalMomentoBackdrop
import io.github.yzard.momento.app.designsystem.LocalMomentoDarkTheme
import io.github.yzard.momento.app.designsystem.MomentoAlertDialog
import io.github.yzard.momento.app.designsystem.MomentoBackdrop
import io.github.yzard.momento.app.designsystem.MomentoGlassMaterial
import io.github.yzard.momento.app.designsystem.MomentoGlassSurface
import io.github.yzard.momento.app.designsystem.MomentoTheme
import io.github.yzard.momento.app.designsystem.momentoAuthArtworkAlphaDark
import io.github.yzard.momento.app.designsystem.momentoAuthArtworkAlphaLight
import io.github.yzard.momento.app.designsystem.momentoBackdropSource
import io.github.yzard.momento.app.designsystem.momentoExtraLargeRadius
import io.github.yzard.momento.app.designsystem.momentoFloatingControlColors
import io.github.yzard.momento.app.designsystem.momentoModalScrimAlphaDark
import io.github.yzard.momento.app.designsystem.momentoModalScrimAlphaLight
import io.github.yzard.momento.app.designsystem.rememberMomentoBackdrop
import io.github.yzard.momento.app.navigation.Destination
import io.github.yzard.momento.app.navigation.CapabilityState
import io.github.yzard.momento.app.navigation.ShellOverlay
import io.github.yzard.momento.app.navigation.MainShellState
import io.github.yzard.momento.app.navigation.MainRoute
import io.github.yzard.momento.app.navigation.backupAvailable
import io.github.yzard.momento.app.navigation.adminDrawerDestinationsForRole
import io.github.yzard.momento.app.navigation.isAdminPage
import io.github.yzard.momento.app.navigation.isTimelinePage
import io.github.yzard.momento.app.navigation.isAvailable
import io.github.yzard.momento.app.navigation.timelineSubpageDestinations
import io.github.yzard.momento.app.navigation.utilityDrawerDestinations
import io.github.yzard.momento.app.navigation.webDrawerDestinations
import io.github.yzard.momento.core.data.EncryptedTokenStore
import io.github.yzard.momento.core.data.MomentoRepository
import io.github.yzard.momento.core.data.RequestResult
import io.github.yzard.momento.core.data.Settings
import io.github.yzard.momento.core.data.SettingsStore
import io.github.yzard.momento.core.data.ThemePreference
import io.github.yzard.momento.core.data.normalizeServerOrigin
import io.github.yzard.momento.core.data.runRequest
import io.github.yzard.momento.core.data.userMessage
import io.github.yzard.momento.core.model.Media
import io.github.yzard.momento.core.model.User
import io.github.yzard.momento.feature.admin.AdminScreen
import io.github.yzard.momento.feature.admin.AdminSection
import io.github.yzard.momento.feature.albums.AlbumsScreen
import io.github.yzard.momento.feature.albums.AlbumDetailScreen
import io.github.yzard.momento.feature.auth.LoginRequirement
import io.github.yzard.momento.feature.auth.PasswordChangeFields
import io.github.yzard.momento.feature.auth.momentoAutofill
import io.github.yzard.momento.feature.auth.rememberMomentoAutofillNode
import io.github.yzard.momento.feature.auth.loginRequirement
import io.github.yzard.momento.feature.auth.validateNewPassword
import io.github.yzard.momento.feature.backup.currentBackupCanReadOriginalMedia
import io.github.yzard.momento.feature.backup.schedulePeriodicBackup
import io.github.yzard.momento.feature.deduplicate.DeduplicateScreen
import io.github.yzard.momento.feature.faces.FacesScreen
import io.github.yzard.momento.feature.faces.FaceGroupDetailScreen
import io.github.yzard.momento.feature.map.NativeMapScreen
import io.github.yzard.momento.feature.media.LoadingState
import io.github.yzard.momento.feature.places.PlacesScreen
import io.github.yzard.momento.feature.places.PlaceDetailScreen
import io.github.yzard.momento.feature.settings.SettingsScreen
import io.github.yzard.momento.feature.timeline.TimelinePage
import io.github.yzard.momento.feature.timeline.TimelinePeriod
import io.github.yzard.momento.feature.timeline.TimelineScreen
import io.github.yzard.momento.feature.trash.TrashScreen
import io.github.yzard.momento.feature.viewer.ViewerScreen
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import retrofit2.HttpException
import java.io.IOException

@Composable
fun MomentoApplication(
    settingsStore: SettingsStore,
    repository: MomentoRepository,
    tokenStore: EncryptedTokenStore,
) {
    val context = LocalContext.current
    val settingsFlow: Flow<Settings?> = remember(settingsStore) { settingsStore.settings.map { it } }
    val settings by settingsFlow.collectAsState(initial = null)
    val authenticated by tokenStore.isAuthenticated.collectAsState()
    var user by remember { mutableStateOf<User?>(null) }
    var passwordChangeUser by remember { mutableStateOf<User?>(null) }
    val loadedSettings = settings

    if (loadedSettings == null) {
        MomentoTheme(ThemePreference.SYSTEM) { LoadingState("Loading Momento", Modifier) }
        return
    }

    LaunchedEffect(authenticated, loadedSettings.origin, loadedSettings.mobileDataEnabled) {
        if (
            authenticated &&
            loadedSettings.origin != null &&
            currentBackupCanReadOriginalMedia(context)
        ) {
            schedulePeriodicBackup(context.applicationContext, loadedSettings.mobileDataEnabled)
        }
    }

    MomentoTheme(loadedSettings.themePreference) {
        when {
            loadedSettings.origin == null -> ServerScreen(settingsStore, repository)
            passwordChangeUser != null -> ForcedPasswordChangeScreen(
                repository = repository,
                username = requireNotNull(passwordChangeUser).username,
                passwordChanged = {
                    passwordChangeUser = null
                    user = null
                },
            )
            !authenticated -> LoginScreen(
                repository = repository,
                signedIn = { loadedUser -> user = loadedUser },
                passwordChangeRequired = { loadedUser -> passwordChangeUser = loadedUser },
            )
            else -> CompositionLocalProvider(LocalMediaOrigin provides loadedSettings.origin) {
                MainShell(repository, settingsStore, user) { loadedUser ->
                    if (loginRequirement(loadedUser) == LoginRequirement.CHANGE_PASSWORD) {
                        repository.requirePasswordChange()
                        user = null
                        passwordChangeUser = loadedUser
                    } else {
                        user = loadedUser
                    }
                }
            }
        }
    }
}

@Composable
private fun ServerScreen(settingsStore: SettingsStore, repository: MomentoRepository) {
    var origin by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    var insecureWarning by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Box(modifier = Modifier.fillMaxSize()) {
        AuthFormLayout {
            Text("Your Momento", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
            Text("Connect to the server that keeps your library private.", Modifier.padding(vertical = 12.dp))
            OutlinedTextField(
                value = origin,
                onValueChange = { origin = it },
                label = { Text("Server origin") },
                placeholder = { Text("https://photos.example.com") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp)) }
            Button(
                onClick = {
                    if (shouldConfirmCleartextOrigin(origin, BuildConfig.ALLOW_CLEARTEXT_TRAFFIC)) {
                        insecureWarning = true
                    } else {
                        scope.launch {
                            connect(
                                origin = origin,
                                allowCleartextTraffic = BuildConfig.ALLOW_CLEARTEXT_TRAFFIC,
                                settingsStore = settingsStore,
                                repository = repository,
                                onError = { error = it },
                            )
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
            ) { Text("Connect") }
        }
    }
    if (insecureWarning) {
        MomentoAlertDialog(
            onDismissRequest = { insecureWarning = false },
            title = "Unencrypted server",
            text = { Text("HTTP can expose your library and account. Continue only on a network you trust.") },
            confirmLabel = "Use HTTP",
            confirmDestructive = false,
            confirmEnabled = true,
            confirm = {
                insecureWarning = false
                scope.launch {
                    connect(
                        origin = origin,
                        allowCleartextTraffic = BuildConfig.ALLOW_CLEARTEXT_TRAFFIC,
                        settingsStore = settingsStore,
                        repository = repository,
                        onError = { error = it },
                    )
                }
            },
            dismissLabel = "Cancel",
            dismissEnabled = true,
            dismiss = { insecureWarning = false },
        )
    }
}

internal fun shouldConfirmCleartextOrigin(origin: String, allowCleartextTraffic: Boolean): Boolean {
    if (!allowCleartextTraffic) return false
    return origin.trim().startsWith("http://", ignoreCase = true)
}

private suspend fun connect(
    origin: String,
    allowCleartextTraffic: Boolean,
    settingsStore: SettingsStore,
    repository: MomentoRepository,
    onError: (String) -> Unit,
) {
    try {
        val normalized = normalizeServerOrigin(origin, allowCleartextTraffic)
        repository.capabilities(normalized)
        settingsStore.setOrigin(normalized, allowCleartextTraffic)
    } catch (exception: IllegalArgumentException) {
        onError(exception.message ?: "Invalid server")
    } catch (_: IOException) {
        onError("Could not reach server")
    } catch (_: HttpException) {
        onError("Server did not accept the connection")
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Suppress("DEPRECATION")
@Composable
private fun LoginScreen(
    repository: MomentoRepository,
    signedIn: (User) -> Unit,
    passwordChangeRequired: (User) -> Unit,
) {
    var username by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var signingIn by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val passwordFocusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val context = LocalContext.current
    val autofill = LocalAutofill.current
    val usernameAutofillNode = rememberMomentoAutofillNode(listOf(AutofillType.Username)) { username = it }
    val passwordAutofillNode = rememberMomentoAutofillNode(listOf(AutofillType.Password)) { password = it }

    fun submit() {
        if (signingIn) return
        focusManager.clearFocus()
        keyboardController?.hide()
        signingIn = true
        scope.launch {
            try {
                val user = repository.login(username, password)
                context.getSystemService(AutofillManager::class.java)?.commit()
                when (loginRequirement(user)) {
                    LoginRequirement.CHANGE_PASSWORD -> passwordChangeRequired(user)
                    LoginRequirement.COMPLETE_SESSION -> {
                        signedIn(user)
                        repository.completeLogin()
                    }
                }
            } catch (_: HttpException) {
                error = "Incorrect username or password"
            } catch (_: IOException) {
                error = "Could not reach the server"
            } catch (_: kotlinx.serialization.SerializationException) {
                error = "Server returned an invalid response"
            } finally {
                signingIn = false
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AuthFormLayout {
            MomentoBrandMark(72.dp, Modifier.padding(bottom = 20.dp))
            Text("Sign in", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
            OutlinedTextField(
                value = username,
                onValueChange = { username = it },
                label = { Text("Username") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                keyboardActions = KeyboardActions(onNext = { passwordFocusRequester.requestFocus() }),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 20.dp)
                    .momentoAutofill(usernameAutofillNode, autofill),
            )
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("Password") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submit() }),
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(passwordFocusRequester)
                    .momentoAutofill(passwordAutofillNode, autofill),
            )
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Button(
                onClick = { submit() },
                enabled = !signingIn,
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
            ) { Text("Sign in") }
        }
    }
}

@Composable
private fun ForcedPasswordChangeScreen(
    repository: MomentoRepository,
    username: String,
    passwordChanged: () -> Unit,
) {
    var currentPassword by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var submitting by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    fun submit() {
        if (submitting) return
        val validation = validateNewPassword(newPassword, confirmation)
        if (validation != null) {
            error = validation
            return
        }

        scope.launch {
            submitting = true
            try {
                repository.changePassword(currentPassword, newPassword)
                context.getSystemService(AutofillManager::class.java)?.commit()
                passwordChanged()
            } catch (_: HttpException) {
                error = "Could not change password. Check your current password."
            } catch (_: IOException) {
                error = "Could not reach the server"
            } catch (_: kotlinx.serialization.SerializationException) {
                error = "Server returned an invalid response"
            } finally {
                submitting = false
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AuthFormLayout {
            Text(
                "Change your password",
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold,
            )
            Text(
                "$username must choose a new password before using Momento.",
                modifier = Modifier.padding(top = 12.dp, bottom = 20.dp),
            )
            PasswordChangeFields(
                currentPassword = currentPassword,
                newPassword = newPassword,
                confirmation = confirmation,
                changeCurrentPassword = { currentPassword = it },
                changeNewPassword = { newPassword = it },
                changeConfirmation = { confirmation = it },
                enabled = !submitting,
                errorMessage = error,
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                onClick = { submit() },
                enabled = !submitting,
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
            ) {
                Text(if (submitting) "Changing password" else "Change password")
            }
        }
    }
}

@Composable
private fun AuthFormLayout(content: @Composable ColumnScope.() -> Unit) {
    val authBackdrop = rememberMomentoBackdrop()
    val dark = LocalMomentoDarkTheme.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val artworkSize = minOf(maxWidth, maxHeight) * 1.2f
        Box(
            modifier = Modifier
                .fillMaxSize()
                .momentoBackdropSource(authBackdrop)
                .background(MaterialTheme.colorScheme.background),
        ) {
            Image(
                painter = painterResource(R.drawable.ic_launcher_foreground),
                contentDescription = null,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(artworkSize)
                    .alpha(if (dark) momentoAuthArtworkAlphaDark else momentoAuthArtworkAlphaLight),
                colorFilter = momentoArtworkKnockoutWhite,
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .imePadding()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            MomentoGlassSurface(
                modifier = Modifier.widthIn(max = 420.dp).fillMaxWidth(),
                shape = RoundedCornerShape(momentoExtraLargeRadius),
                material = MomentoGlassMaterial.THICK,
                fillOverride = null,
                elevated = true,
                backdrop = authBackdrop,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 28.dp, vertical = 24.dp),
                    verticalArrangement = Arrangement.Center,
                    content = content,
                )
            }
        }
    }
}

@Composable
private fun MainShell(
    repository: MomentoRepository,
    settingsStore: SettingsStore,
    initialUser: User?,
    userLoaded: (User) -> Unit,
) {
    val shellState: MainShellState = viewModel()
    var user by remember { mutableStateOf(initialUser) }
    val settings by settingsStore.settings.collectAsState(
        initial = Settings(null, false, true, ThemePreference.SYSTEM),
    )
    var capabilityState by remember { mutableStateOf<CapabilityState>(CapabilityState.Loading) }
    var capabilityReload by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val performLogout: () -> Unit = {
        scope.launch {
            drawerState.close()
            repository.logout {
                io.github.yzard.momento.feature.backup.clearBackupStateForLogout(context, settingsStore)
            }
        }
    }

    BackHandler(enabled = drawerState.isOpen) { scope.launch { drawerState.close() } }
    BackHandler(
        enabled = !drawerState.isOpen && shellState.viewer == null && shellState.currentRoute !is MainRoute.Collection,
    ) {
        shellState.closeDetail()
    }
    BackHandler(
        enabled = !drawerState.isOpen && shellState.currentRoute is MainRoute.Collection &&
            shellState.destination != Destination.TIMELINE,
    ) {
        shellState.navigate(Destination.TIMELINE)
    }
    LaunchedEffect(Unit) {
        if (user == null) {
            try {
                repository.currentUser().also { loadedUser ->
                    user = loadedUser
                    userLoaded(loadedUser)
                }
            } catch (_: IOException) {
            } catch (_: HttpException) {
            }
        }
    }
    LaunchedEffect(settings.origin, capabilityReload) {
        val origin = settings.origin
        if (origin == null) {
            capabilityState = CapabilityState.Failed("Server address is unavailable")
            return@LaunchedEffect
        }
        capabilityState = CapabilityState.Loading
        capabilityState = when (val result = runRequest { repository.capabilities(origin) }) {
            is RequestResult.Success -> CapabilityState.Available(result.response)
            is RequestResult.Failure -> CapabilityState.Failed(
                result.error.userMessage("Could not load server capabilities"),
            )
        }
    }
    LaunchedEffect(capabilityState, shellState.destination) {
        if (!shellState.destination.isAvailable(capabilityState)) shellState.navigate(Destination.TIMELINE)
    }
    LaunchedEffect(user?.role, shellState.destination) {
        if (user != null && user?.role != "admin" && shellState.destination.isAdminPage()) {
            shellState.navigate(Destination.SETTINGS)
        }
    }
    val shellBackdrop = rememberMomentoBackdrop()
    val showShellOverlay = shellState.contentRoute is MainRoute.Collection
    val modalScrimAlpha = if (LocalMomentoDarkTheme.current) {
        momentoModalScrimAlphaDark
    } else {
        momentoModalScrimAlphaLight
    }
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        ModalNavigationDrawer(
            drawerState = drawerState,
            scrimColor = Color.Black.copy(alpha = modalScrimAlpha),
            gesturesEnabled = shellState.currentRoute is MainRoute.Collection &&
                shellState.destination != Destination.MAP,
            drawerContent = {
                MainNavigationDrawer(
                    destination = shellState.destination,
                    capabilityState = capabilityState,
                    user = user,
                    showShellOverlay = showShellOverlay,
                    shellBackdrop = shellBackdrop,
                    select = { selectedDestination ->
                        scope.launch {
                            drawerState.close()
                            shellState.navigate(selectedDestination)
                        }
                    },
                    logout = performLogout,
                )
            },
        ) {
            val selectionDock = remember { io.github.yzard.momento.app.designsystem.SelectionDockState() }
            CompositionLocalProvider(io.github.yzard.momento.app.designsystem.LocalSelectionDock provides selectionDock) {
            Box(Modifier.fillMaxSize()) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .momentoBackdropSource(if (showShellOverlay) shellBackdrop else null)
                        .background(MaterialTheme.colorScheme.background),
                ) {
                    ShellDestination(
                        active = shellState.viewer == null,
                        route = shellState.contentRoute,
                        timelinePeriod = shellState.timelinePeriod,
                        timelineSearchQuery = shellState.timelineSearchQuery,
                        repository = repository,
                        settingsStore = settingsStore,
                        user = user,
                        capabilityState = capabilityState,
                        libraryChange = shellState.libraryChange,
                        openAlbum = shellState::openAlbum,
                        openPlace = shellState::openPlace,
                        openFace = shellState::openFace,
                        closeDetail = shellState::closeDetail,
                        openMedia = { media, index ->
                            shellState.openViewer(media, index)
                        },
                        logout = performLogout,
                    )
                }
                if (showShellOverlay) {
                    CompositionLocalProvider(
                        LocalMomentoBackdrop provides shellBackdrop,
                    ) {
                        ShellOverlay(
                            destination = shellState.destination,
                            timelinePeriod = shellState.timelinePeriod,
                            searchQuery = shellState.timelineSearchQuery,
                            selectTimelinePeriod = shellState::selectTimelinePeriod,
                            openMenu = { scope.launch { drawerState.open() } },
                            search = { query ->
                                shellState.updateTimelineSearchQuery(query)
                            },
                        )
                    }
                }
            }
            }
        }
        shellState.viewer?.let { viewer ->
            ViewerScreen(
                media = viewer.media,
                initialIndex = viewer.index,
                repository = repository,
                viewedIndexChanged = shellState::updateViewerIndex,
                mediaChanged = shellState::markMediaChanged,
                close = shellState::closeViewer,
            )
        }
        if (capabilityState is CapabilityState.Failed && shellState.viewer == null) {
            CapabilityErrorBanner(
                message = (capabilityState as CapabilityState.Failed).message,
                retry = { capabilityReload += 1 },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(horizontal = 16.dp, vertical = 88.dp),
            )
        }
    }
}

@Composable
private fun CapabilityErrorBanner(message: String, retry: () -> Unit, modifier: Modifier) {
    Surface(
        modifier = modifier.widthIn(max = 520.dp),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.inverseSurface,
        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
        shadowElevation = 3.dp,
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(message, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = retry) { Text("Retry") }
        }
    }
}

@Composable
private fun MainNavigationDrawer(
    destination: Destination,
    capabilityState: CapabilityState,
    user: User?,
    showShellOverlay: Boolean,
    shellBackdrop: MomentoBackdrop,
    select: (Destination) -> Unit,
    logout: () -> Unit,
) {
    var timelineExpanded by rememberSaveable { mutableStateOf(true) }
    var utilityExpanded by rememberSaveable { mutableStateOf(false) }
    var adminExpanded by rememberSaveable { mutableStateOf(false) }
    val visibleTimelineDestinations = timelineSubpageDestinations.filter { it.isAvailable(capabilityState) }
    val visibleUtilityDestinations = utilityDrawerDestinations.filter { it.isAvailable(capabilityState) }
    val visibleAdminDestinations = adminDrawerDestinationsForRole(user?.role)
    val collectionDestinations = webDrawerDestinations.filter { drawerDestination ->
        drawerDestination != Destination.TIMELINE &&
            drawerDestination !in timelineSubpageDestinations &&
            drawerDestination !in utilityDrawerDestinations &&
            drawerDestination != Destination.TRASH &&
            drawerDestination.isAvailable(capabilityState)
    }
    val drawerShape = RoundedCornerShape(
        topEnd = momentoExtraLargeRadius,
        bottomEnd = momentoExtraLargeRadius,
    )
    val colors = momentoFloatingControlColors()
    val drawerItemColors = NavigationDrawerItemDefaults.colors(
        selectedContainerColor = colors.selected,
        unselectedContainerColor = Color.Transparent,
        selectedIconColor = colors.content,
        unselectedIconColor = colors.content,
        selectedTextColor = colors.content,
        unselectedTextColor = colors.content,
        selectedBadgeColor = colors.content,
        unselectedBadgeColor = colors.content,
    )
    ModalDrawerSheet(
        modifier = Modifier.width(280.dp),
        drawerShape = drawerShape,
        drawerContainerColor = Color.Transparent,
        drawerContentColor = colors.content,
        drawerTonalElevation = 0.dp,
    ) {
        CompositionLocalProvider(
            LocalMomentoBackdrop provides if (showShellOverlay) shellBackdrop else null,
        ) {
            MomentoGlassSurface(
                modifier = Modifier.fillMaxSize(),
                shape = drawerShape,
                material = MomentoGlassMaterial.THICK,
                fillOverride = null,
                elevated = false,
                backdrop = LocalMomentoBackdrop.current,
            ) {
                Column(Modifier.fillMaxSize()) {
                    Row(Modifier.padding(24.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        MomentoBrandMark(36.dp, Modifier)
                        Text("Momento", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    }
                    LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 12.dp)) {
                        item {
                            NavigationDrawerItem(
                                label = { Text(Destination.TIMELINE.label) },
                                selected = destination == Destination.TIMELINE ||
                                    (!timelineExpanded && destination.isTimelinePage()),
                                onClick = {
                                    if (destination == Destination.TIMELINE) {
                                        timelineExpanded = !timelineExpanded
                                    } else {
                                        select(Destination.TIMELINE)
                                    }
                                },
                                icon = { Icon(Icons.Default.PhotoLibrary, null) },
                                badge = {
                                    IconButton(onClick = { timelineExpanded = !timelineExpanded }) {
                                        Icon(
                                            if (timelineExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                            if (timelineExpanded) "Collapse Timeline" else "Expand Timeline",
                                        )
                                    }
                                },
                                colors = drawerItemColors,
                                modifier = Modifier.padding(top = 2.dp, bottom = 2.dp),
                            )
                            AnimatedVisibility(visible = timelineExpanded) {
                                Column {
                                    visibleTimelineDestinations.forEach { timelineDestination ->
                                        DrawerDestinationItem(
                                            destination = timelineDestination,
                                            selectedDestination = destination,
                                            icon = drawerIcon(timelineDestination),
                                            indentation = 20.dp,
                                            colors = drawerItemColors,
                                            select = select,
                                        )
                                    }
                                }
                            }
                        }
                        items(collectionDestinations) { drawerDestination ->
                            DrawerDestinationItem(
                                destination = drawerDestination,
                                selectedDestination = destination,
                                icon = drawerIcon(drawerDestination),
                                indentation = 0.dp,
                                colors = drawerItemColors,
                                select = select,
                            )
                        }
                        if (visibleUtilityDestinations.isNotEmpty()) item {
                            NavigationDrawerItem(
                                label = { Text("Utility") },
                                selected = !utilityExpanded && destination in visibleUtilityDestinations,
                                onClick = { utilityExpanded = !utilityExpanded },
                                icon = { Icon(Icons.Default.Build, null) },
                                badge = {
                                    IconButton(onClick = { utilityExpanded = !utilityExpanded }) {
                                        Icon(
                                            if (utilityExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                            if (utilityExpanded) "Collapse Utility" else "Expand Utility",
                                        )
                                    }
                                },
                                colors = drawerItemColors,
                                modifier = Modifier.padding(top = 2.dp, bottom = 2.dp),
                            )
                            AnimatedVisibility(visible = utilityExpanded) {
                                Column {
                                    visibleUtilityDestinations.forEach { utilityDestination ->
                                        DrawerDestinationItem(
                                            destination = utilityDestination,
                                            selectedDestination = destination,
                                            icon = drawerIcon(utilityDestination),
                                            indentation = 20.dp,
                                            colors = drawerItemColors,
                                            select = select,
                                        )
                                    }
                                }
                            }
                        }
                        item { DrawerDestinationItem(Destination.TRASH, destination, Icons.Default.Delete, 0.dp, drawerItemColors, select) }
                        if (visibleAdminDestinations.isNotEmpty()) item {
                            NavigationDrawerItem(
                                label = { Text("Admin") },
                                selected = !adminExpanded && destination.isAdminPage(),
                                onClick = {
                                    if (destination.isAdminPage()) {
                                        adminExpanded = !adminExpanded
                                    } else {
                                        adminExpanded = true
                                        select(Destination.ADMIN_IMPORT)
                                    }
                                },
                                icon = { Icon(Icons.Default.AdminPanelSettings, null) },
                                badge = {
                                    IconButton(onClick = { adminExpanded = !adminExpanded }) {
                                        Icon(
                                            if (adminExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                            if (adminExpanded) "Collapse Admin" else "Expand Admin",
                                        )
                                    }
                                },
                                colors = drawerItemColors,
                                modifier = Modifier.padding(top = 2.dp, bottom = 2.dp),
                            )
                            AnimatedVisibility(visible = adminExpanded) {
                                Column {
                                    visibleAdminDestinations.forEach { adminDestination ->
                                        DrawerDestinationItem(
                                            destination = adminDestination,
                                            selectedDestination = destination,
                                            icon = drawerIcon(adminDestination),
                                            indentation = 20.dp,
                                            colors = drawerItemColors,
                                            select = select,
                                        )
                                    }
                                }
                            }
                        }
                    }
                    HorizontalDivider()
                    DrawerDestinationItem(Destination.SETTINGS, destination, Icons.Default.Settings, 0.dp, drawerItemColors, select)
                    NavigationDrawerItem(
                        label = { Text("Logout") },
                        selected = false,
                        onClick = logout,
                        icon = { Icon(Icons.AutoMirrored.Filled.Logout, null) },
                        colors = drawerItemColors,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun DrawerDestinationItem(
    destination: Destination,
    selectedDestination: Destination,
    icon: ImageVector,
    indentation: Dp,
    colors: NavigationDrawerItemColors,
    select: (Destination) -> Unit,
) {
    NavigationDrawerItem(
        label = { Text(destination.label) },
        selected = destination == selectedDestination,
        onClick = { select(destination) },
        icon = { Icon(icon, null) },
        colors = colors,
        modifier = Modifier.padding(start = indentation, top = 2.dp, bottom = 2.dp),
    )
}

private fun drawerIcon(destination: Destination) = when (destination) {
    Destination.PHOTOS -> Icons.Default.Image
    Destination.VIDEOS -> Icons.Default.Videocam
    Destination.SCREENSHOTS -> Icons.Default.Screenshot
    Destination.DOCUMENTS -> Icons.Default.Description
    Destination.ALBUMS -> Icons.Default.Folder
    Destination.MAP -> Icons.Default.Map
    Destination.PLACES -> Icons.Default.Place
    Destination.FACES -> Icons.Default.Face
    Destination.DEDUPLICATE -> Icons.Default.ContentCopy
    Destination.TRASH -> Icons.Default.Delete
    Destination.ADMIN_IMPORT -> Icons.Default.CloudUpload
    Destination.ADMIN_METADATA -> Icons.Default.Description
    Destination.ADMIN_AI -> Icons.Default.SmartToy
    Destination.ADMIN_USERS -> Icons.Default.People
    else -> Icons.Default.Folder
}

@Composable
private fun ShellDestination(
    active: Boolean,
    route: MainRoute,
    timelinePeriod: TimelinePeriod,
    timelineSearchQuery: String,
    repository: MomentoRepository,
    settingsStore: SettingsStore,
    user: User?,
    capabilityState: CapabilityState,
    libraryChange: io.github.yzard.momento.app.navigation.LibraryChange?,
    openAlbum: (Long) -> Unit,
    openPlace: (io.github.yzard.momento.core.model.Place) -> Unit,
    openFace: (io.github.yzard.momento.core.model.FaceGroup) -> Unit,
    closeDetail: () -> Unit,
    openMedia: (List<Media>, Int) -> Unit,
    logout: () -> Unit,
) {
    LaunchedEffect(route){io.github.yzard.momento.core.media.loading.MediaLoadSession.begin()}
    if (route is MainRoute.AlbumDetail) {
        AlbumDetailScreen(repository, route.albumId, closeDetail, libraryChange, openMedia)
        return
    }
    val destination = when(route) {
        is MainRoute.Collection -> route.destination
        is MainRoute.PlaceDetail -> Destination.PLACES
        is MainRoute.FaceDetail -> Destination.FACES
        else -> error("Unexpected collection route")
    }
    if (destination.isAdminPage() && user?.role != "admin") return
    Box(Modifier.fillMaxSize().then(if (route is MainRoute.Collection) Modifier else Modifier.clearAndSetSemantics {})) {
    when (destination) {
        Destination.TIMELINE,
        Destination.PHOTOS,
        Destination.VIDEOS,
        Destination.SCREENSHOTS,
        Destination.DOCUMENTS -> TimelineScreen(
            repository = repository,
            page = timelinePage(destination),
            period = timelinePeriod,
            search = timelineSearchQuery,
            libraryChange = libraryChange,
            openMedia = openMedia,
        )
        Destination.SETTINGS -> SettingsScreen(
            repository = repository,
            settingsStore = settingsStore,
            user = user,
            serverVersion = (capabilityState as? CapabilityState.Available)?.capabilities?.appVersion,
            backupAvailable = capabilityState.backupAvailable(),
            logout = logout,
        )
        Destination.ALBUMS -> AlbumsScreen(repository, libraryChange, openAlbum)
        Destination.MAP -> NativeMapScreen(repository, libraryChange, openMedia)
        Destination.PLACES -> PlacesScreen(repository, libraryChange, active && route is MainRoute.Collection, openPlace)
        Destination.FACES -> FacesScreen(repository, user?.role == "admin", libraryChange, active && route is MainRoute.Collection, openFace)
        Destination.DEDUPLICATE -> DeduplicateScreen(repository, user?.role == "admin", libraryChange, openMedia)
        Destination.TRASH -> TrashScreen(repository)
        Destination.ADMIN_IMPORT -> AdminScreen(repository, settingsStore, AdminSection.IMPORT, user?.id)
        Destination.ADMIN_METADATA -> AdminScreen(repository, settingsStore, AdminSection.METADATA, user?.id)
        Destination.ADMIN_AI -> AdminScreen(repository, settingsStore, AdminSection.AI, user?.id)
        Destination.ADMIN_USERS -> AdminScreen(repository, settingsStore, AdminSection.USERS, user?.id)
    }
    }
    if (route is MainRoute.PlaceDetail) Surface(Modifier.fillMaxSize()) {
        PlaceDetailScreen(repository, route.place, closeDetail, libraryChange, openMedia)
    }
    if (route is MainRoute.FaceDetail) Surface(Modifier.fillMaxSize()) {
        FaceGroupDetailScreen(repository, route.group, user?.role == "admin", active, closeDetail, libraryChange, openMedia)
    }

}

private fun timelinePage(destination: Destination): TimelinePage = when (destination) {
    Destination.TIMELINE -> TimelinePage.TIMELINE
    Destination.PHOTOS -> TimelinePage.PHOTOS
    Destination.VIDEOS -> TimelinePage.VIDEOS
    Destination.SCREENSHOTS -> TimelinePage.SCREENSHOTS
    Destination.DOCUMENTS -> TimelinePage.DOCUMENTS
    else -> error("Destination ${destination.name} is not a timeline page")
}
