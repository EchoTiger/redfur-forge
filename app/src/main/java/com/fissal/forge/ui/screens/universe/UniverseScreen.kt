package com.fissal.forge.ui.screens.universe

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.ui.platform.LocalLifecycleOwner
import java.net.URI
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.fissal.forge.data.local.CachedEntityEntity
import com.fissal.forge.data.local.CachedProjectEntity
import com.fissal.forge.data.local.CachedShotEntity
import com.fissal.forge.data.local.RemoteForgeJobEntity
import com.fissal.forge.data.local.UniverseSyncState
import com.fissal.forge.relay.CopilotThreadDto
import com.fissal.forge.relay.PolishPromptResponseDto
import com.fissal.forge.relay.RelayAuthVault
import com.fissal.forge.relay.RelayConnectionSummary
import com.fissal.forge.relay.RelayRuntimeStatus
import com.fissal.forge.relay.VisualBibleDto
import com.fissal.forge.relay.VoiceProfileDto
import com.fissal.forge.ui.theme.AmberActive
import com.fissal.forge.ui.theme.AnvilGunmetal
import com.fissal.forge.ui.theme.ArcRelayCyan
import com.fissal.forge.ui.theme.CoralError
import com.fissal.forge.ui.theme.CrispWhite
import com.fissal.forge.ui.theme.EmberFlame
import com.fissal.forge.ui.theme.EmeraldSuccess
import com.fissal.forge.ui.theme.FurnaceCard
import com.fissal.forge.ui.theme.MutedSteel
import com.fissal.forge.ui.theme.ObsidianBg
import com.fissal.forge.ui.theme.RelaySurface
import com.fissal.forge.ui.theme.SecundaSilver
import com.fissal.forge.ui.theme.SlateCard
import com.fissal.forge.ui.theme.SlateOutline
import com.fissal.forge.ui.theme.SlateSurface
import com.fissal.forge.ui.theme.TaskConvertViolet
import com.fissal.forge.ui.theme.VolcanicObsidian
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json

private enum class ProjectSection(val label: String) {
    ENTITIES("Entities"),
    SHOTS("Shot Composer"),
    COPILOT("Fissal Director")
}

private val bibleJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UniverseScreen(
    connection: RelayConnectionSummary?,
    runtimeStatus: RelayRuntimeStatus,
    projects: List<CachedProjectEntity>,
    activeProjectId: String?,
    entities: List<CachedEntityEntity>,
    shots: List<CachedShotEntity>,
    remoteJobs: List<RemoteForgeJobEntity>,
    copilotThread: CopilotThreadDto?,
    polishPreview: PolishPromptResponseDto?,
    isBusy: Boolean,
    authBearerToken: String?,
    assetThumbUrl: (String) -> String,
    assetFileUrl: (String) -> String,
    onConnectPairingLink: (baseUrl: String, pairLink: String) -> Unit,
    onConnectPinLogin: (baseUrl: String, identifier: String, passcode: String) -> Unit,
    onSyncNow: () -> Unit,
    onPollTick: () -> Unit = onSyncNow,
    onSelectProject: (String?) -> Unit,
    onCreateProject: (name: String, desc: String, visibility: String, artStyle: String) -> Unit,
    onCreateEntity: (projectId: String, type: String, name: String, summary: String, traits: String) -> Unit,
    onSaveEntity: (CachedEntityEntity, String, String, VisualBibleDto, VoiceProfileDto) -> Unit,
    onEntityRender: (projectId: String, entityId: String, modality: String, role: String, prompt: String, sourceAssetId: String?, allowCloud: Boolean, aspectRatio: String?) -> Unit,
    onComposeShot: (projectId: String, title: String, prompt: String, groundedIds: List<String>, aspect: String, allowCloud: Boolean) -> Unit,
    onRenderExistingShot: (projectId: String, shotId: String, prompt: String, groundedIds: List<String>, aspect: String, allowCloud: Boolean) -> Unit,
    onPolishPrompt: (projectId: String?, entityIds: List<String>, modality: String, prompt: String) -> Unit,
    onDismissPolish: () -> Unit,
    onSendDirectorMessage: (projectId: String?, message: String) -> Unit,
    onExecuteCopilotPlan: (planId: String, threadId: String, mode: String, allowCloud: Boolean) -> Unit,
    onCancelCopilotPlan: (planId: String) -> Unit = {},
    onOpenRemoteAssetInLocalStudio: (assetId: String, suggestedExt: String) -> Unit,
    onCancelRemoteJob: (String) -> Unit
) {
    if (connection == null) {
        RelayConnectOnboarding(
            isBusy = isBusy,
            onConnectPairingLink = onConnectPairingLink,
            onConnectPinLogin = onConnectPinLogin
        )
        return
    }

    val activeProject = projects.firstOrNull { it.id == activeProjectId }
    var showNewProjectDialog by remember { mutableStateOf(false) }
    var showNewEntityDialog by remember { mutableStateOf(false) }
    var editingEntity by remember { mutableStateOf<CachedEntityEntity?>(null) }
    var viewing3dEntity by remember { mutableStateOf<CachedEntityEntity?>(null) }
    var projectSection by rememberSaveable(activeProjectId) { mutableStateOf(ProjectSection.ENTITIES) }

    // Shot Composer state
    var shotTitle by rememberSaveable(activeProjectId) { mutableStateOf("") }
    var shotPrompt by rememberSaveable(activeProjectId) { mutableStateOf("") }
    var shotAspect by rememberSaveable(activeProjectId) { mutableStateOf("16:9") }
    var selectedEntityIds by rememberSaveable(activeProjectId) { mutableStateOf(emptyList<String>()) }
    var allowCloudFallback by rememberSaveable { mutableStateOf(false) }

    // Director chat state
    var directorInput by rememberSaveable { mutableStateOf("") }

    LaunchedEffect(connection.userId) {
        onSyncNow()
    }

    val hasActiveRemoteJobs = remoteJobs.any { it.isActive }
    val hasAuthError = runtimeStatus.lastError?.contains("HTTP 401") == true ||
        runtimeStatus.lastError?.contains("expired or revoked", ignoreCase = true) == true
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner, connection.userId, activeProjectId, hasActiveRemoteJobs, hasAuthError) {
        if (hasActiveRemoteJobs && !hasAuthError) {
            lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                var backoffMs = 5_000L
                while (true) {
                    delay(backoffMs)
                    onPollTick()
                    backoffMs = if (runtimeStatus.lastError != null) {
                        (backoffMs + 3_000L).coerceAtMost(15_000L)
                    } else {
                        5_000L
                    }
                }
            }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(VolcanicObsidian),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Live Relay & RTX 5070 Ti Status Header
        item(key = "relay_status_bar") {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (runtimeStatus.rtxOnline) FurnaceCard else RelaySurface,
                border = BorderStroke(1.dp, if (runtimeStatus.rtxOnline) EmberFlame.copy(alpha = 0.5f) else ArcRelayCyan.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(
                                imageVector = if (runtimeStatus.rtxOnline) Icons.Rounded.CloudDone else Icons.Rounded.CloudOff,
                                contentDescription = null,
                                tint = if (runtimeStatus.rtxOnline) EmeraldSuccess else AmberActive,
                                modifier = Modifier.size(20.dp)
                            )
                            Column {
                                Text(
                                    text = "${connection.displayName} • Fissal Forge",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = CrispWhite
                                )
                                Text(
                                    text = runtimeStatus.gpuSummary,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SecundaSilver
                                )
                            }
                        }
                        IconButton(onClick = onSyncNow, enabled = !runtimeStatus.isSyncing) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Sync Universe", tint = ArcRelayCyan)
                        }
                    }
                    if (runtimeStatus.isSyncing) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = ArcRelayCyan)
                    }
                    if (runtimeStatus.pendingPushCount > 0) {
                        Text(
                            text = "${runtimeStatus.pendingPushCount} offline draft edit(s) queued to sync when online",
                            style = MaterialTheme.typography.labelSmall,
                            color = AmberActive
                        )
                    }
                    runtimeStatus.lastError?.let { err ->
                        Text(text = err, style = MaterialTheme.typography.labelSmall, color = CoralError, maxLines = 2)
                    }
                }
            }
        }

        // 2. Projects List OR Active Project Workspace
        if (activeProject == null) {
            item(key = "projects_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Your Universes (${projects.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = CrispWhite
                    )
                    Button(
                        onClick = { showNewProjectDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = EmberFlame, contentColor = ObsidianBg),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(4.dp))
                        Text("New Universe")
                    }
                }
            }

            if (projects.isEmpty()) {
                item(key = "projects_empty") {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = SlateSurface,
                        border = BorderStroke(1.dp, SlateOutline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("No Universes Yet", style = MaterialTheme.typography.titleMedium, color = CrispWhite, fontWeight = FontWeight.Bold)
                            Text(
                                "Create a Universe Project to build consistent Characters, Turnaround Sheets, Scenes, Items, 3D Models, and Voices — synced automatically with forge.ech-o.net and editable offline.",
                                style = MaterialTheme.typography.bodySmall,
                                color = SecundaSilver
                            )
                        }
                    }
                }
            } else {
                items(projects, key = { it.id }) { proj ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = SlateSurface,
                        border = BorderStroke(1.dp, SlateOutline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectProject(proj.id) }
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(proj.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = CrispWhite)
                                Text(
                                    text = when (proj.visibility) {
                                        "household_edit" -> "Shared Edit"
                                        "household_view" -> "Shared View"
                                        else -> "Private"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ArcRelayCyan
                                )
                            }
                            if (proj.description.isNotBlank()) {
                                Text(proj.description, style = MaterialTheme.typography.bodySmall, color = SecundaSilver, maxLines = 2)
                            }
                            Text(
                                text = "${proj.entityCount} entities • ${proj.shotCount} shots",
                                style = MaterialTheme.typography.labelSmall,
                                color = MutedSteel
                            )
                        }
                    }
                }
            }

            // Recent Remote RTX Jobs
            val recentActive = remoteJobs.take(5)
            if (recentActive.isNotEmpty()) {
                item(key = "remote_jobs_heading") {
                    Text("Recent RTX 5070 Ti Renders", style = MaterialTheme.typography.titleSmall, color = EmberFlame, fontWeight = FontWeight.Bold)
                }
                items(recentActive, key = { it.id }) { rj ->
                    RemoteJobCard(rj, onCancel = { onCancelRemoteJob(rj.id) })
                }
            }
        } else {
            // Active Project Header + Section Tabs
            item(key = "active_project_header") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        IconButton(onClick = { onSelectProject(null) }) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back to Universes", tint = CrispWhite)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(activeProject.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = CrispWhite)
                            Text(activeProject.description.ifBlank { "Offline-ready Universe workspace" }, style = MaterialTheme.typography.bodySmall, color = SecundaSilver, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ProjectSection.entries.forEach { sec ->
                            FilterChip(
                                selected = projectSection == sec,
                                onClick = { projectSection = sec },
                                label = { Text(sec.label) }
                            )
                        }
                        if (!activeProject.canEdit) {
                            Text("Read-Only Shared", style = MaterialTheme.typography.labelSmall, color = AmberActive)
                        }
                    }
                }
            }

            val projectJobs = remoteJobs
                .filter { it.projectId == activeProject.id && (it.isActive || it.status == "failed") }
                .take(3)
            if (projectJobs.isNotEmpty() && projectSection != ProjectSection.COPILOT) {
                items(projectJobs, key = { "proj_job_${it.id}" }) { rj ->
                    RemoteJobCard(rj, onCancel = { onCancelRemoteJob(rj.id) })
                }
            }

            when (projectSection) {
                ProjectSection.ENTITIES -> {
                    item(key = "add_entity_row") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Entities (${entities.size})", style = MaterialTheme.typography.titleMedium, color = CrispWhite, fontWeight = FontWeight.Bold)
                            if (activeProject.canEdit) {
                                Button(
                                    onClick = { showNewEntityDialog = true },
                                    colors = ButtonDefaults.buttonColors(containerColor = EmberFlame, contentColor = ObsidianBg),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.size(4.dp))
                                    Text("Add Entity")
                                }
                            }
                        }
                    }

                    items(entities, key = { it.id }) { ent ->
                        val quickPrompt = remember(ent.id, ent.visualBibleJson, ent.summary) {
                            val vb = runCatching { bibleJson.decodeFromString<VisualBibleDto>(ent.visualBibleJson) }.getOrDefault(VisualBibleDto())
                            vb.promptFragment.ifBlank { vb.traits.ifBlank { ent.summary.ifBlank { ent.name } } }
                        }
                        EntityCard(
                            entity = ent,
                            authBearerToken = authBearerToken,
                            thumbUrl = (ent.primaryImageAssetId ?: ent.refSheetAssetId)?.let(assetThumbUrl),
                            onClick = { editingEntity = ent },
                            onView3d = { viewing3dEntity = ent },
                            onQuickPortrait = if (activeProject.canEdit && ent.primaryImageAssetId.isNullOrBlank() && !isBusy) {
                                {
                                    val ar = if (ent.entityType == "scene") "16:9" else if (ent.entityType == "character") "3:4" else "1:1"
                                    onEntityRender(ent.projectId, ent.id, "image", "portrait", quickPrompt, null, allowCloudFallback, ar)
                                }
                            } else null
                        )
                    }
                }

                ProjectSection.SHOTS -> {
                    item(key = "shot_composer_card") {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = SlateSurface,
                            border = BorderStroke(1.dp, ArcRelayCyan.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("Grounded @Entity Shot Composer", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = CrispWhite)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    entities.forEach { ent ->
                                        val selected = ent.id in selectedEntityIds
                                        val hasVisualRef = !ent.primaryImageAssetId.isNullOrBlank() || !ent.refSheetAssetId.isNullOrBlank()
                                        FilterChip(
                                            selected = selected,
                                            onClick = {
                                                selectedEntityIds = if (selected) selectedEntityIds - ent.id else selectedEntityIds + ent.id
                                                if (!selected && !shotPrompt.contains("@${ent.handle}")) {
                                                    shotPrompt = if (shotPrompt.isBlank()) "@${ent.handle} " else "$shotPrompt @${ent.handle}"
                                                }
                                            },
                                            label = { Text(if (hasVisualRef) "🎨 @${ent.handle}" else "@${ent.handle}") }
                                        )
                                    }
                                }
                                val selectedHaveRefs = entities.any {
                                    it.id in selectedEntityIds && (!it.primaryImageAssetId.isNullOrBlank() || !it.refSheetAssetId.isNullOrBlank())
                                }
                                if (selectedEntityIds.isNotEmpty() && !selectedHaveRefs) {
                                    Text(
                                        "Using text Visual Bible traits (no entity portraits yet — render a 🎨 Portrait on Entities anytime to lock image consistency).",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = AmberActive
                                    )
                                }
                                OutlinedTextField(
                                    value = shotTitle,
                                    onValueChange = { shotTitle = it },
                                    label = { Text("Shot Title") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = shotPrompt,
                                    onValueChange = { shotPrompt = it },
                                    label = { Text("Scene / Action Prompt (@handles auto-ground refs)") },
                                    minLines = 3,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf("16:9", "1:1", "9:16", "3:2").forEach { ar ->
                                        FilterChip(selected = shotAspect == ar, onClick = { shotAspect = ar }, label = { Text(ar) })
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Cloud Gemini Fallback if RTX asleep", style = MaterialTheme.typography.bodySmall, color = SecundaSilver)
                                    Switch(checked = allowCloudFallback, onCheckedChange = { allowCloudFallback = it })
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    OutlinedButton(
                                        onClick = {
                                            onPolishPrompt(
                                                activeProject.id,
                                                selectedEntityIds,
                                                if (selectedEntityIds.isNotEmpty()) "compose" else "image",
                                                shotPrompt
                                            )
                                        },
                                        enabled = !isBusy && shotPrompt.isNotBlank(),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("🐱 Polish")
                                    }
                                    Button(
                                        onClick = {
                                            onComposeShot(activeProject.id, shotTitle, shotPrompt, selectedEntityIds, shotAspect, allowCloudFallback)
                                        },
                                        enabled = activeProject.canEdit && !isBusy && shotPrompt.isNotBlank(),
                                        colors = ButtonDefaults.buttonColors(containerColor = EmberFlame, contentColor = ObsidianBg),
                                        modifier = Modifier.weight(1.2f)
                                    ) {
                                        Text("⚒️ Forge Shot")
                                    }
                                }
                            }
                        }
                    }

                    items(shots, key = { it.id }) { shot ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = SlateCard,
                            border = BorderStroke(1.dp, SlateOutline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                val mediaId = shot.assetId
                                if (!mediaId.isNullOrBlank()) {
                                    AuthedRemoteImage(
                                        url = assetThumbUrl(mediaId),
                                        bearer = authBearerToken,
                                        contentDescription = shot.title,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(16f / 9f)
                                            .clip(RoundedCornerShape(10.dp))
                                    )
                                }
                                Text(shot.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = CrispWhite)
                                Text(shot.prompt, style = MaterialTheme.typography.bodySmall, color = SecundaSilver)
                                if (!mediaId.isNullOrBlank()) {
                                    OutlinedButton(
                                        onClick = { onOpenRemoteAssetInLocalStudio(shot.videoAssetId ?: mediaId, if (shot.videoAssetId != null) ".mp4" else ".png") },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.size(6.dp))
                                        Text("Open in Local Forge Studio (Compress / Trim)")
                                    }
                                } else {
                                    val shotJob = remoteJobs.firstOrNull { it.shotId == shot.id }
                                    val shotEntityIds = remember(shot.id, shot.groundedEntityIdsJson) {
                                        runCatching { bibleJson.decodeFromString<List<String>>(shot.groundedEntityIdsJson) }.getOrDefault(emptyList())
                                    }
                                    if (shotJob != null && shotJob.isActive) {
                                        Text(
                                            "⏳ ${shotJob.stageMessage.ifBlank { "Forging on RTX 5070 Ti…" }} (${shotJob.progress}%)",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = EmberFlame
                                        )
                                        LinearProgressIndicator(
                                            progress = { (shotJob.progress.coerceIn(0, 100) / 100f) },
                                            modifier = Modifier.fillMaxWidth(),
                                            color = EmberFlame
                                        )
                                    } else {
                                        if (!shotJob?.error.isNullOrBlank()) {
                                            Text(
                                                "Last render failed: ${shotJob?.error}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = CoralError
                                            )
                                        }
                                        Button(
                                            onClick = {
                                                onRenderExistingShot(
                                                    shot.projectId,
                                                    shot.id,
                                                    shot.prompt,
                                                    shotEntityIds,
                                                    shotAspect,
                                                    allowCloudFallback
                                                )
                                            },
                                            enabled = !isBusy,
                                            colors = ButtonDefaults.buttonColors(containerColor = ArcRelayCyan, contentColor = ObsidianBg),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text("⚒️ Render Shot on RTX 5070 Ti")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                ProjectSection.COPILOT -> {
                    item(key = "copilot_composer") {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = SlateSurface,
                            border = BorderStroke(1.dp, TaskConvertViolet.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("🐱 Fissal Director (Autopilot)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = CrispWhite)
                                Text(
                                    "Describe a character, scene, item, 3D model, or voice in plain English and Fissal will build a clickable blueprint!",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SecundaSilver
                                )
                                OutlinedTextField(
                                    value = directorInput,
                                    onValueChange = { directorInput = it },
                                    label = { Text("Tell Fissal what to create…") },
                                    minLines = 2,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Button(
                                    onClick = {
                                        val msg = directorInput.trim()
                                        if (msg.isNotEmpty()) {
                                            directorInput = ""
                                            onSendDirectorMessage(activeProject.id, msg)
                                        }
                                    },
                                    enabled = !isBusy && directorInput.isNotBlank(),
                                    colors = ButtonDefaults.buttonColors(containerColor = TaskConvertViolet, contentColor = CrispWhite),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.size(6.dp))
                                    Text("Ask Fissal Director")
                                }
                            }
                        }
                    }

                    val msgs = copilotThread?.messages.orEmpty().reversed()
                    items(msgs.withIndex().toList(), key = { (idx, msg) -> "${msg.id.ifBlank { msg.createdAt.toString() }}_$idx" }) { (_, msg) ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (msg.role == "user") RelaySurface else FurnaceCard,
                            border = BorderStroke(1.dp, if (msg.role == "user") ArcRelayCyan.copy(alpha = 0.4f) else EmberFlame.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = if (msg.role == "user") "You" else "🐱 Fissal",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (msg.role == "user") ArcRelayCyan else EmberFlame
                                )
                                Text(msg.content, style = MaterialTheme.typography.bodySmall, color = CrispWhite)
                                msg.plan?.let { plan ->
                                    HorizontalDivider(color = SlateOutline)
                                    Text("📐 ${plan.title} (${plan.status})", style = MaterialTheme.typography.titleSmall, color = TaskConvertViolet, fontWeight = FontWeight.Bold)
                                    plan.steps.forEach { st ->
                                        Text(
                                            "• [${st.status}] ${st.label}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = when (st.status) {
                                                "completed" -> EmeraldSuccess
                                                "failed" -> CoralError
                                                "running" -> AmberActive
                                                else -> SecundaSilver
                                            }
                                        )
                                        if (!st.error.isNullOrBlank()) {
                                            Text(
                                                "   ↳ ${st.error}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = CoralError
                                            )
                                        }
                                    }
                                    val tid = copilotThread?.id
                                    if (!tid.isNullOrBlank() && plan.status != "completed") {
                                        val isPlanRunning = plan.status == "running"
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Button(
                                                onClick = { onExecuteCopilotPlan(plan.id, tid, "all", allowCloudFallback) },
                                                enabled = !isBusy && !isPlanRunning,
                                                colors = ButtonDefaults.buttonColors(containerColor = EmberFlame, contentColor = ObsidianBg)
                                            ) {
                                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Text(if (isPlanRunning) "Running…" else "Run All")
                                            }
                                            OutlinedButton(
                                                onClick = { onExecuteCopilotPlan(plan.id, tid, "step", allowCloudFallback) },
                                                enabled = !isBusy && !isPlanRunning
                                            ) {
                                                Text("Next Step")
                                            }
                                            if (isPlanRunning) {
                                                TextButton(onClick = { onCancelCopilotPlan(plan.id) }) {
                                                    Text("Stop", color = CoralError)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Dialog: New Project
    if (showNewProjectDialog) {
        var name by remember { mutableStateOf("") }
        var desc by remember { mutableStateOf("") }
        var style by remember { mutableStateOf("") }
        var visibility by remember { mutableStateOf("private") }
        AlertDialog(
            onDismissRequest = { showNewProjectDialog = false },
            title = { Text("Create Universe Project") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Universe Name") }, singleLine = true)
                    OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Description") })
                    OutlinedTextField(value = style, onValueChange = { style = it }, label = { Text("Art Style Guide") })
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("private" to "Private", "household_view" to "Shared View", "household_edit" to "Shared Edit").forEach { (v, lbl) ->
                            FilterChip(selected = visibility == v, onClick = { visibility = v }, label = { Text(lbl) })
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = name.isNotBlank(),
                    onClick = {
                        onCreateProject(name, desc, visibility, style)
                        showNewProjectDialog = false
                    }
                ) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showNewProjectDialog = false }) { Text("Cancel") } }
        )
    }

    // Dialog: New Entity
    if (showNewEntityDialog && activeProject != null) {
        var type by remember { mutableStateOf("character") }
        var name by remember { mutableStateOf("") }
        var summary by remember { mutableStateOf("") }
        var traits by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewEntityDialog = false },
            title = { Text("Add Universe Entity") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("character", "scene", "item", "style").forEach { t ->
                            FilterChip(selected = type == t, onClick = { type = t }, label = { Text(t.replaceFirstChar(Char::uppercase)) })
                        }
                    }
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true)
                    OutlinedTextField(value = summary, onValueChange = { summary = it }, label = { Text("Summary") })
                    OutlinedTextField(value = traits, onValueChange = { traits = it }, label = { Text("Visual Traits") })
                }
            },
            confirmButton = {
                Button(
                    enabled = name.isNotBlank(),
                    onClick = {
                        onCreateEntity(activeProject.id, type, name, summary, traits)
                        showNewEntityDialog = false
                    }
                ) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = { showNewEntityDialog = false }) { Text("Cancel") } }
        )
    }

    // Dialog: Edit Entity + Quick Forge Actions
    editingEntity?.let { ent ->
        val parsedVb = remember(ent.id, ent.visualBibleJson) {
            runCatching { bibleJson.decodeFromString<VisualBibleDto>(ent.visualBibleJson) }.getOrDefault(VisualBibleDto())
        }
        val parsedVp = remember(ent.id, ent.voiceProfileJson) {
            runCatching { bibleJson.decodeFromString<VoiceProfileDto>(ent.voiceProfileJson) }.getOrDefault(VoiceProfileDto())
        }
        var eName by remember(ent.id) { mutableStateOf(ent.name) }
        var eSummary by remember(ent.id) { mutableStateOf(ent.summary) }
        var eTraits by remember(ent.id) { mutableStateOf(parsedVb.traits) }
        var ePromptFrag by remember(ent.id) { mutableStateOf(parsedVb.promptFragment) }
        var voiceLine by remember(ent.id) { mutableStateOf("Warm sands, ${ent.name}. Voice check live!") }

        val canEditActive = activeProject?.canEdit == true
        AlertDialog(
            onDismissRequest = { editingEntity = null },
            title = { Text("${ent.name} (@${ent.handle})") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(value = eName, onValueChange = { eName = it }, label = { Text("Name") }, singleLine = true, enabled = canEditActive)
                    OutlinedTextField(value = eSummary, onValueChange = { eSummary = it }, label = { Text("Summary") }, enabled = canEditActive)
                    OutlinedTextField(value = eTraits, onValueChange = { eTraits = it }, label = { Text("Visual Traits") }, enabled = canEditActive)
                    OutlinedTextField(value = ePromptFrag, onValueChange = { ePromptFrag = it }, label = { Text("Grounding Fragment") }, enabled = canEditActive)
                    if (canEditActive) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(onClick = {
                                val ar = if (ent.entityType == "scene") "16:9" else if (ent.entityType == "character") "3:4" else "1:1"
                                onEntityRender(ent.projectId, ent.id, "image", "portrait", ePromptFrag.ifBlank { eTraits.ifBlank { eName } }, null, allowCloudFallback, ar)
                                editingEntity = null
                            }) { Text("🎨 Portrait") }
                            if (!ent.primaryImageAssetId.isNullOrBlank()) {
                                OutlinedButton(onClick = {
                                    onEntityRender(ent.projectId, ent.id, "ref_sheet", "ref_sheet", ePromptFrag.ifBlank { eTraits }, ent.primaryImageAssetId, allowCloudFallback, "16:9")
                                    editingEntity = null
                                }) { Text("📋 Ref Sheet") }
                                OutlinedButton(onClick = {
                                    onEntityRender(ent.projectId, ent.id, "3d", "mesh3d", "", ent.primaryImageAssetId, false, null)
                                    editingEntity = null
                                }) { Text("🧊 3D .GLB") }
                            }
                        }
                        if (ent.entityType == "character") {
                            OutlinedTextField(value = voiceLine, onValueChange = { voiceLine = it }, label = { Text("Test Voice Line") }, singleLine = true)
                            OutlinedButton(onClick = {
                                onEntityRender(ent.projectId, ent.id, "speech", "voice_line", voiceLine, null, false, null)
                                editingEntity = null
                            }) { Text("🗣️ Speak Line") }
                        }
                    }
                }
            },
            confirmButton = {
                if (canEditActive) {
                    Button(onClick = {
                        onSaveEntity(ent, eName, eSummary, parsedVb.copy(traits = eTraits, promptFragment = ePromptFrag), parsedVp)
                        editingEntity = null
                    }) { Text("Save (Offline-Safe)") }
                }
            },
            dismissButton = { TextButton(onClick = { editingEntity = null }) { Text("Close") } }
        )
    }

    // Dialog: Interactive 3D .GLB Turntable WebView
    viewing3dEntity?.let { ent ->
        val meshId = ent.mesh3dAssetId
        if (!meshId.isNullOrBlank()) {
            AlertDialog(
                onDismissRequest = { viewing3dEntity = null },
                title = { Text("🧊 3D Turntable — ${ent.name}") },
                text = {
                    ModelViewer3dBox(
                        glbUrl = assetFileUrl(meshId),
                        relayBaseUrl = connection.baseUrl,
                        bearerToken = authBearerToken,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(300.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                },
                confirmButton = { TextButton(onClick = { viewing3dEntity = null }) { Text("Done") } }
            )
        }
    }

    // Dialog: Polish Prompt Diff Preview
    polishPreview?.let { res ->
        AlertDialog(
            onDismissRequest = onDismissPolish,
            title = { Text("🐱 Fissal Prompt Polish") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(res.reasoning, style = MaterialTheme.typography.bodySmall, color = AmberActive)
                    Text("Polished Prompt:", style = MaterialTheme.typography.labelMedium, color = EmeraldSuccess, fontWeight = FontWeight.Bold)
                    Text(res.polished, style = MaterialTheme.typography.bodySmall, color = CrispWhite)
                }
            },
            confirmButton = {
                Button(onClick = {
                    shotPrompt = res.polished
                    onDismissPolish()
                }) { Text("Apply Polish") }
            },
            dismissButton = { TextButton(onClick = onDismissPolish) { Text("Keep Original") } }
        )
    }
}

@Composable
private fun RelayConnectOnboarding(
    isBusy: Boolean,
    onConnectPairingLink: (baseUrl: String, pairLink: String) -> Unit,
    onConnectPinLogin: (baseUrl: String, identifier: String, passcode: String) -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var usePinLogin by rememberSaveable { mutableStateOf(false) }
    var showAdvancedUrl by rememberSaveable { mutableStateOf(false) }
    var baseUrl by rememberSaveable { mutableStateOf(RelayAuthVault.DEFAULT_FORGE_BASE_URL) }
    var pairLink by rememberSaveable { mutableStateOf("") }
    var identifier by rememberSaveable { mutableStateOf("echo") }
    var passcode by rememberSaveable { mutableStateOf("") }

    fun derivePairPortalUrl(rawBase: String): String = derivePairPortalUrlForHost(rawBase)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(VolcanicObsidian),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = FurnaceCard,
                border = BorderStroke(1.dp, EmberFlame.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Rounded.Hub, contentDescription = null, tint = EmberFlame, modifier = Modifier.size(28.dp))
                        Column {
                            Text("Connect to Fissal Forge", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = CrispWhite)
                            Text("Optional Homelab Relay Studio", style = MaterialTheme.typography.bodySmall, color = ArcRelayCyan)
                        }
                    }
                    Text(
                        "Link your ech-o.net account to unlock RTX 5070 Ti Universe Projects, Character Reference Sheets, 3D Models, Voices, and Fissal Director. Offline downloading & FFmpeg tools always stay 100% standalone.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SecundaSilver
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = !usePinLogin, onClick = { usePinLogin = false }, label = { Text("1-Tap Browser Pair") })
                        FilterChip(selected = usePinLogin, onClick = { usePinLogin = true }, label = { Text("Profile PIN Login") })
                    }

                    if (!usePinLogin) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = SlateSurface,
                            border = BorderStroke(1.dp, ArcRelayCyan.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    "How 1-Tap Pairing works:",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = ArcRelayCyan
                                )
                                Text(
                                    "1. Tap \"Open ech-o.net/pair\" below to open your pairing page in Chrome (sign in with Google or PIN if prompted).",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CrispWhite
                                )
                                Text(
                                    "2. Tap \"1-Tap Pair Redfur Forge\" → \"Open & Pair in Redfur Forge\" — you will bounce right back here automatically!",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CrispWhite
                                )
                            }
                        }

                        Button(
                            onClick = {
                                val target = derivePairPortalUrl(baseUrl)
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(target)))
                                }.onFailure {
                                    Toast.makeText(context, "Could not open browser for $target", Toast.LENGTH_SHORT).show()
                                }
                            },
                            enabled = !isBusy,
                            colors = ButtonDefaults.buttonColors(containerColor = EmberFlame, contentColor = ObsidianBg),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.OpenInBrowser, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(8.dp))
                            Text(if (isBusy) "Pairing…" else "Open ech-o.net/pair (1-Tap Pair)")
                        }

                        HorizontalDivider(color = SlateOutline)

                        Text(
                            "Or paste a pairing link copied from another device:",
                            style = MaterialTheme.typography.labelMedium,
                            color = SecundaSilver
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = pairLink,
                                onValueChange = { pairLink = it },
                                label = { Text("Pairing link or token") },
                                placeholder = { Text("https://ech-o.net/pair/…") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedButton(
                                onClick = {
                                    val pasted = clipboard.getText()?.text?.trim().orEmpty()
                                    if (pasted.isNotBlank()) {
                                        pairLink = pasted
                                    } else {
                                        Toast.makeText(context, "Clipboard is empty", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                enabled = !isBusy
                            ) {
                                Icon(Icons.Rounded.ContentPaste, contentDescription = "Paste", modifier = Modifier.size(16.dp))
                                Spacer(Modifier.size(4.dp))
                                Text("Paste")
                            }
                        }
                        OutlinedButton(
                            onClick = { onConnectPairingLink(baseUrl, pairLink) },
                            enabled = !isBusy && pairLink.isNotBlank(),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(6.dp))
                            Text(if (isBusy) "Pairing…" else "Connect with Pasted Link")
                        }
                    } else {
                        Text(
                            "Sign in directly inside the app with your household profile ID and PIN/passcode (no browser required).",
                            style = MaterialTheme.typography.bodySmall,
                            color = SecundaSilver
                        )
                        OutlinedTextField(
                            value = identifier,
                            onValueChange = { identifier = it },
                            label = { Text("Profile ID or Email (e.g. echo)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = passcode,
                            onValueChange = { passcode = it },
                            label = { Text("PIN / Passcode") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = { onConnectPinLogin(baseUrl, identifier, passcode) },
                            enabled = !isBusy && identifier.isNotBlank() && passcode.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = EmberFlame, contentColor = ObsidianBg),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.Person, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(6.dp))
                            Text(if (isBusy) "Signing In…" else "Sign In to Fissal Relay")
                        }
                    }

                    TextButton(
                        onClick = { showAdvancedUrl = !showAdvancedUrl },
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Text(
                            if (showAdvancedUrl) "Hide Server URL" else "Server: $baseUrl (Change)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MutedSteel
                        )
                    }
                    if (showAdvancedUrl) {
                        OutlinedTextField(
                            value = baseUrl,
                            onValueChange = { baseUrl = it },
                            label = { Text("Fissal Forge Server URL") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EntityCard(
    entity: CachedEntityEntity,
    authBearerToken: String?,
    thumbUrl: String?,
    onClick: () -> Unit,
    onView3d: () -> Unit,
    onQuickPortrait: (() -> Unit)? = null
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = SlateSurface,
        border = BorderStroke(1.dp, if (entity.syncState == UniverseSyncState.PENDING_PUSH) AmberActive else SlateOutline),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (!thumbUrl.isNullOrBlank()) {
                AuthedRemoteImage(
                    url = thumbUrl,
                    bearer = authBearerToken,
                    contentDescription = entity.name,
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(10.dp))
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(AnvilGunmetal),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = EmberFlame)
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(entity.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = CrispWhite)
                Text("@${entity.handle} • ${entity.entityType}", style = MaterialTheme.typography.labelSmall, color = ArcRelayCyan)
                if (entity.summary.isNotBlank()) {
                    Text(entity.summary, style = MaterialTheme.typography.bodySmall, color = SecundaSilver, maxLines = 2)
                }
                if (entity.syncState == UniverseSyncState.PENDING_PUSH) {
                    Text("Offline draft — pending sync", style = MaterialTheme.typography.labelSmall, color = AmberActive)
                }
            }
            if (!entity.mesh3dAssetId.isNullOrBlank()) {
                IconButton(onClick = onView3d) {
                    Icon(Icons.Rounded.ViewInAr, contentDescription = "View 3D Model", tint = ArcRelayCyan)
                }
            } else if (onQuickPortrait != null) {
                OutlinedButton(
                    onClick = onQuickPortrait,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text("🎨 Portrait", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
private fun RemoteJobCard(job: RemoteForgeJobEntity, onCancel: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = SlateCard,
        border = BorderStroke(1.dp, if (job.isActive) EmberFlame.copy(alpha = 0.5f) else SlateOutline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("${job.modality.uppercase()} • ${job.status}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = CrispWhite)
                if (job.isActive) {
                    TextButton(onClick = onCancel) { Text("Cancel", color = CoralError) }
                }
            }
            if (job.stageMessage.isNotBlank()) {
                Text(job.stageMessage, style = MaterialTheme.typography.bodySmall, color = SecundaSilver)
            }
            if (!job.error.isNullOrBlank()) {
                Text(job.error, style = MaterialTheme.typography.labelSmall, color = CoralError)
            }
            if (job.isActive) {
                LinearProgressIndicator(progress = { (job.progress.coerceIn(0, 100) / 100f) }, modifier = Modifier.fillMaxWidth(), color = EmberFlame)
            }
        }
    }
}

@Composable
private fun AuthedRemoteImage(
    url: String,
    bearer: String?,
    contentDescription: String,
    modifier: Modifier = Modifier
) {
    val ctx = LocalContext.current
    val req = remember(url, bearer) {
        ImageRequest.Builder(ctx)
            .data(url)
            .apply {
                if (!bearer.isNullOrBlank()) addHeader("Authorization", "Bearer $bearer")
            }
            .crossfade(true)
            .build()
    }
    AsyncImage(model = req, contentDescription = contentDescription, contentScale = ContentScale.Crop, modifier = modifier)
}

internal fun derivePairPortalUrlForHost(rawBase: String): String {
    val norm = RelayAuthVault.normalizeBaseUrl(rawBase)
    val host = runCatching { URI(norm).host?.lowercase() }.getOrNull().orEmpty()
    return if (host == "ech-o.net" || host.endsWith(".ech-o.net")) {
        "https://ech-o.net/pair?app=redfur-forge"
    } else {
        "${norm.trimEnd('/')}/pair?app=redfur-forge"
    }
}

internal fun htmlEscapeAttr(raw: String): String = buildString(raw.length) {
    for (ch in raw) {
        when (ch) {
            '&' -> append("&amp;")
            '<' -> append("&lt;")
            '>' -> append("&gt;")
            '"' -> append("&quot;")
            '\'' -> append("&#39;")
            else -> append(ch)
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun ModelViewer3dBox(
    glbUrl: String,
    relayBaseUrl: String,
    bearerToken: String?,
    modifier: Modifier = Modifier
) {
    val safeOrigin = remember(relayBaseUrl) {
        val norm = RelayAuthVault.normalizeBaseUrl(relayBaseUrl).trimEnd('/')
        "$norm/"
    }
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            WebView(ctx).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = false
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean = true

                    override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                        val u = request?.url?.toString() ?: return null
                        if (u == glbUrl && !bearerToken.isNullOrBlank()) {
                            return runCatching {
                                val conn = (java.net.URL(u).openConnection() as java.net.HttpURLConnection).apply {
                                    connectTimeout = 10_000
                                    readTimeout = 30_000
                                    instanceFollowRedirects = false
                                    setRequestProperty("Authorization", "Bearer $bearerToken")
                                }
                                val code = conn.responseCode
                                if (code !in 200..299) {
                                    conn.disconnect()
                                    return WebResourceResponse("text/plain", "utf-8", code, "Error", emptyMap(), java.io.ByteArrayInputStream(ByteArray(0)))
                                }
                                val bytes = conn.inputStream.use { it.readBytes() }
                                conn.disconnect()
                                val originHeader = safeOrigin.trimEnd('/')
                                val headers = mapOf(
                                    "Access-Control-Allow-Origin" to originHeader,
                                    "Cache-Control" to "no-store"
                                )
                                WebResourceResponse(
                                    "model/gltf-binary",
                                    null,
                                    200,
                                    "OK",
                                    headers,
                                    java.io.ByteArrayInputStream(bytes)
                                )
                            }.getOrNull()
                        }
                        return super.shouldInterceptRequest(view, request)
                    }
                }
                val escapedSrc = htmlEscapeAttr(glbUrl)
                val html = """
                    <!doctype html>
                    <html><head>
                    <meta name="viewport" content="width=device-width,initial-scale=1">
                    <script type="module" src="https://ajax.googleapis.com/ajax/libs/model-viewer/4.0.0/model-viewer.min.js"></script>
                    <style>html,body,model-viewer{margin:0;width:100%;height:100%;background:#0a0f1a;}</style>
                    </head><body>
                    <model-viewer src="$escapedSrc" camera-controls auto-rotate shadow-intensity="0.8"></model-viewer>
                    </body></html>
                """.trimIndent()
                loadDataWithBaseURL(safeOrigin, html, "text/html", "utf-8", null)
            }
        },
        onRelease = { webView ->
            webView.stopLoading()
            webView.loadUrl("about:blank")
            webView.clearHistory()
            webView.destroy()
        }
    )
}
