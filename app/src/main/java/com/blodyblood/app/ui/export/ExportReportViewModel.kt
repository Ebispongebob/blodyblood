package com.blodyblood.app.ui.export

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.blodyblood.app.data.model.FamilyMember
import com.blodyblood.app.data.model.GlucoseRecord
import com.blodyblood.app.data.repository.FamilyMemberRepository
import com.blodyblood.app.data.repository.GlucoseRepository
import com.blodyblood.app.data.repository.SettingsRepository
import com.blodyblood.app.data.repository.UserSettings
import com.blodyblood.app.domain.FamilyMemberLimits
import com.blodyblood.app.export.ExportDateFormats
import com.blodyblood.app.export.ExportFileManager
import com.blodyblood.app.export.ExportFormat
import com.blodyblood.app.export.ExportPresetRange
import com.blodyblood.app.export.ExportReportSnapshot
import com.blodyblood.app.export.GeneratedExportArtifact
import com.blodyblood.app.export.buildExportSnapshot
import com.blodyblood.app.export.filterRecordsForWindow
import com.blodyblood.app.export.validateCustomDateRange
import com.blodyblood.app.ui.navigation.Routes
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject

private const val MAX_WAKE_DELAY_MS = 24L * 60L * 60L * 1000L

enum class ExportStep {
    CONFIG,
    PREVIEW,
}

data class ExportTimeContext(
    val zoneId: ZoneId,
    val today: LocalDate,
    val nowMillis: Long,
) {
    companion object {
        fun now(zoneId: ZoneId = ZoneId.systemDefault()): ExportTimeContext {
            val nowMs = System.currentTimeMillis()
            val today = Instant.ofEpochMilli(nowMs).atZone(zoneId).toLocalDate()
            return ExportTimeContext(zoneId = zoneId, today = today, nowMillis = nowMs)
        }
    }
}

private sealed interface RecordsLoadState {
    data object Loading : RecordsLoadState
    data class Loaded(val records: List<GlucoseRecord>) : RecordsLoadState
    data class Error(val message: String) : RecordsLoadState
}

private data class ExportConfigSelection(
    val preset: ExportPresetRange?,
    val customStart: LocalDate?,
    val customEnd: LocalDate?,
    val format: ExportFormat = ExportFormat.PDF,
    val includeNotesAndTags: Boolean = false,
)

private data class GenerationUiState(
    val step: ExportStep = ExportStep.CONFIG,
    val generating: Boolean = false,
    val generationError: String? = null,
    val savingToFile: Boolean = false,
    val activeArtifact: GeneratedExportArtifact? = null,
)

data class ExportReportUiState(
    val activeMember: FamilyMember = FamilyMember(
        id = FamilyMemberLimits.DEFAULT_MEMBER_ID,
        name = FamilyMemberLimits.DEFAULT_MEMBER_NAME,
        avatarColorIndex = 0,
        createdAt = 0L,
        updatedAt = 0L,
    ),
    val step: ExportStep = ExportStep.CONFIG,
    val isLoading: Boolean = true,
    val loadError: String? = null,
    val timeContext: ExportTimeContext = ExportTimeContext.now(),
    val settings: UserSettings = UserSettings(),
    val selectedPreset: ExportPresetRange? = ExportPresetRange.DAYS_14,
    val startDate: LocalDate = LocalDate.now().minusDays(13),
    val endDate: LocalDate = LocalDate.now(),
    val dateRangeText: String = "",
    val format: ExportFormat = ExportFormat.PDF,
    val includeNotesAndTags: Boolean = false,
    val hasAnyVisibleRecord: Boolean = false,
    val recordedDaysCount: Int = 0,
    val recordCount: Int = 0,
    val generating: Boolean = false,
    val generationError: String? = null,
    val savingToFile: Boolean = false,
    val activeArtifact: GeneratedExportArtifact? = null,
) {
    val canGenerate: Boolean
        get() = !isLoading && loadError == null && recordCount > 0 && !generating
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ExportReportViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val glucoseRepository: GlucoseRepository,
    private val settingsRepository: SettingsRepository,
    private val familyMemberRepository: FamilyMemberRepository,
    val fileManager: ExportFileManager,
) : ViewModel() {

    private val initialDays = savedStateHandle.get<Int>(Routes.EXPORT_REPORT_DAYS_ARG) ?: 14
    private val initialPreset = ExportPresetRange.fromDaysOrDefault(initialDays)

    private val timeContextFlow = MutableStateFlow(ExportTimeContext.now())
    private val configFlow = MutableStateFlow(
        ExportConfigSelection(
            preset = initialPreset,
            customStart = null,
            customEnd = null,
            format = ExportFormat.PDF,
            includeNotesAndTags = false,
        ),
    )
    private val generationFlow = MutableStateFlow(GenerationUiState())
    private val recordsStateFlow = MutableStateFlow<RecordsLoadState>(RecordsLoadState.Loading)
    private val latestSettingsFlow = MutableStateFlow(UserSettings())
    private val activeMemberFlow = MutableStateFlow(
        FamilyMember(
            id = FamilyMemberLimits.DEFAULT_MEMBER_ID,
            name = FamilyMemberLimits.DEFAULT_MEMBER_NAME,
            avatarColorIndex = 0,
            createdAt = 0L,
            updatedAt = 0L,
        ),
    )
    private val generationCounter = AtomicLong(0L)
    private var recordsJob: Job? = null
    private var settingsJob: Job? = null

    init {
        observeMemberAndData()
        scheduleAutoRefresh()
    }

    private fun observeMemberAndData() {
        recordsJob?.cancel()
        settingsJob?.cancel()
        recordsJob = viewModelScope.launch {
            var lastMemberId: Long? = null
            familyMemberRepository.activeMember
                .flatMapLatest { member ->
                    activeMemberFlow.value = member
                    if (lastMemberId != null && lastMemberId != member.id) {
                        invalidateArtifact()
                    }
                    lastMemberId = member.id
                    recordsStateFlow.value = RecordsLoadState.Loading
                    glucoseRepository.observeByMember(member.id)
                        .map<List<GlucoseRecord>, RecordsLoadState> { RecordsLoadState.Loaded(it) }
                        .catch { emit(RecordsLoadState.Error("读取记录失败，请稍后重试")) }
                }
                .collect { state ->
                    recordsStateFlow.value = state
                }
        }
        settingsJob = viewModelScope.launch {
            familyMemberRepository.activeMember
                .flatMapLatest { member ->
                    settingsRepository.observeSettingsForMember(member.id)
                }
                .catch { }
                .collect { settings ->
                    val prev = latestSettingsFlow.value
                    latestSettingsFlow.value = settings
                    val active = generationFlow.value.activeArtifact
                    if (active != null && settings != prev) {
                        invalidateArtifact()
                    }
                }
        }
    }

    private fun scheduleAutoRefresh() {
        viewModelScope.launch {
            combine(recordsStateFlow, timeContextFlow) { loadState, ctx ->
                val records = (loadState as? RecordsLoadState.Loaded)?.records.orEmpty()
                records to ctx
            }.collectLatest { (records, ctx) ->
                val nextMidnight = ctx.today.plusDays(1).atStartOfDay(ctx.zoneId).toInstant().toEpochMilli()
                val nextFutureRecord = records
                    .asSequence()
                    .map { it.measuredAt }
                    .filter { it > ctx.nowMillis }
                    .minOrNull()
                val nextWake = listOfNotNull(nextMidnight, nextFutureRecord).minOrNull() ?: return@collectLatest
                val waitMs = (nextWake - System.currentTimeMillis() + 50L)
                    .coerceIn(50L, MAX_WAKE_DELAY_MS)
                delay(waitMs)
                timeContextFlow.value = ExportTimeContext.now()
            }
        }
    }

    val uiState: StateFlow<ExportReportUiState> = combine(
        activeMemberFlow,
        recordsStateFlow,
        latestSettingsFlow,
        timeContextFlow,
        configFlow,
        generationFlow,
    ) { values ->
        val member = values[0] as FamilyMember
        val loadState = values[1] as RecordsLoadState
        val settings = values[2] as UserSettings
        val ctx = values[3] as ExportTimeContext
        val config = values[4] as ExportConfigSelection
        val gen = values[5] as GenerationUiState
        val (startDate, endDate) = resolveDateBounds(config, ctx.today)
        val dateRangeText =
            "${startDate.format(ExportDateFormats.SLASH_FULL)} – ${endDate.format(ExportDateFormats.SLASH_FULL)}"

        when (loadState) {
            RecordsLoadState.Loading -> ExportReportUiState(
                activeMember = member,
                step = gen.step,
                isLoading = true,
                loadError = null,
                timeContext = ctx,
                settings = settings,
                selectedPreset = config.preset,
                startDate = startDate,
                endDate = endDate,
                dateRangeText = dateRangeText,
                format = config.format,
                includeNotesAndTags = config.includeNotesAndTags,
                generating = gen.generating,
                generationError = gen.generationError,
                savingToFile = gen.savingToFile,
                activeArtifact = gen.activeArtifact,
            )
            is RecordsLoadState.Error -> ExportReportUiState(
                activeMember = member,
                step = gen.step,
                isLoading = false,
                loadError = loadState.message,
                timeContext = ctx,
                settings = settings,
                selectedPreset = config.preset,
                startDate = startDate,
                endDate = endDate,
                dateRangeText = dateRangeText,
                format = config.format,
                includeNotesAndTags = config.includeNotesAndTags,
                generating = gen.generating,
                generationError = gen.generationError,
                savingToFile = gen.savingToFile,
                activeArtifact = gen.activeArtifact,
            )
            is RecordsLoadState.Loaded -> {
                val visibleAll = loadState.records.filter { it.measuredAt <= ctx.nowMillis }
                val windowRecords = filterRecordsForWindow(
                    allRecords = loadState.records,
                    startDate = startDate,
                    endDate = endDate,
                    zoneId = ctx.zoneId,
                    nowMillis = ctx.nowMillis,
                )
                val recordedDays = windowRecords
                    .map { Instant.ofEpochMilli(it.measuredAt).atZone(ctx.zoneId).toLocalDate() }
                    .distinct()
                    .size

                ExportReportUiState(
                    activeMember = member,
                    step = gen.step,
                    isLoading = false,
                    loadError = null,
                    timeContext = ctx,
                    settings = settings,
                    selectedPreset = config.preset,
                    startDate = startDate,
                    endDate = endDate,
                    dateRangeText = dateRangeText,
                    format = config.format,
                    includeNotesAndTags = config.includeNotesAndTags,
                    hasAnyVisibleRecord = visibleAll.isNotEmpty(),
                    recordedDaysCount = recordedDays,
                    recordCount = windowRecords.size,
                    generating = gen.generating,
                    generationError = gen.generationError,
                    savingToFile = gen.savingToFile,
                    activeArtifact = gen.activeArtifact,
                )
            }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = ExportReportUiState(
            selectedPreset = initialPreset,
        ),
    )

    fun refreshTimeContext() {
        timeContextFlow.value = ExportTimeContext.now()
    }

    fun retryLoad() {
        observeMemberAndData()
    }

    fun selectPreset(preset: ExportPresetRange) {
        if (generationFlow.value.generating) return
        invalidateArtifact()
        configFlow.value = configFlow.value.copy(
            preset = preset,
            customStart = null,
            customEnd = null,
        )
    }

    fun applyCustomDateRange(startDate: LocalDate, endDate: LocalDate): String? {
        val today = timeContextFlow.value.today
        val error = validateCustomDateRange(startDate, endDate, today)
        if (error != null) return error
        if (generationFlow.value.generating) return "正在生成报告，请稍候"
        invalidateArtifact()
        configFlow.value = configFlow.value.copy(
            preset = null,
            customStart = startDate,
            customEnd = endDate,
        )
        return null
    }

    fun selectFormat(format: ExportFormat) {
        if (generationFlow.value.generating) return
        if (configFlow.value.format != format) {
            invalidateArtifact()
            configFlow.value = configFlow.value.copy(format = format)
        }
    }

    fun setIncludeNotesAndTags(include: Boolean) {
        if (generationFlow.value.generating) return
        if (configFlow.value.includeNotesAndTags != include) {
            invalidateArtifact()
            configFlow.value = configFlow.value.copy(includeNotesAndTags = include)
        }
    }

    fun backToConfig() {
        if (generationFlow.value.step == ExportStep.PREVIEW) {
            generationFlow.value = generationFlow.value.copy(step = ExportStep.CONFIG)
        }
    }

    fun generateAndPreview() {
        if (generationFlow.value.generating) return
        val loaded = recordsStateFlow.value as? RecordsLoadState.Loaded ?: return
        val ctx = ExportTimeContext.now()
        timeContextFlow.value = ctx
        val config = configFlow.value
        val settings = latestSettingsFlow.value
        val (startDate, endDate) = resolveDateBounds(config, ctx.today)

        val member = activeMemberFlow.value
        val snapshot = buildExportSnapshot(
            memberId = member.id,
            memberName = member.name,
            allRecords = loaded.records,
            settings = settings,
            startDate = startDate,
            endDate = endDate,
            format = config.format,
            includeNotesAndTags = config.includeNotesAndTags,
            zoneId = ctx.zoneId,
            nowMillis = ctx.nowMillis,
        )
        if (snapshot == null) {
            generationFlow.value = generationFlow.value.copy(
                generationError = "所选周期内没有可导出的测量记录",
            )
            return
        }

        val token = generationCounter.incrementAndGet()
        val previousActiveFile = generationFlow.value.activeArtifact?.file
        generationFlow.value = generationFlow.value.copy(
            generating = true,
            generationError = null,
        )

        viewModelScope.launch {
            try {
                val artifact = fileManager.generateReportFile(
                    snapshot = snapshot,
                    generationId = token,
                    activeFile = previousActiveFile,
                )
                if (generationCounter.get() != token) return@launch
                generationFlow.value = generationFlow.value.copy(
                    step = ExportStep.PREVIEW,
                    generating = false,
                    generationError = null,
                    activeArtifact = artifact,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (generationCounter.get() != token) return@launch
                generationFlow.value = generationFlow.value.copy(
                    generating = false,
                    generationError = "报告生成失败，请重试",
                )
            }
        }
    }

    fun saveActiveArtifactToUri(
        targetUri: Uri,
        onSuccess: () -> Unit,
        onError: (String) -> Unit,
    ) {
        val artifact = generationFlow.value.activeArtifact
        if (artifact == null) {
            onError("暂无可保存的报告，请重新生成")
            return
        }
        if (generationFlow.value.savingToFile) return
        generationFlow.value = generationFlow.value.copy(savingToFile = true)
        viewModelScope.launch {
            try {
                fileManager.writeArtifactToUri(artifact, targetUri)
                onSuccess()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onError("保存失败，请重试")
            } finally {
                generationFlow.value = generationFlow.value.copy(savingToFile = false)
            }
        }
    }

    private fun invalidateArtifact() {
        generationCounter.incrementAndGet()
        generationFlow.value = generationFlow.value.copy(
            step = ExportStep.CONFIG,
            generationError = null,
            activeArtifact = null,
        )
    }

    private fun resolveDateBounds(
        config: ExportConfigSelection,
        today: LocalDate,
    ): Pair<LocalDate, LocalDate> {
        val preset = config.preset
        if (preset != null) {
            return today.minusDays((preset.days - 1).toLong()) to today
        }
        val start = config.customStart ?: today.minusDays(13)
        val end = config.customEnd ?: today
        val clampedEnd = if (end.isAfter(today)) today else end
        val clampedStart = if (start.isAfter(clampedEnd)) clampedEnd else start
        return clampedStart to clampedEnd
    }
}
