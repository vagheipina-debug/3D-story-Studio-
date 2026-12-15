package com.example.ui

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.CropFree
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Face
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.GridOn
import androidx.compose.material.icons.outlined.Landscape
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.MovieFilter
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.outlined.ViewTimeline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.model.AudioCategory
import com.example.ui.screens.AudioStudioScreen
import com.example.ui.screens.CharacterCreatorScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.SceneLibraryScreen
import com.example.ui.screens.ScriptEditorScreen
import com.example.ui.screens.SettingsAndSubtitlesScreen
import com.example.ui.screens.StudioWorkspaceScreen
import com.example.ui.screens.TimelineEditorScreen
import com.example.ui.screens.VideoExportScreen
import com.example.ui.theme.StudioAccentPrimary
import com.example.ui.theme.StudioBgPrimary
import com.example.ui.theme.StudioBgSecondary
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioBorderStrong
import com.example.ui.theme.StudioElevatedPanel
import com.example.ui.theme.StudioError
import com.example.ui.theme.StudioGradientBlueStart
import com.example.ui.theme.StudioGradientIndigoEnd
import com.example.ui.theme.StudioSuccess
import com.example.ui.theme.StudioTextPrimary
import com.example.ui.theme.StudioTextSecondary
import com.example.ui.theme.StudioWarning
import com.example.viewmodel.SaveStatus
import com.example.viewmodel.StudioBannerError
import com.example.viewmodel.StudioDestination
import com.example.viewmodel.StudioUiState
import com.example.viewmodel.StudioViewModel
import java.io.File

private data class StudioNavTab(
    val dest: StudioDestination,
    val label: String,
    val icon: ImageVector
)

private val STUDIO_NAV_TABS = listOf(
    StudioNavTab(StudioDestination.STUDIO, "Studio", Icons.Outlined.Videocam),
    StudioNavTab(StudioDestination.SCENES, "Scene", Icons.Outlined.Landscape),
    StudioNavTab(StudioDestination.CHARACTERS, "Actors", Icons.Outlined.Face),
    StudioNavTab(StudioDestination.SCRIPT, "Script", Icons.Outlined.Description),
    StudioNavTab(StudioDestination.TIMELINE, "Timeline", Icons.Outlined.ViewTimeline),
    StudioNavTab(StudioDestination.AUDIO, "Audio", Icons.Outlined.GraphicEq)
)

@Composable
fun StoryStudioApp(viewModel: StudioViewModel = viewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var pendingAudioCategory by remember { mutableStateOf(AudioCategory.VOICE) }
    var pendingVoiceCharacterId by remember { mutableStateOf<String?>(null) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                viewModel.pausePlayback()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val audioPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        val targetCharId = pendingVoiceCharacterId
        pendingVoiceCharacterId = null
        if (uri != null) {
            viewModel.importAudioFile(uri, pendingAudioCategory, assignToCharacterId = targetCharId)
        }
    }

    val backupImportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.importProjectBackup(uri)
    }

    fun shareFile(file: File, mimeType: String) {
        runCatching {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Share ${file.name}"))
        }.onFailure {
            viewModel.showToast("Could not open share sheet for ${file.name}")
        }
    }

    // Back handling for secondary studio screens
    BackHandler(enabled = state.destination != StudioDestination.DASHBOARD) {
        when {
            state.fullscreenViewport -> viewModel.toggleFullscreen()
            state.destination == StudioDestination.STUDIO -> viewModel.navigateTo(StudioDestination.DASHBOARD)
            else -> viewModel.navigateTo(StudioDestination.STUDIO)
        }
    }

    val evaluatedFrame = remember(
        state.activeProject,
        state.playbackTimeSec,
        state.selectedCharacterId,
        state.showGrid,
        state.manualCameraOverride
    ) {
        viewModel.evaluateCurrentFrame()
    }

    Box(modifier = Modifier.fillMaxSize().background(StudioBgPrimary)) {
        if (state.destination == StudioDestination.DASHBOARD || state.activeProject == null) {
            Scaffold(
                containerColor = StudioBgPrimary,
                contentWindowInsets = WindowInsets.safeDrawing
            ) { innerPadding ->
                DashboardScreen(
                    projects = state.projects,
                    onOpenProject = { viewModel.openProject(it) },
                    onCreateFromTemplate = { viewModel.createFromTemplate(it) },
                    onCreateFromAi = { preview, createNewIds -> viewModel.createProjectFromAiImport(preview, createNewIds) },
                    onNotify = { viewModel.showToast(it) },
                    onImportProject = { backupImportLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                    onDuplicateProject = { viewModel.duplicateProject(it) },
                    onRenameProject = { proj, name -> viewModel.renameProject(proj, name) },
                    onDeleteProject = { viewModel.deleteProject(it) },
                    modifier = Modifier.padding(innerPadding)
                )
            }
        } else {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useNavRail = maxWidth >= 780.dp && !state.fullscreenViewport

                if (useNavRail) {
                    Row(modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                        NavigationRail(
                            containerColor = StudioBgSecondary,
                            contentColor = StudioTextPrimary
                        ) {
                            STUDIO_NAV_TABS.forEach { tab ->
                                val selected = state.destination == tab.dest
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { viewModel.navigateTo(tab.dest) },
                                    icon = { Icon(tab.icon, contentDescription = tab.label) },
                                    label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = StudioAccentPrimary,
                                        selectedTextColor = StudioAccentPrimary,
                                        unselectedIconColor = StudioTextSecondary,
                                        unselectedTextColor = StudioTextSecondary,
                                        indicatorColor = StudioAccentPrimary.copy(alpha = 0.16f)
                                    )
                                )
                            }
                            Spacer(Modifier.weight(1f))
                            NavigationRailItem(
                                selected = state.destination == StudioDestination.SETTINGS,
                                onClick = { viewModel.navigateTo(StudioDestination.SETTINGS) },
                                icon = { Icon(Icons.Outlined.Settings, contentDescription = "Settings") },
                                label = { Text("Settings", style = MaterialTheme.typography.labelSmall) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = StudioAccentPrimary,
                                    selectedTextColor = StudioAccentPrimary,
                                    unselectedIconColor = StudioTextSecondary,
                                    unselectedTextColor = StudioTextSecondary,
                                    indicatorColor = StudioAccentPrimary.copy(alpha = 0.16f)
                                )
                            )
                        }
                        Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                            StudioTopToolbar(state, viewModel)
                            ActiveStudioContent(
                                state = state,
                                evaluatedFrame = evaluatedFrame,
                                viewModel = viewModel,
                                onUploadAudio = { cat ->
                                    pendingAudioCategory = cat
                                    pendingVoiceCharacterId = null
                                    audioPickerLauncher.launch(arrayOf("audio/*"))
                                },
                                onUploadCharacterVoice = { charId ->
                                    pendingAudioCategory = AudioCategory.VOICE
                                    pendingVoiceCharacterId = charId
                                    audioPickerLauncher.launch(arrayOf("audio/*"))
                                },
                                onImportBackup = { backupImportLauncher.launch(arrayOf("application/json", "*/*")) },
                                onShareFile = { file, mime -> shareFile(file, mime) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                } else {
                    Scaffold(
                        containerColor = StudioBgPrimary,
                        contentWindowInsets = WindowInsets.safeDrawing,
                        topBar = {
                            if (!state.fullscreenViewport) {
                                StudioTopToolbar(state, viewModel)
                            }
                        },
                        bottomBar = {
                            if (!state.fullscreenViewport) {
                                StudioBottomNavigationBar(
                                    activeDestination = state.destination,
                                    onSelectDestination = { viewModel.navigateTo(it) }
                                )
                            }
                        }
                    ) { innerPadding ->
                        ActiveStudioContent(
                            state = state,
                            evaluatedFrame = evaluatedFrame,
                            viewModel = viewModel,
                            onUploadAudio = { cat ->
                                pendingAudioCategory = cat
                                pendingVoiceCharacterId = null
                                audioPickerLauncher.launch(arrayOf("audio/*"))
                            },
                            onUploadCharacterVoice = { charId ->
                                pendingAudioCategory = AudioCategory.VOICE
                                pendingVoiceCharacterId = charId
                                audioPickerLauncher.launch(arrayOf("audio/*"))
                            },
                            onImportBackup = { backupImportLauncher.launch(arrayOf("application/json", "*/*")) },
                            onShareFile = { file, mime -> shareFile(file, mime) },
                            modifier = Modifier.padding(innerPadding)
                        )
                    }
                }
            }
        }

        // Actionable Error Banner (Save, Gallery, Audio Import, Backup)
        AnimatedVisibility(
            visible = state.bannerError != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 60.dp, start = 14.dp, end = 14.dp)
        ) {
            state.bannerError?.let { err ->
                StudioErrorAlertBanner(
                    error = err,
                    onRetry = { viewModel.executeBannerRetry() },
                    onDismiss = { viewModel.dismissBannerError() }
                )
            }
        }

        // Studio Toast Notification Banner
        AnimatedVisibility(
            visible = state.toastMessage != null && state.bannerError == null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 56.dp, start = 20.dp, end = 20.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = StudioElevatedPanel,
                border = BorderStroke(1.dp, StudioAccentPrimary.copy(alpha = 0.55f)),
                shadowElevation = 8.dp
            ) {
                Text(
                    text = state.toastMessage ?: "",
                    style = MaterialTheme.typography.bodySmall,
                    color = StudioTextPrimary,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                )
            }
        }
    }
}

@Composable
private fun StudioErrorAlertBanner(
    error: StudioBannerError,
    onRetry: () -> Unit,
    onDismiss: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = StudioElevatedPanel,
        border = BorderStroke(1.2.dp, StudioError),
        shadowElevation = 10.dp,
        modifier = Modifier.fillMaxWidth().testTag("studio_error_banner")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.ErrorOutline,
                contentDescription = null,
                tint = StudioError,
                modifier = Modifier.size(22.dp)
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = error.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = StudioTextPrimary,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = error.detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = StudioTextSecondary
                )
            }
            if (error.retryAction != null) {
                TextButton(
                    onClick = onRetry,
                    modifier = Modifier.testTag("error_banner_retry")
                ) {
                    Text(stringResource(R.string.action_retry), color = StudioAccentPrimary, fontWeight = FontWeight.Bold)
                }
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.size(40.dp).testTag("error_banner_dismiss")
            ) {
                Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.action_dismiss), tint = StudioTextSecondary, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun StudioBottomNavigationBar(
    activeDestination: StudioDestination,
    onSelectDestination: (StudioDestination) -> Unit
) {
    Surface(
        color = StudioBgSecondary,
        shadowElevation = 10.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(Brush.horizontalGradient(listOf(StudioBorder, StudioBorderStrong, StudioBorder)))
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .height(62.dp)
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                STUDIO_NAV_TABS.forEach { tab ->
                    val selected = activeDestination == tab.dest
                    val pillBg by animateColorAsState(
                        targetValue = if (selected) StudioAccentPrimary.copy(alpha = 0.22f) else Color.Transparent,
                        animationSpec = tween(180),
                        label = "nav_pill"
                    )
                    val tintColor by animateColorAsState(
                        targetValue = if (selected) StudioAccentPrimary else StudioTextSecondary,
                        animationSpec = tween(180),
                        label = "nav_tint"
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onSelectDestination(tab.dest) }
                            .testTag("nav_${tab.dest.name.lowercase()}"),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .height(2.5.dp)
                                .width(20.dp)
                                .clip(CircleShape)
                                .background(if (selected) StudioAccentPrimary else Color.Transparent)
                        )
                        Spacer(Modifier.height(3.dp))
                        Box(
                            modifier = Modifier
                                .height(28.dp)
                                .width(44.dp)
                                .background(
                                    color = pillBg,
                                    shape = RoundedCornerShape(14.dp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = tab.icon,
                                contentDescription = tab.label,
                                tint = tintColor,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.5.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                letterSpacing = (-0.2).sp
                            ),
                            color = tintColor,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Visible
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StudioTopToolbar(
    state: StudioUiState,
    viewModel: StudioViewModel
) {
    val project = state.activeProject ?: return
    var moreMenuExpanded by remember { mutableStateOf(false) }

    val statusColor = when (state.saveStatus) {
        SaveStatus.SAVED -> StudioSuccess
        SaveStatus.SAVING -> StudioWarning
        SaveStatus.FAILED -> StudioError
    }
    val statusText = when (state.saveStatus) {
        SaveStatus.SAVED -> stringResource(R.string.status_saved)
        SaveStatus.SAVING -> stringResource(R.string.status_saving)
        SaveStatus.FAILED -> stringResource(R.string.status_save_failed)
    }

    Surface(
        color = StudioBgSecondary,
        shadowElevation = 4.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 4.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                IconButton(
                    onClick = { viewModel.navigateTo(StudioDestination.DASHBOARD) },
                    modifier = Modifier.size(44.dp).testTag("toolbar_back_dashboard")
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back to dashboard",
                        tint = StudioTextPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 4.dp)
                        .clickable(enabled = state.saveStatus == SaveStatus.FAILED) { viewModel.saveNow() }
                ) {
                    Text(
                        text = project.name,
                        style = MaterialTheme.typography.titleSmall.copy(fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold),
                        color = StudioTextPrimary,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(statusColor)
                        )
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.labelSmall,
                            color = statusColor,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

            IconButton(
                onClick = { viewModel.undo() },
                enabled = state.canUndo,
                modifier = Modifier.size(40.dp).testTag("toolbar_undo")
            ) {
                Icon(
                    Icons.AutoMirrored.Outlined.Undo,
                    contentDescription = "Undo",
                    tint = if (state.canUndo) StudioTextPrimary else StudioTextSecondary.copy(alpha = 0.45f),
                    modifier = Modifier.size(20.dp)
                )
            }
            IconButton(
                onClick = { viewModel.redo() },
                enabled = state.canRedo,
                modifier = Modifier.size(40.dp).testTag("toolbar_redo")
            ) {
                Icon(
                    Icons.AutoMirrored.Outlined.Redo,
                    contentDescription = "Redo",
                    tint = if (state.canRedo) StudioTextPrimary else StudioTextSecondary.copy(alpha = 0.45f),
                    modifier = Modifier.size(20.dp)
                )
            }

            Box {
                IconButton(
                    onClick = { moreMenuExpanded = true },
                    modifier = Modifier.size(40.dp).testTag("toolbar_more_menu")
                ) {
                    Icon(
                        Icons.Outlined.MoreVert,
                        contentDescription = "More project options",
                        tint = if (state.saveStatus == SaveStatus.FAILED) StudioError else StudioTextPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                DropdownMenu(
                    expanded = moreMenuExpanded,
                    onDismissRequest = { moreMenuExpanded = false },
                    containerColor = StudioElevatedPanel
                ) {
                    DropdownMenuItem(
                        text = { Text("Save Project", color = StudioTextPrimary) },
                        leadingIcon = {
                            Icon(
                                Icons.Outlined.Save,
                                contentDescription = null,
                                tint = if (state.saveStatus == SaveStatus.FAILED) StudioError else StudioAccentPrimary
                            )
                        },
                        onClick = {
                            moreMenuExpanded = false
                            viewModel.saveNow()
                        },
                        modifier = Modifier.testTag("toolbar_save")
                    )
                    DropdownMenuItem(
                        text = { Text("Save Copy (Duplicate)", color = StudioTextPrimary) },
                        leadingIcon = {
                            Icon(Icons.Outlined.ContentCopy, contentDescription = null, tint = StudioTextSecondary)
                        },
                        onClick = {
                            moreMenuExpanded = false
                            viewModel.duplicateActiveProject()
                        }
                    )
                    HorizontalDivider(color = StudioBorder)
                    DropdownMenuItem(
                        text = {
                            Text(
                                if (state.showSafeArea) "Hide Safe-Zone Guide" else "Show Safe-Zone Guide",
                                color = StudioTextPrimary
                            )
                        },
                        leadingIcon = {
                            Icon(Icons.Outlined.CropFree, contentDescription = null, tint = StudioTextSecondary)
                        },
                        onClick = {
                            moreMenuExpanded = false
                            viewModel.toggleSafeArea()
                        }
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                if (state.showGrid) "Hide Floor Grid" else "Show Floor Grid",
                                color = StudioTextPrimary
                            )
                        },
                        leadingIcon = {
                            Icon(Icons.Outlined.GridOn, contentDescription = null, tint = StudioTextSecondary)
                        },
                        onClick = {
                            moreMenuExpanded = false
                            viewModel.toggleGrid()
                        }
                    )
                    HorizontalDivider(color = StudioBorder)
                    DropdownMenuItem(
                        text = { Text("Project & Subtitle Settings", color = StudioTextPrimary) },
                        leadingIcon = {
                            Icon(
                                Icons.Outlined.Settings,
                                contentDescription = null,
                                tint = if (state.destination == StudioDestination.SETTINGS) StudioAccentPrimary else StudioTextSecondary
                            )
                        },
                        onClick = {
                            moreMenuExpanded = false
                            viewModel.navigateTo(StudioDestination.SETTINGS)
                        },
                        modifier = Modifier.testTag("toolbar_settings")
                    )
                }
            }

                Box(
                    modifier = Modifier
                        .height(36.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(Brush.horizontalGradient(listOf(StudioGradientBlueStart, StudioGradientIndigoEnd)))
                        .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(9.dp))
                        .clickable { viewModel.navigateTo(StudioDestination.EXPORT) }
                        .padding(horizontal = 12.dp)
                        .testTag("toolbar_export_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(Icons.Outlined.MovieFilter, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                        Text(
                            text = "Export",
                            color = Color.White,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
                Spacer(Modifier.width(4.dp))
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(Brush.horizontalGradient(listOf(StudioBorder, StudioBorderStrong, StudioBorder)))
            )
        }
    }
}

@Composable
private fun ActiveStudioContent(
    state: StudioUiState,
    evaluatedFrame: com.example.engine3d.EvaluatedSceneFrame?,
    viewModel: StudioViewModel,
    onUploadAudio: (AudioCategory) -> Unit,
    onUploadCharacterVoice: (String) -> Unit,
    onImportBackup: () -> Unit,
    onShareFile: (File, String) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.fillMaxSize()) {
        when (state.destination) {
            StudioDestination.STUDIO -> StudioWorkspaceScreen(state, evaluatedFrame, viewModel)
            StudioDestination.SCENES -> SceneLibraryScreen(state, viewModel)
            StudioDestination.CHARACTERS -> CharacterCreatorScreen(state, viewModel, onUploadCharacterVoice)
            StudioDestination.SCRIPT -> ScriptEditorScreen(state, evaluatedFrame, viewModel)
            StudioDestination.TIMELINE -> TimelineEditorScreen(state, evaluatedFrame, viewModel)
            StudioDestination.AUDIO -> AudioStudioScreen(state, viewModel, onUploadAudio, onUploadCharacterVoice)
            StudioDestination.EXPORT -> VideoExportScreen(
                state = state,
                viewModel = viewModel,
                onShareVideoFile = { file -> onShareFile(file, "video/mp4") }
            )
            StudioDestination.SETTINGS -> SettingsAndSubtitlesScreen(
                state = state,
                viewModel = viewModel,
                onImportBackup = onImportBackup,
                onShareBackupFile = { file -> onShareFile(file, "application/json") }
            )
            StudioDestination.DASHBOARD -> Unit
        }
    }
}
