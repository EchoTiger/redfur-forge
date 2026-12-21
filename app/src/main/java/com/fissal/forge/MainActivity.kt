package com.fissal.forge

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.fissal.forge.auth.ServiceCatalog
import com.fissal.forge.auth.ServiceDescriptor
import com.fissal.forge.domain.model.MediaKind
import com.fissal.forge.domain.model.PipelineSpec
import com.fissal.forge.relay.FissalForgeApiClient
import com.fissal.forge.relay.RelayAuthVault
import com.fissal.forge.ui.ForgeViewModel
import com.fissal.forge.ui.MainTab
import com.fissal.forge.ui.components.AuthRequiredPromptDialog
import com.fissal.forge.ui.components.AuthWebViewDialog
import com.fissal.forge.ui.components.EmojiPresetPickerDialog
import com.fissal.forge.ui.components.WorkflowViewportDock
import com.fissal.forge.ui.screens.FullscreenSampleComparator
import com.fissal.forge.ui.screens.HubScreen
import com.fissal.forge.ui.screens.QueueScreen
import com.fissal.forge.ui.screens.SampleLabScreen
import com.fissal.forge.ui.screens.SettingsScreen
import com.fissal.forge.ui.screens.StudioEditorScreen
import com.fissal.forge.ui.screens.universe.UniverseScreen
import com.fissal.forge.ui.theme.AmberActive
import com.fissal.forge.ui.theme.AnvilGunmetal
import com.fissal.forge.ui.theme.ArcRelayCyan
import com.fissal.forge.ui.theme.CoralError
import com.fissal.forge.ui.theme.CrispWhite
import com.fissal.forge.ui.theme.EmberFlame
import com.fissal.forge.ui.theme.EmeraldSuccess
import com.fissal.forge.ui.theme.FurnaceCard
import com.fissal.forge.ui.theme.MasserCrimson
import com.fissal.forge.ui.theme.MutedSteel
import com.fissal.forge.ui.theme.ObsidianBg
import com.fissal.forge.ui.theme.RedfurForgeTheme
import com.fissal.forge.ui.theme.RelayBevelOutline
import com.fissal.forge.ui.theme.RelaySurface
import com.fissal.forge.ui.theme.SecundaSilver
import com.fissal.forge.ui.theme.SlateOutline
import com.fissal.forge.ui.theme.VolcanicObsidian
import com.fissal.forge.update.AppUpdateManager
import com.fissal.forge.update.AppUpdatePhase
import com.fissal.forge.update.AppUpdateState
import java.util.Locale

class MainActivity : ComponentActivity() {

    private val viewModel: ForgeViewModel by viewModels()
    private val pendingPairLinkState = mutableStateOf<Pair<String, String>?>(null)

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) {
            handleIncomingIntent(intent)
        }

        setContent {
            RedfurForgeTheme {
                val selectedTab by viewModel.selectedTab.collectAsState()
                val isDownloadWorkspaceOpen by viewModel.isDownloadWorkspaceOpen.collectAsState()
                val settings by viewModel.settings.collectAsState()
                val jobs by viewModel.jobs.collectAsState()
                val metrics by viewModel.metrics.collectAsState()
                val urlBatchText by viewModel.urlBatchText.collectAsState()
                val resolvedLinks by viewModel.resolvedLinks.collectAsState()
                val studioSession by viewModel.studioSession.collectAsState()
                val sampleLabSession by viewModel.sampleLabSession.collectAsState()
                val formatPresets by viewModel.formatPresets.collectAsState()
                val ytDlpVersion by viewModel.ytDlpVersion.collectAsState()
                val isUpdatingYtDlp by viewModel.isUpdatingYtDlp.collectAsState()
                val cacheSizeBytes by viewModel.cacheSizeBytes.collectAsState()
                val statusBanner by viewModel.statusBanner.collectAsState()
                val appUpdateState by viewModel.appUpdateState.collectAsState()
                val siteConnections by viewModel.siteConnections.collectAsState()
                val checkingServiceId by viewModel.checkingServiceId.collectAsState()
                val authPrompt by viewModel.authPrompt.collectAsState()
                val deviceCapabilities = viewModel.deviceCapabilities
                val relayConnection by viewModel.relayConnection.collectAsState()
                val relayRuntimeStatus by viewModel.relayRuntimeStatus.collectAsState()
                val universeProjects by viewModel.universeProjects.collectAsState()
                val activeUniverseProjectId by viewModel.activeUniverseProjectId.collectAsState()
                val activeUniverseEntities by viewModel.activeUniverseEntities.collectAsState()
                val activeUniverseShots by viewModel.activeUniverseShots.collectAsState()
                val remoteForgeJobs by viewModel.remoteForgeJobs.collectAsState()
                val activeCopilotThread by viewModel.activeCopilotThread.collectAsState()
                val polishPreview by viewModel.polishPreview.collectAsState()
                val isUniverseBusy by viewModel.isUniverseBusy.collectAsState()
                var pendingSendJobIdToUniverse by remember { mutableStateOf<String?>(null) }

                val snackbarHostState = remember { SnackbarHostState() }

                val permissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission()
                ) { _ -> }

                val unknownSourcesLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.StartActivityForResult()
                ) {
                    if (packageManager.canRequestPackageInstalls()) {
                        when (val action = viewModel.prepareAppUpdateInstall()) {
                            is AppUpdateManager.InstallAction.LaunchInstaller -> {
                                runCatching { startActivity(action.intent) }
                                    .onFailure { viewModel.showBanner("Unable to launch Android installer") }
                            }
                            is AppUpdateManager.InstallAction.MissingApk -> viewModel.showBanner(action.reason)
                            is AppUpdateManager.InstallAction.RequestUnknownSourcesPermission -> Unit
                        }
                    } else {
                        viewModel.showBanner("Allow install permission for Redfur Forge to finish updating")
                    }
                }

                fun launchOrRequestInstall() {
                    when (val action = viewModel.prepareAppUpdateInstall()) {
                        is AppUpdateManager.InstallAction.LaunchInstaller -> {
                            runCatching { startActivity(action.intent) }
                                .onFailure { viewModel.showBanner("Unable to launch Android installer") }
                        }
                        is AppUpdateManager.InstallAction.RequestUnknownSourcesPermission -> {
                            runCatching { unknownSourcesLauncher.launch(action.intent) }
                                .onFailure { viewModel.showBanner("Unable to open install permission settings") }
                        }
                        is AppUpdateManager.InstallAction.MissingApk -> viewModel.showBanner(action.reason)
                    }
                }

                LaunchedEffect(Unit) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        val granted = ContextCompat.checkSelfPermission(
                            this@MainActivity,
                            Manifest.permission.POST_NOTIFICATIONS
                        ) == PackageManager.PERMISSION_GRANTED
                        if (!granted) {
                            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    } else if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) {
                        val granted = ContextCompat.checkSelfPermission(
                            this@MainActivity,
                            Manifest.permission.WRITE_EXTERNAL_STORAGE
                        ) == PackageManager.PERMISSION_GRANTED
                        if (!granted) {
                            permissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                        }
                    }
                }

                LaunchedEffect(statusBanner) {
                    val msg = statusBanner
                    if (!msg.isNullOrBlank()) {
                        snackbarHostState.showSnackbar(msg)
                        viewModel.clearStatusBanner()
                    }
                }

                LaunchedEffect(appUpdateState.phase, appUpdateState.autoInstallWhenDownloaded) {
                    if (appUpdateState.phase == AppUpdatePhase.READY_TO_INSTALL &&
                        appUpdateState.autoInstallWhenDownloaded
                    ) {
                        viewModel.consumeAutoInstallFlag()
                        launchOrRequestInstall()
                    }
                }

                val multiFilePicker = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenMultipleDocuments()
                ) { uris ->
                    if (uris.isNotEmpty()) {
                        uris.forEach { uri ->
                            runCatching {
                                contentResolver.takePersistableUriPermission(
                                    uri,
                                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                                )
                            }
                        }
                        viewModel.openStudioForUris(uris, fromShareIntent = false)
                    }
                }

                val sampleLabFilePicker = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenMultipleDocuments()
                ) { uris ->
                    if (uris.isNotEmpty()) {
                        uris.forEach { uri ->
                            runCatching {
                                contentResolver.takePersistableUriPermission(
                                    uri,
                                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                                )
                            }
                        }
                        viewModel.openSampleLabForUris(uris)
                    }
                }

                var pendingPresetSave by remember {
                    mutableStateOf<Triple<MediaKind, String, PipelineSpec>?>(null)
                }

                var activeAuthWebViewSession by remember {
                    mutableStateOf<Triple<ServiceDescriptor, String?, String?>?>(null)
                }
                var pendingAuthCookieServiceId by rememberSaveable { mutableStateOf<String?>(null) }
                var pendingAuthCookieRetryUrl by rememberSaveable { mutableStateOf<String?>(null) }
                var pendingAuthCookieRetryJobId by rememberSaveable { mutableStateOf<String?>(null) }
                val authCookiesPickerLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument()
                ) { uri ->
                    val serviceId = pendingAuthCookieServiceId
                    val retryUrl = pendingAuthCookieRetryUrl
                    val retryJobId = pendingAuthCookieRetryJobId
                    pendingAuthCookieServiceId = null
                    pendingAuthCookieRetryUrl = null
                    pendingAuthCookieRetryJobId = null
                    val targetService = serviceId?.let { ServiceCatalog.findById(it) }
                    if (uri != null && targetService != null) {
                        viewModel.importCookiesForService(targetService, uri, retryUrl, retryJobId)
                        activeAuthWebViewSession = null
                    }
                }

                val currentSampleLab = sampleLabSession
                val currentStudio = studioSession
                Box(modifier = Modifier.fillMaxSize()) {
                    if (currentSampleLab != null && currentSampleLab.isFullscreenCompareOpen) {
                        FullscreenSampleComparator(
                            probe = currentSampleLab.probe,
                            tabs = currentSampleLab.buildComparatorTabs(),
                            renderedResults = currentSampleLab.renderedResults,
                            activeTabId = currentSampleLab.fullscreenActiveTabId,
                            deviceCapabilities = deviceCapabilities,
                            onSelectTab = viewModel::selectFullscreenComparatorTab,
                            onVote = viewModel::voteSampleLabCandidate,
                            onRemoveCandidate = viewModel::removeSampleLabCandidate,
                            onSaveAsPreset = { _, suggestedName, spec ->
                                pendingPresetSave = Triple(currentSampleLab.probe.mediaKind, suggestedName, spec)
                            },
                            onUseConfigInStudio = viewModel::useSampleCandidateInStudio,
                            onClose = viewModel::closeFullscreenComparator
                        )
                    } else if (currentSampleLab != null) {
                        SampleLabScreen(
                            probe = currentSampleLab.probe,
                            timestampMs = currentSampleLab.timestampMs,
                            includeOriginalFrame = currentSampleLab.includeOriginalFrame,
                            candidates = currentSampleLab.candidates,
                            renderedResults = currentSampleLab.renderedResults,
                            referencePreviewPath = currentSampleLab.referencePreviewPath,
                            isPreparingBaseline = currentSampleLab.isPreparingBaseline,
                            isRenderingSamples = currentSampleLab.isRenderingSamples,
                            baselineError = currentSampleLab.baselineError,
                            presets = formatPresets,
                            onTimestampChange = viewModel::updateSampleLabTimestamp,
                            onRandomTimestamp = viewModel::rollRandomSampleLabTimestamp,
                            onToggleIncludeOriginal = viewModel::setSampleLabIncludeOriginal,
                            onSuggestBestConfig = viewModel::suggestBestSampleConfig,
                            onRenderAll = viewModel::renderAllSampleLabCandidates,
                            onRetryBaseline = viewModel::retrySampleLabBaseline,
                            onOpenFullscreenCompare = viewModel::openFullscreenComparator,
                            onAddCandidate = { viewModel.addSampleLabCandidate() },
                            onApplyPresetAsCandidate = viewModel::addPresetAsSampleLabCandidate,
                            onTogglePresetDefault = viewModel::toggleFormatPresetDefault,
                            onDeletePreset = viewModel::deleteFormatPreset,
                            onOpenSavePresetDialog = { suggestedName, spec ->
                                pendingPresetSave = Triple(currentSampleLab.probe.mediaKind, suggestedName, spec)
                            },
                            onUpdateCandidateDraft = viewModel::updateSampleLabCandidateDraft,
                            onRenderSingleCandidate = viewModel::renderSingleSampleLabCandidate,
                            onRemoveCandidate = viewModel::removeSampleLabCandidate,
                            onVoteCandidate = viewModel::voteSampleLabCandidate,
                            onUseConfigInStudio = viewModel::useSampleCandidateInStudio,
                            onClose = viewModel::closeSampleLab,
                            workflowDock = {
                                WorkflowViewportDock(
                                    resolvedLinks = resolvedLinks,
                                    jobs = jobs,
                                    metrics = metrics,
                                    isUpdatingYtDlp = isUpdatingYtDlp,
                                    onOpenQueueClick = {
                                        viewModel.dismissSampleLabForNavigation()
                                        viewModel.closeStudioSession()
                                        viewModel.selectTab(MainTab.QUEUE)
                                    },
                                    onCancelAll = viewModel::cancelAllJobs,
                                    onRemovePlaylistGroup = viewModel::removePlaylistGroup
                                )
                            }
                        )
                    } else if (currentStudio != null) {
                        StudioEditorScreen(
                            state = currentStudio,
                            jobs = jobs,
                            presets = formatPresets,
                            deviceCapabilities = deviceCapabilities,
                            buildSpecForItem = { probe, cfg, forceCompress ->
                                viewModel.buildPipelineSpecForStudioItem(
                                    probe = probe,
                                    cfg = cfg,
                                    forceCompressSpec = forceCompress
                                )
                            },
                            onUpdate = viewModel::updateStudio,
                            onToggleSection = viewModel::setStudioSectionEnabled,
                            onToggleSamplePreview = viewModel::toggleSamplePreviewComparison,
                            onOpenSampleLab = viewModel::openSampleLabFromStudio,
                            onApplyPreset = viewModel::applyPresetToStudio,
                            onOpenSavePresetDialog = { suggestedName, spec ->
                                pendingPresetSave = Triple(currentStudio.primaryItem.mediaKind, suggestedName, spec)
                            },
                            onTogglePresetDefault = viewModel::toggleFormatPresetDefault,
                            onDeletePreset = viewModel::deleteFormatPreset,
                            onClearInlineWatch = viewModel::clearInlineWatchJobs,
                            onSelectBatchItem = viewModel::selectStudioItem,
                            onApplySameType = viewModel::applyStudioToSameType,
                            onApplyAll = viewModel::applyStudioToAll,
                            onSelectCropPreset = viewModel::selectStudioCropPreset,
                            onExecute = viewModel::enqueueStudioSession,
                            onRunInBackground = viewModel::moveInlineStudioToBackground,
                            onClose = viewModel::closeStudioSession,
                            workflowDock = {
                                WorkflowViewportDock(
                                    resolvedLinks = resolvedLinks,
                                    jobs = jobs,
                                    metrics = metrics,
                                    isUpdatingYtDlp = isUpdatingYtDlp,
                                    onOpenQueueClick = {
                                        viewModel.closeStudioSession()
                                        viewModel.selectTab(MainTab.QUEUE)
                                    },
                                    onCancelAll = viewModel::cancelAllJobs,
                                    onRemovePlaylistGroup = viewModel::removePlaylistGroup
                                )
                            }
                        )
                    } else {
                        Scaffold(
                            containerColor = VolcanicObsidian,
                            snackbarHost = { SnackbarHost(snackbarHostState) },
                            topBar = {
                                TopAppBar(
                                    colors = TopAppBarDefaults.topAppBarColors(containerColor = AnvilGunmetal),
                                    title = {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Image(
                                                painter = painterResource(id = R.drawable.ic_forge_fissal_emblem),
                                                contentDescription = "Forge Fissal emblem",
                                                modifier = Modifier.size(32.dp)
                                            )
                                            Text(
                                                text = when (selectedTab) {
                                                    MainTab.FORGE -> if (isDownloadWorkspaceOpen) "Download Media" else "Redfur Forge"
                                                    MainTab.UNIVERSE -> "Fissal Universe"
                                                    MainTab.QUEUE -> "Activity Queue"
                                                    MainTab.SETTINGS -> "Settings"
                                                },
                                                style = MaterialTheme.typography.headlineSmall,
                                                color = CrispWhite
                                            )
                                        }
                                    }
                                )
                            },
                            bottomBar = {
                                val activeRtxCount = remember(remoteForgeJobs) { remoteForgeJobs.count { it.isActive } }
                                NavigationBar(containerColor = AnvilGunmetal) {
                                    NavigationBarItem(
                                        selected = selectedTab == MainTab.FORGE,
                                        onClick = { viewModel.selectTab(MainTab.FORGE) },
                                        icon = { Icon(Icons.Rounded.AutoAwesome, contentDescription = null) },
                                        label = { Text("Forge") },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = EmberFlame,
                                            selectedTextColor = EmberFlame,
                                            indicatorColor = FurnaceCard,
                                            unselectedIconColor = MutedSteel,
                                            unselectedTextColor = MutedSteel
                                        )
                                    )
                                    NavigationBarItem(
                                        selected = selectedTab == MainTab.UNIVERSE,
                                        onClick = { viewModel.selectTab(MainTab.UNIVERSE) },
                                        icon = {
                                            BadgedBox(
                                                badge = {
                                                    if (activeRtxCount > 0) {
                                                        Badge(
                                                            containerColor = ArcRelayCyan,
                                                            contentColor = ObsidianBg
                                                        ) {
                                                            Text(activeRtxCount.toString())
                                                        }
                                                    }
                                                }
                                            ) {
                                                Icon(Icons.Rounded.Hub, contentDescription = null)
                                            }
                                        },
                                        label = { Text("Universe") },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = ArcRelayCyan,
                                            selectedTextColor = ArcRelayCyan,
                                            indicatorColor = RelaySurface,
                                            unselectedIconColor = MutedSteel,
                                            unselectedTextColor = MutedSteel
                                        )
                                    )
                                    NavigationBarItem(
                                        selected = selectedTab == MainTab.QUEUE,
                                        onClick = { viewModel.selectTab(MainTab.QUEUE) },
                                        icon = {
                                            BadgedBox(
                                                badge = {
                                                    if (metrics.totalActiveJobs > 0) {
                                                        Badge(
                                                            containerColor = MasserCrimson,
                                                            contentColor = ObsidianBg
                                                        ) {
                                                            Text(metrics.totalActiveJobs.toString())
                                                        }
                                                    }
                                                }
                                            ) {
                                                Icon(Icons.AutoMirrored.Rounded.List, contentDescription = null)
                                            }
                                        },
                                        label = { Text("Queue") },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = EmberFlame,
                                            selectedTextColor = EmberFlame,
                                            indicatorColor = FurnaceCard,
                                            unselectedIconColor = MutedSteel,
                                            unselectedTextColor = MutedSteel
                                        )
                                    )
                                    NavigationBarItem(
                                        selected = selectedTab == MainTab.SETTINGS,
                                        onClick = { viewModel.selectTab(MainTab.SETTINGS) },
                                        icon = { Icon(Icons.Rounded.Settings, contentDescription = null) },
                                        label = { Text("Settings") },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = EmberFlame,
                                            selectedTextColor = EmberFlame,
                                            indicatorColor = FurnaceCard,
                                            unselectedIconColor = MutedSteel,
                                            unselectedTextColor = MutedSteel
                                        )
                                    )
                                }
                            }
                        ) { innerPadding ->
                            Column(modifier = Modifier.padding(innerPadding)) {
                                AppUpdateBanner(
                                    updateState = appUpdateState,
                                    dismissedTag = settings.dismissedUpdateTag,
                                    onStartUpdate = { viewModel.startAppUpdate(autoInstallAfter = true) },
                                    onCancelDownload = viewModel::cancelAppUpdate,
                                    onInstallNow = { launchOrRequestInstall() },
                                    onDismiss = { tag -> viewModel.dismissUpdateBanner(tag) }
                                )

                                WorkflowViewportDock(
                                    resolvedLinks = resolvedLinks,
                                    jobs = jobs,
                                    metrics = metrics,
                                    isUpdatingYtDlp = isUpdatingYtDlp,
                                    remoteForgeJobs = remoteForgeJobs,
                                    onOpenQueueClick = { viewModel.selectTab(MainTab.QUEUE) },
                                    onCancelAll = viewModel::cancelAllJobs,
                                    onRemovePlaylistGroup = viewModel::removePlaylistGroup
                                )

                                Box(modifier = Modifier.weight(1f)) {
                                    when (selectedTab) {
                                        MainTab.FORGE -> HubScreen(
                                            isDownloadWorkspaceOpen = isDownloadWorkspaceOpen,
                                            urlBatchText = urlBatchText,
                                            resolvedLinks = resolvedLinks,
                                            metrics = metrics,
                                            settings = settings,
                                            deviceCapabilities = deviceCapabilities,
                                            isUpdatingYtDlp = isUpdatingYtDlp,
                                            onOpenDownloadWorkspace = viewModel::openDownloadWorkspace,
                                            onCloseDownloadWorkspace = viewModel::closeDownloadWorkspace,
                                            onUrlTextChange = { text -> viewModel.updateUrlBatchText(text) },
                                            onPasteClick = viewModel::pasteUrlsFromClipboard,
                                            onToggleChipExpand = viewModel::toggleLinkChipExpanded,
                                            onRetryResolveLink = viewModel::retryResolveLink,
                                            onRemoveChip = viewModel::removeResolvedLink,
                                            onClearAllResolvedLinks = viewModel::clearAllResolvedLinks,
                                            onUpdateChipSettings = viewModel::updateLinkChipSettings,
                                            onTogglePlaylistTrack = viewModel::togglePlaylistTrack,
                                            onSetAllPlaylistTracks = viewModel::setAllPlaylistTracks,
                                            onSetSplitByChapters = viewModel::setSplitByChapters,
                                            onToggleChapterTrack = viewModel::toggleChapterTrack,
                                            onSetAllChapterTracks = viewModel::setAllChapterTracks,
                                            onSetBulkChapterMode = viewModel::setBulkChapterMode,
                                            onToggleChapterTrackModeOverride = viewModel::toggleChapterTrackModeOverride,
                                            onSetChapterTrackAudioFormat = viewModel::setChapterTrackAudioFormat,
                                            onApplyToSameType = viewModel::applySettingsToSameType,
                                            onApplyToSameSite = viewModel::applySettingsToSameSite,
                                            onApplyToAllLinks = viewModel::applySettingsToAllLinks,
                                            onApplyQuickBatchPreset = viewModel::applyQuickBatchPreset,
                                            onQueueBatch = viewModel::queueResolvedBatch,
                                            onPickFilesClick = { multiFilePicker.launch(arrayOf("*/*")) },
                                            onOpenSampleLabPicker = {
                                                sampleLabFilePicker.launch(arrayOf("video/*", "image/*", "*/*"))
                                            },
                                            onPromptSignInForChip = viewModel::promptSignInForChip
                                        )
                                        MainTab.UNIVERSE -> UniverseScreen(
                                            connection = relayConnection,
                                            runtimeStatus = relayRuntimeStatus,
                                            projects = universeProjects,
                                            activeProjectId = activeUniverseProjectId,
                                            entities = activeUniverseEntities,
                                            shots = activeUniverseShots,
                                            remoteJobs = remoteForgeJobs,
                                            copilotThread = activeCopilotThread,
                                            polishPreview = polishPreview,
                                            isBusy = isUniverseBusy,
                                            authBearerToken = viewModel.currentRelayBearerToken(),
                                            assetThumbUrl = viewModel::relayAssetThumbUrl,
                                            assetFileUrl = viewModel::relayAssetFileUrl,
                                            onConnectPairingLink = viewModel::connectRelayViaPairingLink,
                                            onConnectPinLogin = viewModel::connectRelayViaPin,
                                            onSyncNow = { viewModel.syncUniverseNow(probeRtx = true) },
                                            onPollTick = { viewModel.syncUniverseNow(probeRtx = false) },
                                            onSelectProject = viewModel::selectUniverseProject,
                                            onCreateProject = viewModel::createUniverseProject,
                                            onCreateEntity = viewModel::createUniverseEntity,
                                            onSaveEntity = viewModel::saveUniverseEntity,
                                            onEntityRender = viewModel::submitEntityRender,
                                            onComposeShot = viewModel::composeUniverseShot,
                                            onRenderExistingShot = viewModel::renderExistingUniverseShot,
                                            onPolishPrompt = viewModel::polishUniversePrompt,
                                            onDismissPolish = viewModel::dismissPolishPreview,
                                            onSendDirectorMessage = viewModel::sendDirectorMessage,
                                            onExecuteCopilotPlan = viewModel::executeCopilotPlan,
                                            onCancelCopilotPlan = viewModel::cancelCopilotPlan,
                                            onOpenRemoteAssetInLocalStudio = viewModel::openRemoteAssetInLocalStudio,
                                            onCancelRemoteJob = viewModel::cancelRemoteForgeJob
                                        )
                                        MainTab.QUEUE -> QueueScreen(
                                            jobs = jobs,
                                            metrics = metrics,
                                            onCopyJob = viewModel::copyCompletedJobToClipboard,
                                            onShareJob = viewModel::buildShareIntentForJob,
                                            onForgeJob = viewModel::openCompletedJobInStudio,
                                            onForgePlaylistGroup = viewModel::openCompletedGroupInStudio,
                                            onCancelJob = viewModel::cancelJob,
                                            onRetryJob = viewModel::retryJob,
                                            onRemoveJob = viewModel::removeJob,
                                            onCancelPlaylistGroup = viewModel::cancelPlaylistGroup,
                                            onRemovePlaylistGroup = viewModel::removePlaylistGroup,
                                            onRetryPlaylistGroup = viewModel::retryPlaylistGroup,
                                            onCancelAll = viewModel::cancelAllJobs,
                                            onClearFinished = viewModel::clearFinishedJobs,
                                            isRelayConnected = relayConnection != null,
                                            onSendJobToUniverse = { jobId -> pendingSendJobIdToUniverse = jobId }
                                        )
                                        MainTab.SETTINGS -> SettingsScreen(
                                            settings = settings,
                                            ytDlpVersion = ytDlpVersion,
                                            isUpdatingYtDlp = isUpdatingYtDlp,
                                            cacheSizeBytes = cacheSizeBytes,
                                            appUpdateState = appUpdateState,
                                            deviceCapabilities = deviceCapabilities,
                                            siteConnections = siteConnections,
                                            checkingServiceId = checkingServiceId,
                                            onCheckAppUpdate = viewModel::checkForAppUpdates,
                                            onStartAppUpdate = { viewModel.startAppUpdate(autoInstallAfter = true) },
                                            onCancelAppUpdate = viewModel::cancelAppUpdate,
                                            onInstallAppUpdate = { launchOrRequestInstall() },
                                            onCaptureWebViewSession = { service, ua, visitedUrls ->
                                                viewModel.completeWebViewSignIn(service, ua, visitedUrls)
                                            },
                                            onImportCookiesTxt = { service, uri ->
                                                viewModel.importCookiesForService(service, uri)
                                            },
                                            onCheckSiteConnection = viewModel::checkSiteConnection,
                                            onRemoveSiteConnection = viewModel::removeSiteConnection,
                                            onUpdateSettings = viewModel::updateSettings,
                                            onUpdateYtDlp = viewModel::updateYtDlp,
                                            onClearCache = viewModel::clearCache,
                                            relayConnection = relayConnection,
                                            onOpenRelaySetup = { viewModel.selectTab(MainTab.UNIVERSE) },
                                            onDisconnectRelay = viewModel::disconnectRelay
                                        )
                                    }
                                }
                            }
                        }

                        pendingSendJobIdToUniverse?.let { targetJobId ->
                            val writableProjects = universeProjects.filter { it.canEdit }
                            AlertDialog(
                                onDismissRequest = { pendingSendJobIdToUniverse = null },
                                title = { Text("Send File to Fissal Universe") },
                                text = {
                                    Column(
                                        modifier = Modifier.verticalScroll(rememberScrollState()),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        if (writableProjects.isEmpty()) {
                                            Text("No writable Universes yet. Open the Universe tab to sync or create one first.")
                                        } else {
                                            Text("Choose the destination Universe project:")
                                            writableProjects.forEach { proj ->
                                                OutlinedButton(
                                                    onClick = {
                                                        viewModel.sendCompletedJobToUniverse(targetJobId, proj.id, null, null)
                                                        pendingSendJobIdToUniverse = null
                                                    },
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    Text(proj.name)
                                                }
                                            }
                                        }
                                    }
                                },
                                confirmButton = {},
                                dismissButton = {
                                    TextButton(onClick = { pendingSendJobIdToUniverse = null }) { Text("Cancel") }
                                }
                            )
                        }

                        pendingPairLinkState.value?.let { (targetBase, token) ->
                            AlertDialog(
                                onDismissRequest = { pendingPairLinkState.value = null },
                                title = { Text("Confirm Relay Pairing") },
                                text = {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text("Pair Redfur Forge with:")
                                        Text(targetBase, color = ArcRelayCyan)
                                        if (relayConnection != null) {
                                            Text(
                                                "Warning: this will replace your existing session (${relayConnection?.displayName} on ${relayConnection?.baseUrl}).",
                                                color = AmberActive
                                            )
                                        }
                                    }
                                },
                                confirmButton = {
                                    Button(onClick = {
                                        pendingPairLinkState.value = null
                                        viewModel.connectRelayViaPairingLink(targetBase, token)
                                    }) { Text("Pair Device") }
                                },
                                dismissButton = {
                                    TextButton(onClick = { pendingPairLinkState.value = null }) { Text("Cancel") }
                                }
                            )
                        }

                        if (authPrompt != null && activeAuthWebViewSession == null) {
                            val currentPrompt = authPrompt!!
                            AuthRequiredPromptDialog(
                                service = currentPrompt.service,
                                targetUrl = currentPrompt.targetUrl,
                                reason = currentPrompt.reason,
                                isPaywallOrSubscription = currentPrompt.isPaywallOrSubscription,
                                onDismiss = viewModel::dismissAuthPrompt,
                                onSignInWebView = { resolvedService ->
                                    activeAuthWebViewSession = Triple(
                                        resolvedService,
                                        currentPrompt.retryCleanUrl,
                                        currentPrompt.retryJobId
                                    )
                                },
                                onImportCookiesTxt = { resolvedService ->
                                    pendingAuthCookieServiceId = resolvedService.id
                                    pendingAuthCookieRetryUrl = currentPrompt.retryCleanUrl
                                    pendingAuthCookieRetryJobId = currentPrompt.retryJobId
                                    authCookiesPickerLauncher.launch(arrayOf("text/plain", "text/*", "*/*"))
                                },
                                onOpenExternalApp = { targetUrl ->
                                    val parsed = runCatching { Uri.parse(targetUrl) }.getOrNull()
                                    val scheme = parsed?.scheme?.lowercase(Locale.US)
                                    if (parsed != null && (scheme == "http" || scheme == "https")) {
                                        runCatching {
                                            startActivity(Intent(Intent.ACTION_VIEW, parsed))
                                        }.onFailure {
                                            Toast.makeText(this@MainActivity, "No app installed to open link", Toast.LENGTH_SHORT).show()
                                        }
                                    } else {
                                        Toast.makeText(this@MainActivity, "Blocked unsupported link scheme", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            )
                        }

                        activeAuthWebViewSession?.let { (service, retryUrl, retryJobId) ->
                            AuthWebViewDialog(
                                service = service,
                                onDismiss = { activeAuthWebViewSession = null },
                                onCaptureSession = { resolvedService, ua, visitedUrls ->
                                    activeAuthWebViewSession = null
                                    viewModel.completeWebViewSignIn(resolvedService, ua, visitedUrls, retryUrl, retryJobId)
                                },
                                onImportCookiesClick = { resolvedService ->
                                    pendingAuthCookieServiceId = resolvedService.id
                                    pendingAuthCookieRetryUrl = retryUrl
                                    pendingAuthCookieRetryJobId = retryJobId
                                    authCookiesPickerLauncher.launch(arrayOf("text/plain", "text/*", "*/*"))
                                }
                            )
                        }
                    }

                    if (currentSampleLab != null || currentStudio != null) {
                        SnackbarHost(
                            hostState = snackbarHostState,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .navigationBarsPadding()
                                .padding(horizontal = 12.dp, vertical = 12.dp)
                        )
                    }

                    pendingPresetSave?.let { (mediaKind, suggestedName, specToSave) ->
                        EmojiPresetPickerDialog(
                            mediaKind = mediaKind,
                            spec = specToSave,
                            initialName = suggestedName,
                            onDismiss = { pendingPresetSave = null },
                            onConfirm = { emoji, name, isDefaultForKind ->
                                viewModel.saveFormatPreset(
                                    mediaKind = mediaKind,
                                    spec = specToSave,
                                    emoji = emoji,
                                    name = name,
                                    isDefaultForKind = isDefaultForKind
                                )
                                pendingPresetSave = null
                            }
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        when (intent.action) {
            Intent.ACTION_VIEW -> {
                val dataUri = intent.data
                if (dataUri != null &&
                    dataUri.scheme.equals("redfurforge", ignoreCase = true) &&
                    dataUri.host.equals("pair", ignoreCase = true)
                ) {
                    val parsed = FissalForgeApiClient.parsePairingInput(
                        dataUri.toString(),
                        RelayAuthVault.DEFAULT_FORGE_BASE_URL
                    )
                    intent.data = null
                    viewModel.dismissSampleLabForNavigation()
                    viewModel.closeStudioSession()
                    viewModel.selectTab(MainTab.UNIVERSE)
                    if (parsed.second.isNotBlank() && FissalForgeApiClient.isTrustedRelayBaseUrl(parsed.first)) {
                        pendingPairLinkState.value = parsed
                    } else {
                        viewModel.showBanner("Pairing link was invalid, used insecure HTTP, or missed its token.")
                    }
                }
            }
            Intent.ACTION_SEND -> {
                val streamUri = extractStreamUri(intent)
                val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)
                if (streamUri != null) {
                    viewModel.openStudioForUris(listOf(streamUri), fromShareIntent = true)
                } else if (!sharedText.isNullOrBlank()) {
                    viewModel.dismissSampleLabForNavigation()
                    viewModel.closeStudioSession()
                    viewModel.openDownloadWorkspace()
                    viewModel.updateUrlBatchText(sharedText, immediate = true)
                    viewModel.selectTab(MainTab.FORGE)
                }
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                val uris = extractStreamUriList(intent)
                if (uris.isNotEmpty()) {
                    viewModel.openStudioForUris(uris, fromShareIntent = true)
                }
            }
        }
    }

    private fun extractStreamUri(intent: Intent): Uri? {
        val extra = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_STREAM)
        }
        if (extra != null) return extra
        val clip = intent.clipData ?: return null
        for (i in 0 until clip.itemCount) {
            clip.getItemAt(i)?.uri?.let { return it }
        }
        return null
    }

    private fun extractStreamUriList(intent: Intent): List<Uri> {
        val extras = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java) ?: emptyList()
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM) ?: emptyList()
        }
        if (extras.isNotEmpty()) return extras
        val clip = intent.clipData ?: return emptyList()
        val result = ArrayList<Uri>(clip.itemCount)
        for (i in 0 until clip.itemCount) {
            clip.getItemAt(i)?.uri?.let { result += it }
        }
        return result
    }
}

@Composable
private fun AppUpdateBanner(
    updateState: AppUpdateState,
    dismissedTag: String,
    onStartUpdate: () -> Unit,
    onCancelDownload: () -> Unit,
    onInstallNow: () -> Unit,
    onDismiss: (String) -> Unit
) {
    val release = updateState.release
    val visible = when (updateState.phase) {
        AppUpdatePhase.AVAILABLE -> release != null && dismissedTag != release.tagName
        AppUpdatePhase.DOWNLOADING,
        AppUpdatePhase.READY_TO_INSTALL,
        AppUpdatePhase.NEEDS_INSTALL_PERMISSION -> true
        else -> false
    }

    AnimatedVisibility(visible = visible) {
        Surface(
            color = RelaySurface,
            border = BorderStroke(1.dp, ArcRelayCyan.copy(alpha = 0.55f)),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SystemUpdate,
                        contentDescription = null,
                        tint = when (updateState.phase) {
                            AppUpdatePhase.READY_TO_INSTALL -> EmeraldSuccess
                            AppUpdatePhase.DOWNLOADING, AppUpdatePhase.NEEDS_INSTALL_PERMISSION -> AmberActive
                            else -> MasserCrimson
                        },
                        modifier = Modifier.size(20.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = when (updateState.phase) {
                                AppUpdatePhase.AVAILABLE -> "Update ${release?.tagName.orEmpty()} available"
                                AppUpdatePhase.DOWNLOADING -> "Downloading ${release?.tagName.orEmpty()}"
                                AppUpdatePhase.READY_TO_INSTALL -> "${release?.tagName.orEmpty()} ready to install"
                                AppUpdatePhase.NEEDS_INSTALL_PERMISSION -> "Permission needed for ${release?.tagName.orEmpty()}"
                                else -> ""
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = CrispWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val detail = when (updateState.phase) {
                            AppUpdatePhase.DOWNLOADING -> {
                                val dlMb = updateState.downloadedBytes / (1024.0 * 1024.0)
                                val totMb = updateState.totalBytes / (1024.0 * 1024.0)
                                if (updateState.totalBytes > 0L) {
                                    String.format(Locale.US, "%.1f / %.1f MB", dlMb, totMb)
                                } else {
                                    String.format(Locale.US, "%.1f MB", dlMb)
                                }
                            }
                            AppUpdatePhase.READY_TO_INSTALL -> if (updateState.isSha256Verified) {
                                "Verified SHA-256 • Tap to apply"
                            } else {
                                "Update APK staged • Tap to apply"
                            }
                            AppUpdatePhase.NEEDS_INSTALL_PERMISSION -> "Allow installs from Redfur Forge"
                            else -> release?.selectedAsset?.name ?: "GitHub Release"
                        }
                        Text(
                            text = detail,
                            style = MaterialTheme.typography.labelSmall,
                            color = SecundaSilver,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    when (updateState.phase) {
                        AppUpdatePhase.AVAILABLE -> {
                            Button(
                                onClick = onStartUpdate,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = ArcRelayCyan, contentColor = ObsidianBg)
                            ) {
                                Text("Update", style = MaterialTheme.typography.labelMedium)
                            }
                            if (release != null) {
                                IconButton(
                                    onClick = { onDismiss(release.tagName) },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.Close,
                                        contentDescription = "Dismiss update banner",
                                        tint = MutedSteel,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                        AppUpdatePhase.DOWNLOADING -> {
                            OutlinedButton(
                                onClick = onCancelDownload,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                border = BorderStroke(1.dp, SlateOutline)
                            ) {
                                Text("Cancel", style = MaterialTheme.typography.labelMedium, color = CoralError)
                            }
                        }
                        AppUpdatePhase.READY_TO_INSTALL, AppUpdatePhase.NEEDS_INSTALL_PERMISSION -> {
                            Button(
                                onClick = onInstallNow,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldSuccess, contentColor = ObsidianBg)
                            ) {
                                Text(
                                    if (updateState.phase == AppUpdatePhase.NEEDS_INSTALL_PERMISSION) "Allow"
                                    else "Install",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                        else -> Unit
                    }
                }

                if (updateState.phase == AppUpdatePhase.DOWNLOADING) {
                    LinearProgressIndicator(
                        progress = { updateState.progress.coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp)),
                        color = ArcRelayCyan,
                        trackColor = RelayBevelOutline
                    )
                }
            }
        }
    }
}
