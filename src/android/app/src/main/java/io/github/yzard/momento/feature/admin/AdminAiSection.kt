package io.github.yzard.momento.feature.admin

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.yzard.momento.core.data.AdministrationRepository
import io.github.yzard.momento.core.model.AiJobCounts
import io.github.yzard.momento.core.model.AiStatusResponse
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException
import retrofit2.HttpException
import java.io.IOException

@Composable
internal fun AiAdministrationScreen(repository: AdministrationRepository) {
    val pollingState = rememberAdminPollingState(
        repositoryKey = repository,
        failureMessage = "Could not load AI status",
        load = repository::aiStatus,
    )
    AdminPageScaffold(
        section = AdminSection.AI,
        refreshing = pollingState.refreshing,
        refresh = pollingState.refresh,
    ) {
        AiAdministration(
            repository = repository,
            status = pollingState.value,
            error = pollingState.error,
            refresh = pollingState.refresh,
        )
    }
}

@Composable
internal fun AiAdministration(
    repository: AdministrationRepository,
    status: AiStatusResponse?,
    error: String?,
    refresh: () -> Unit,
) {
    var busyControls by remember { mutableStateOf<Set<String>>(emptySet()) }
    var actionError by remember { mutableStateOf<String?>(null) }
    var pendingAction by remember { mutableStateOf<PendingAdminAction?>(null) }
    val scope = rememberCoroutineScope()

    fun taskState(feature: AdminAiFeature?): String? {
        if (feature == null) {
            return if (
                AdminAiFeature.entries.any { currentFeature ->
                    isActiveAiState(taskState(currentFeature))
                }
            ) "running" else "idle"
        }
        if (feature == AdminAiFeature.DEDUPLICATE) return status?.deduplicate?.status
        return status?.tasks?.firstOrNull { it.task == feature.identifier }?.state
    }

    fun runAction(
        controlKey: String,
        actionLabel: String,
        action: suspend () -> Unit,
    ) {
        if (controlKey in busyControls) return
        scope.launch {
            busyControls += controlKey
            try {
                action()
                actionError = null
                refresh()
            } catch (_: IOException) {
                actionError = "$actionLabel failed"
            } catch (_: HttpException) {
                actionError = "$actionLabel failed"
            } catch (_: SerializationException) {
                actionError = "$actionLabel failed"
            } finally {
                busyControls -= controlKey
            }
        }
    }

    fun actionFor(feature: AdminAiFeature?, actionName: String): suspend () -> Unit = {
        when (actionName) {
            "start" -> if (feature == null) repository.startAi() else repository.startAiFeature(feature.identifier)
            "cancel" -> if (feature == null) repository.cancelAi() else repository.cancelAiFeature(feature.identifier)
            "clean" -> if (feature == null) repository.cleanAi() else repository.cleanAiFeature(feature.identifier)
            else -> error("Unknown AI action $actionName")
        }
        Unit
    }

    fun requestPrimaryAction(feature: AdminAiFeature?, label: String, running: Boolean) {
        val controlKey = feature?.identifier ?: "all"
        val primaryControlKey = "$controlKey-primary"
        if (!running) {
            runAction(primaryControlKey, "Start $label", actionFor(feature, "start"))
            return
        }
        pendingAction = PendingAdminAction(
            title = "Cancel $label?",
            description = "Queued and active work for this control will be cancelled.",
            confirmLabel = "Cancel jobs",
            execute = {
                runAction(primaryControlKey, "Cancel $label", actionFor(feature, "cancel"))
            },
        )
    }

    fun requestCleanAction(feature: AdminAiFeature?, label: String) {
        val controlKey = feature?.identifier ?: "all"
        pendingAction = PendingAdminAction(
            title = "Clean $label data?",
            description = "Stored results and eligible job state for this control will be removed.",
            confirmLabel = "Clean data",
            execute = {
                runAction("$controlKey-clean", "Clean $label", actionFor(feature, "clean"))
            },
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 104.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            AdminPanel("AI processing", "Each task runs independently through the durable server queue.") {
                if (error == null) {
                    when (status?.llmBackendStatus) {
                        "disconnected" -> AdminError("LLM backend disconnected. Retrying automatically.")
                        "disabled" -> Text("LLM backend disabled.")
                    }
                }
                status?.let { currentStatus ->
                    Text("${currentStatus.faceGroups} face groups · ${currentStatus.deduplicate.clustersCreated} duplicate groups")
                }
                error?.let { AdminError(it) }
                actionError?.let { AdminError(it) }
            }
        }
        item {
            AdminPanel("AI work status", "Queued, submitting, submitted, failed, and completed jobs by feature.") {
                AiStatusTable(status = status)
            }
        }
        item {
            val allState = taskState(null)
            AdminPanel(
                title = "AI job controls",
                description = "Cron schedules use five fields and the server's system timezone.",
            ) {
                AiGlobalControls(
                    state = allState,
                    busyControls = busyControls,
                    primary = {
                        requestPrimaryAction(null, "All AI jobs", isActiveAiState(allState))
                    },
                    clean = {
                        requestCleanAction(null, "All AI jobs")
                    },
                )
                AiControlTable(
                    status = status,
                    busyControls = busyControls,
                    primary = { feature, label, running ->
                        requestPrimaryAction(feature, label, running)
                    },
                    clean = { feature, label ->
                        requestCleanAction(feature, label)
                    },
                    save = { feature, label, cronExpression ->
                        val controlKey = "${feature.identifier}-schedule"
                        runAction(controlKey, "Save $label schedule") {
                            repository.updateAiSchedule(feature.identifier, cronExpression)
                            Unit
                        }
                    },
                )
                AdminFailureLog("AI failure log", aiFailureLogEntries(status))
            }
        }
    }
    pendingAction?.let { action ->
        ConfirmationDialog(
            action = action,
            confirm = {
                pendingAction = null
                scope.launch { action.execute() }
            },
            dismiss = { pendingAction = null },
        )
    }
}

@Composable
private fun AiGlobalControls(
    state: String?,
    busyControls: Set<String>,
    primary: () -> Unit,
    clean: () -> Unit,
) {
    val running = isActiveAiState(state)
    Row(
        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("All AI jobs", fontWeight = FontWeight.SemiBold)
            Text(
                state ?: "Not loaded",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        AiActionButtons(
            label = "All AI jobs",
            running = running,
            primaryBusy = "all-primary" in busyControls,
            cleanBusy = "all-clean" in busyControls,
            primary = primary,
            clean = clean,
            modifier = Modifier,
        )
    }
}

@Composable
private fun AiActionButtons(
    label: String,
    running: Boolean,
    primaryBusy: Boolean,
    cleanBusy: Boolean,
    primary: () -> Unit,
    clean: () -> Unit,
    modifier: Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AiPrimaryActionButton(
            label = label,
            running = running,
            busy = primaryBusy,
            onClick = primary,
        )
        AiCleanActionButton(
            label = label,
            enabled = !running,
            busy = cleanBusy,
            onClick = clean,
        )
    }
}

@Composable
private fun AiPrimaryActionButton(
    label: String,
    running: Boolean,
    busy: Boolean,
    onClick: () -> Unit,
) {
    val actionLabel = if (running) "Cancel $label" else "Start $label"
    Button(
        onClick = onClick,
        enabled = !busy,
        modifier = Modifier.size(48.dp).semantics { contentDescription = actionLabel },
        contentPadding = PaddingValues(0.dp),
    ) {
        if (busy) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.onPrimary,
            )
        } else {
            Icon(
                if (running) Icons.Default.Stop else Icons.Default.PlayArrow,
                contentDescription = null,
            )
        }
    }
}

@Composable
private fun AiCleanActionButton(
    label: String,
    enabled: Boolean,
    busy: Boolean,
    onClick: () -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled && !busy,
        modifier = Modifier.size(48.dp).semantics { contentDescription = "Clean $label data" },
        contentPadding = PaddingValues(0.dp),
    ) {
        if (busy) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                strokeWidth = 2.dp,
            )
        } else {
            Icon(Icons.Default.CleaningServices, contentDescription = null)
        }
    }
}

@Composable
internal fun AiControlTable(
    status: AiStatusResponse?,
    busyControls: Set<String>,
    primary: (AdminAiFeature, String, Boolean) -> Unit,
    clean: (AdminAiFeature, String) -> Unit,
    save: (AdminAiFeature, String, String) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val tableWidth = maxOf(maxWidth, 900.dp)
        Box(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
            Column(
                Modifier
                    .width(tableWidth)
                    .clip(RoundedCornerShape(12.dp))
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp)),
            ) {
                AiControlTableHeader()
                AdminAiFeature.entries.forEachIndexed { index, feature ->
                    if (index > 0) HorizontalDivider()
                    AiControlTableRow(
                        feature = feature,
                        status = status,
                        busyControls = busyControls,
                        primary = primary,
                        clean = clean,
                        save = save,
                    )
                }
            }
        }
    }
}

@Composable
private fun AiControlTableHeader() {
    Row(
        modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AiTableHeaderCell("Feature", 176.dp, TextAlign.Start)
        cronFieldLabels.forEach { label -> AiTableHeaderCell(label, 92.dp, TextAlign.Center) }
        AiTableHeaderCell("Save", 72.dp, TextAlign.Center)
        AiTableHeaderCell("Start / Cancel", 96.dp, TextAlign.Center)
        AiTableHeaderCell("Clean", 72.dp, TextAlign.Center)
    }
}

@Composable
private fun AiTableHeaderCell(label: String, width: androidx.compose.ui.unit.Dp, alignment: TextAlign) {
    Text(
        text = label,
        modifier = Modifier.width(width).padding(horizontal = 8.dp, vertical = 8.dp),
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = alignment,
    )
}

@Composable
private fun AiControlTableRow(
    feature: AdminAiFeature,
    status: AiStatusResponse?,
    busyControls: Set<String>,
    primary: (AdminAiFeature, String, Boolean) -> Unit,
    clean: (AdminAiFeature, String) -> Unit,
    save: (AdminAiFeature, String, String) -> Unit,
) {
    val task = status?.tasks?.firstOrNull { it.task == feature.identifier }
    val state = if (feature == AdminAiFeature.DEDUPLICATE) status?.deduplicate?.status else task?.state
    val running = isActiveAiState(state)
    val schedule = status?.schedules?.firstOrNull { it.feature == feature.identifier }
    var cronFields by remember(schedule?.cronExpression) {
        mutableStateOf(schedule?.let { splitCronExpression(it.cronExpression) } ?: List(cronFieldLabels.size) { "" })
    }
    val cronExpression = joinCronFields(cronFields)
    val storedExpression = schedule?.let { joinCronFields(splitCronExpression(it.cronExpression)) }
    val scheduleBusy = "${feature.identifier}-schedule" in busyControls

    Row(
        modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerLow),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.width(176.dp).padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(feature.label, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
            Text(
                state ?: "Not loaded",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        cronFieldLabels.indices.forEach { index ->
            Box(Modifier.width(92.dp).padding(horizontal = 5.dp, vertical = 8.dp)) {
                OutlinedTextField(
                    value = cronFields[index],
                    onValueChange = { fieldValue ->
                        cronFields = cronFields.toMutableList().also { fields -> fields[index] = fieldValue }
                    },
                    enabled = schedule != null && !scheduleBusy,
                    singleLine = true,
                    isError = cronFields[index].trim().isEmpty() || cronFields[index].trim().contains(Regex("\\s")),
                    textStyle = MaterialTheme.typography.bodySmall.copy(textAlign = TextAlign.Center),
                    modifier = Modifier.fillMaxWidth().semantics {
                        contentDescription = "${feature.label} ${cronFieldLabels[index]} cron field"
                    },
                )
            }
        }
        Box(Modifier.width(72.dp), contentAlignment = Alignment.Center) {
            OutlinedButton(
                onClick = { save(feature, feature.label, cronExpression) },
                enabled = schedule != null && !scheduleBusy && validCronFields(cronFields) && cronExpression != storedExpression,
                modifier = Modifier.size(48.dp).semantics {
                    contentDescription = "Save ${feature.label} cron schedule"
                },
                contentPadding = PaddingValues(0.dp),
            ) {
                if (scheduleBusy) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Default.Save, contentDescription = null)
                }
            }
        }
        Box(Modifier.width(96.dp), contentAlignment = Alignment.Center) {
            AiPrimaryActionButton(
                label = feature.label,
                running = running,
                busy = "${feature.identifier}-primary" in busyControls,
                onClick = { primary(feature, feature.label, running) },
            )
        }
        Box(Modifier.width(72.dp), contentAlignment = Alignment.Center) {
            AiCleanActionButton(
                label = feature.label,
                enabled = !running,
                busy = "${feature.identifier}-clean" in busyControls,
                onClick = { clean(feature, feature.label) },
            )
        }
    }
}

@Composable
private fun AiStatusTable(status: AiStatusResponse?) {
    Column(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).width(720.dp),
    ) {
        AiStatusRow("Feature", listOf("Queued", "Submitting", "Submitted", "Failed", "Completed"), true)
        HorizontalDivider(Modifier.padding(vertical = 6.dp))
        AdminAiFeature.entries.forEach { feature ->
            val jobs = aiJobCounts(status, feature)
            AiStatusRow(
                feature.label,
                listOf(
                    jobs?.queued?.toString() ?: "0",
                    jobs?.submitting?.toString() ?: "0",
                    jobs?.submitted?.toString() ?: "0",
                    jobs?.failed?.toString() ?: "0",
                    jobs?.completed?.toString() ?: "0",
                ),
                false,
            )
        }
    }
}

internal fun aiFailureLogEntries(status: AiStatusResponse?): List<String> {
    if (status == null) return emptyList()
    val taskEntries = AdminAiFeature.entries.flatMap { feature ->
        if (feature == AdminAiFeature.DEDUPLICATE) return@flatMap emptyList()
        status.tasks
            .firstOrNull { task -> task.task == feature.identifier }
            ?.errors
            ?.map { error -> "[${feature.label}] $error" }
            .orEmpty()
    }
    val deduplicateEntries = status.deduplicate.error
        ?.let { error -> listOf("[Deduplication] $error") }
        .orEmpty()
    return taskEntries + deduplicateEntries
}

@Composable
private fun AiStatusRow(label: String, values: List<String>, header: Boolean) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text(
            label,
            modifier = Modifier.width(180.dp),
            fontWeight = if (header) FontWeight.Bold else FontWeight.SemiBold,
            style = MaterialTheme.typography.bodySmall,
        )
        values.forEach { value ->
            Text(
                value,
                modifier = Modifier.width(108.dp),
                textAlign = TextAlign.End,
                fontWeight = if (header) FontWeight.Bold else FontWeight.Normal,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}
