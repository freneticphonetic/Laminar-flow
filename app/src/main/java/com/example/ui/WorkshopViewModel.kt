package com.example.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.WorkshopDatabase
import com.example.data.WorkshopRepository
import com.example.data.WorkshopSettings
import com.example.engine.AuthoringOperations
import com.example.engine.ActionStep
import com.example.engine.DataField
import com.example.engine.DataRecord
import com.example.engine.DataRelationship
import com.example.engine.DataTypeSchema
import com.example.engine.DefaultHttpTransport
import com.example.engine.DrawingOperations
import com.example.engine.FieldType
import com.example.engine.HttpAuthType
import com.example.engine.HttpRequestSpec
import com.example.engine.HttpTransport
import com.example.engine.JsonPathHelper
import com.example.engine.MediaPlaylistCodec
import com.example.engine.ObjectKind
import com.example.engine.ProjectLens
import com.example.engine.ProjectSerializer
import com.example.engine.PropertyValue
import com.example.engine.RelationshipKind
import com.example.engine.ReusableComponent
import com.example.engine.RuntimeEffect
import com.example.engine.RuntimeState
import com.example.engine.StarterTemplates
import com.example.engine.ToneSynthesizer
import com.example.engine.WorkshopObject
import com.example.engine.WorkshopProject
import com.example.engine.WorkshopRule
import com.example.engine.WorkshopRuntime
import com.example.engine.WorkshopVariable
import com.example.engine.newId
import com.example.media.AndroidMediaPlayerController
import com.example.ui.components.RuntimeObjectCallbacks
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class ProgressiveStage(val stepNum: String, val title: String, val subtitle: String) {
  ASSEMBLE("01", "Assemble", "Drag, arrange, and customize objects"),
  CONNECT("02", "Connect", "Define data types and relationships"),
  PROGRAM("03", "Program", "Construct event-driven rules and logic"),
  EXTEND("04", "Extend", "Inspect blueprint, reuse, and export"),
}

data class WorkshopUiState(
  val projects: List<WorkshopProject> = emptyList(),
  val reusableComponents: List<ReusableComponent> = emptyList(),
  val settings: WorkshopSettings = WorkshopSettings(),
  val activeProjectId: String? = null,
  val selectedObjectId: String? = null,
  val activeStage: ProgressiveStage = ProgressiveStage.ASSEMBLE,
  val isRunning: Boolean = false,
  val runtimeState: RuntimeState? = null,
  val statusToast: String? = null,
) {
  val activeProject: WorkshopProject?
    get() = projects.firstOrNull { it.id == activeProjectId }
}

class WorkshopViewModel(application: Application) : AndroidViewModel(application) {

  private val repository: WorkshopRepository
  private val kvPrefs = application.getSharedPreferences("workshop_kv", Context.MODE_PRIVATE)
  internal var httpTransport: HttpTransport = DefaultHttpTransport
  private var mediaPollJob: Job? = null

  private val _pendingFilePick = MutableStateFlow<RuntimeEffect.PickFile?>(null)
  val pendingFilePick: StateFlow<RuntimeEffect.PickFile?> = _pendingFilePick.asStateFlow()

  private val _pendingFileExport = MutableStateFlow<RuntimeEffect.ExportFile?>(null)
  val pendingFileExport: StateFlow<RuntimeEffect.ExportFile?> = _pendingFileExport.asStateFlow()

  private val mediaController = AndroidMediaPlayerController(
    context = application,
    onStateUpdate = { objectId, isPlaying, posMs, durMs, title, artist, trackIndex ->
      viewModelScope.launch(Dispatchers.Main.immediate) {
        val state = _runtimeState.value ?: return@launch
        val project = uiState.value.activeProject ?: return@launch
        val prevPlaying = state.objects.firstOrNull { it.id == objectId }?.properties?.get("isPlaying")?.asBoolean()
        val triggerEvent = prevPlaying != isPlaying || title != null || trackIndex != null
        val next = WorkshopRuntime.onMediaStateChanged(
          state = state,
          rules = project.rules,
          targetObjectId = objectId,
          isPlaying = isPlaying,
          positionMs = posMs,
          durationMs = durMs,
          title = title,
          artist = artist,
          trackIndex = trackIndex,
          triggerEvent = triggerEvent,
        )
        applyRuntimeResult(state, next, project.rules)
      }
    },
    onError = { objectId, message ->
      viewModelScope.launch(Dispatchers.Main.immediate) {
        val state = _runtimeState.value ?: return@launch
        val project = uiState.value.activeProject ?: return@launch
        val updated = WorkshopRuntime.onObjectPropertyChanged(state, objectId, "isPlaying", PropertyValue.BoolVal(false))
        applyRuntimeResult(state, updated, project.rules)
        showToast("Media error: $message")
      }
    },
  )

  private val _activeProjectId = MutableStateFlow<String?>(null)
  private val _selectedObjectId = MutableStateFlow<String?>(null)
  private val _activeStage = MutableStateFlow(ProgressiveStage.ASSEMBLE)
  private val _isRunning = MutableStateFlow(false)
  private val _runtimeState = MutableStateFlow<RuntimeState?>(null)
  private val _statusToast = MutableStateFlow<String?>(null)

  init {
    val db = WorkshopDatabase.getInstance(application)
    repository = WorkshopRepository(application, db)
    viewModelScope.launch { repository.ensureSeeded() }
  }

  override fun onCleared() {
    mediaPollJob?.cancel()
    mediaController.releaseAll()
    super.onCleared()
  }

  fun consumeFilePick() { _pendingFilePick.value = null }
  fun consumeFileExport() { _pendingFileExport.value = null }

  private fun loadKvMap(): Map<String, String> =
    kvPrefs.all.mapNotNull { (k, v) -> (v as? String)?.let { k to it } }.toMap()

  private fun saveKvEntry(key: String, value: String) {
    kvPrefs.edit().putString(key, value).apply()
  }

  val uiState: StateFlow<WorkshopUiState> =
    combine(
        repository.projectsFlow,
        repository.componentsFlow,
        repository.settingsFlow,
        _activeProjectId,
        _selectedObjectId,
        _activeStage,
        _isRunning,
        _runtimeState,
        _statusToast,
      ) { values ->
        @Suppress("UNCHECKED_CAST")
        WorkshopUiState(
          projects = values[0] as List<WorkshopProject>,
          reusableComponents = values[1] as List<ReusableComponent>,
          settings = values[2] as WorkshopSettings,
          activeProjectId = values[3] as String?,
          selectedObjectId = values[4] as String?,
          activeStage = values[5] as ProgressiveStage,
          isRunning = values[6] as Boolean,
          runtimeState = values[7] as RuntimeState?,
          statusToast = values[8] as String?,
        )
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = WorkshopUiState(),
      )

  fun clearToast() {
    _statusToast.value = null
  }

  fun showToast(msg: String) {
    _statusToast.value = msg
  }

  fun openProject(projectId: String, startInRunner: Boolean = false) {
    _activeProjectId.value = projectId
    _selectedObjectId.value = null
    _activeStage.value = ProgressiveStage.ASSEMBLE
    if (startInRunner) {
      uiState.value.projects.firstOrNull { it.id == projectId }?.let { startProjectRunner(it) }
    } else {
      _isRunning.value = false
      _runtimeState.value = null
    }
  }

  fun closeProject() {
    mediaPollJob?.cancel()
    mediaController.releaseAll()
    _isRunning.value = false
    _runtimeState.value = null
    _activeProjectId.value = null
    _selectedObjectId.value = null
  }

  fun createProject(name: String, lens: ProjectLens, useStarter: Boolean) {
    val cleanName = name.trim().ifBlank { "${lens.label.dropLast(1)} Project" }
    val project =
      if (useStarter) {
        when (lens) {
          ProjectLens.APPLICATION -> StarterTemplates.createApplicationStarter(cleanName)
          ProjectLens.DATABASE -> StarterTemplates.createDatabaseStarter(cleanName)
          ProjectLens.GAME -> StarterTemplates.createGameStarter(cleanName)
          ProjectLens.DOCUMENT -> StarterTemplates.createDocumentStarter(cleanName)
        }
      } else {
        StarterTemplates.createBlank(cleanName, lens)
      }
    viewModelScope.launch {
      repository.saveProject(project)
      _activeProjectId.value = project.id
      _selectedObjectId.value = project.objects.firstOrNull()?.id
      _activeStage.value = ProgressiveStage.ASSEMBLE
    }
  }

  fun duplicateProject(project: WorkshopProject) {
    val copy =
      project.copy(
        id = newId("prj"),
        name = "${project.name} Copy",
        updatedAt = System.currentTimeMillis(),
      )
    viewModelScope.launch {
      repository.saveProject(copy)
      showToast("Duplicated ${project.name}")
    }
  }

  fun deleteProject(projectId: String) {
    viewModelScope.launch {
      if (_activeProjectId.value == projectId) closeProject()
      repository.deleteProject(projectId)
      showToast("Project deleted")
    }
  }

  fun importProjectJson(json: String): Boolean {
    return runCatching {
        val parsed = ProjectSerializer.fromJson(json)
        val imported =
          parsed.copy(
            id = newId("prj"),
            name = "${parsed.name} (Imported)",
            updatedAt = System.currentTimeMillis(),
          )
        viewModelScope.launch {
          repository.saveProject(imported)
          _activeProjectId.value = imported.id
          showToast("Imported ${imported.name}")
        }
        true
      }
      .getOrElse {
        showToast("Invalid project JSON")
        false
      }
  }

  fun setStage(stage: ProgressiveStage) {
    _activeStage.value = stage
  }

  fun selectObject(objectId: String?) {
    _selectedObjectId.value = objectId
  }

  private fun mutateActiveProject(transform: (WorkshopProject) -> WorkshopProject) {
    val id = _activeProjectId.value ?: return
    viewModelScope.launch {
      runCatching { repository.updateProject(id, transform) }
        .onFailure { showToast("Save failed: ${it.message}") }
    }
  }

  fun setFullScreen(value:Boolean) { mutateActiveProject { it.copy(fullScreen=value) } }

  fun renameActiveProject(newName: String) {
    val clean = newName.trim()
    if (clean.isEmpty()) return
    mutateActiveProject { it.copy(name = clean) }
  }

  // --- Stage 01: Objects & Properties ---

  fun addObject(kind: ObjectKind) {
    val current = uiState.value.activeProject ?: return
    val selected = current.objects.firstOrNull { it.id == _selectedObjectId.value }
    val parent = if (AuthoringOperations.canNest(kind)) {
      if (selected?.kind == ObjectKind.AUTHORING_CANVAS) selected.id else selected?.parentId
    } else null
    var obj = runCatching { AuthoringOperations.create(current.objects,kind,parent) }.getOrElse { showToast(it.message ?: "Cannot create object");return }
    if (kind == ObjectKind.RECORD_LIST && current.tables.isNotEmpty()) {
      obj =
        obj.copy(
          properties =
            obj.properties +
              ("tableId" to PropertyValue.TextVal(current.tables.first().id)) +
              ("title" to PropertyValue.TextVal(current.tables.first().name))
        )
    }
    mutateActiveProject { it.copy(objects = it.objects + obj) }
    _selectedObjectId.value = obj.id
  }

  fun addFromReusableComponent(component: ReusableComponent) {
    val newObjId = newId("obj")
    val clonedObj =
      component.obj.copy(
        id = newObjId,
        name = component.name,
        x = 0.10f,
        y = 0.15f,
        parentId = null,
      )
    val clonedRules =
      component.attachedRules.map { rule ->
        rule.copy(
          id = newId("rul"),
          sourceObjectId = if (rule.sourceObjectId == component.obj.id) newObjId else rule.sourceObjectId,
          actions =
            rule.actions.map { act ->
              act.copy(
                id = newId("act"),
                targetId = if (act.targetId == component.obj.id) newObjId else act.targetId,
              )
            },
        )
      }
    mutateActiveProject {
      it.copy(objects = it.objects + clonedObj, rules = it.rules + clonedRules)
    }
    _selectedObjectId.value = newObjId
    showToast("Added ${component.name}")
  }

  fun moveObject(objectId: String, dx: Float, dy: Float) {
    val snap = uiState.value.settings.gridSnap
    mutateActiveProject { proj ->
      proj.copy(objects = proj.objects.map{ if(it.id==objectId) AuthoringOperations.move(it,dx,dy,snap) else it })
    }
  }

  fun duplicateObject(obj:WorkshopObject) {
    val project=uiState.value.activeProject ?: return
    val parent=obj.parentId
    val fresh=runCatching { AuthoringOperations.create(project.objects,obj.kind,parent,obj.name) }.getOrElse{showToast(it.message ?: "Cannot duplicate");return}
    val copy=AuthoringOperations.move(fresh.copy(properties=obj.properties,widthFraction=obj.widthFraction,heightDp=obj.heightDp,rotationDegrees=obj.rotationDegrees,fillHeight=obj.fillHeight,x=obj.x,y=obj.y),.04f,.04f)
    mutateActiveProject{it.copy(objects=it.objects+copy)}
    _selectedObjectId.value=copy.id
  }

  fun updateObject(updatedObj: WorkshopObject) {
    mutateActiveProject { proj -> proj.copy(objects=AuthoringOperations.update(proj.objects,updatedObj)) }
  }

  private fun removeTargets(steps: List<ActionStep>, id: String): List<ActionStep> =
    steps.filterNot { it.targetId == id }.map { it.copy(nestedSteps = removeTargets(it.nestedSteps, id),elseSteps=removeTargets(it.elseSteps,id)) }

  fun deleteObject(objectId: String) {
    mutateActiveProject { proj ->
      val kept=AuthoringOperations.delete(proj.objects,objectId)
      val removed=proj.objects.map{it.id}.toSet()-kept.map{it.id}.toSet()
      proj.copy(objects=kept,
        rules=proj.rules.filterNot{it.sourceObjectId in removed || it.secondaryObjectId in removed}.map{ rule ->
          rule.copy(actions=removed.fold(rule.actions){steps,id->removeTargets(steps,id)})
        },
        relationships=proj.relationships.filterNot{it.sourceId in removed||it.targetId in removed})
    }
    if (_selectedObjectId.value == objectId || uiState.value.activeProject?.objects?.any{it.id==_selectedObjectId.value&&it.parentId==objectId}==true) _selectedObjectId.value = null
  }

  fun saveObjectAsReusable(obj: WorkshopObject) {
    val proj = uiState.value.activeProject ?: return
    val attachedRules = proj.rules.filter { it.sourceObjectId == obj.id }
    val comp =
      ReusableComponent(
        name = obj.name,
        category = obj.kind.category,
        obj = obj,
        attachedRules = attachedRules,
      )
    viewModelScope.launch {
      repository.saveReusableComponent(comp)
      showToast("Saved \"${obj.name}\" to Reusable Library")
    }
  }

  fun deleteReusableComponent(componentId: String) {
    viewModelScope.launch { repository.deleteReusableComponent(componentId) }
  }

  // --- Stage 02: Data Types, Records & Relationships ---

  fun addTable(name: String) {
    val clean = name.trim()
    if (clean.isEmpty()) return
    val table =
      DataTypeSchema(
        name = clean,
        fields = listOf(DataField(name = "Name", type = FieldType.TEXT)),
      )
    mutateActiveProject { it.copy(tables = it.tables + table) }
  }

  fun addFieldToTable(tableId: String, fieldName: String, type: FieldType, targetTableId: String?) {
    val clean = fieldName.trim()
    if (clean.isEmpty()) return
    val field = DataField(name = clean, type = type, targetTableId = targetTableId)
    mutateActiveProject { proj ->
      val updatedTables =
        proj.tables.map { tbl ->
          if (tbl.id == tableId) tbl.copy(fields = tbl.fields + field) else tbl
        }
      val extraRel =
        if (type == FieldType.REFERENCE && targetTableId != null) {
          val srcName = proj.tables.firstOrNull { it.id == tableId }?.name ?: "Table"
          val dstName = proj.tables.firstOrNull { it.id == targetTableId }?.name ?: "Target"
          listOf(
            DataRelationship(
              name = "$srcName -> $dstName",
              kind = RelationshipKind.TABLE_LINK,
              sourceId = tableId,
              sourceDetail = "$srcName.$clean",
              targetId = targetTableId,
              targetDetail = dstName,
            )
          )
        } else emptyList()
      proj.copy(tables = updatedTables, relationships = proj.relationships + extraRel)
    }
  }

  fun deleteTable(tableId: String) {
    mutateActiveProject { proj ->
      proj.copy(
        tables = proj.tables.filterNot { it.id == tableId },
        records = proj.records.filterNot { it.tableId == tableId },
        rules = proj.rules.map { it.copy(actions = removeTargets(it.actions, tableId)) },
        relationships =
          proj.relationships.filterNot { it.sourceId == tableId || it.targetId == tableId },
      )
    }
  }

  fun addRecord(tableId: String, values: Map<String, String>) {
    val rec = DataRecord(tableId = tableId, values = values)
    mutateActiveProject { it.copy(records = listOf(rec) + it.records) }
  }

  fun deleteRecord(recordId: String) {
    mutateActiveProject { it.copy(records = it.records.filterNot { r -> r.id == recordId }) }
  }

  fun addPropertyBinding(
    sourceDetail: String,
    targetObjectId: String,
    targetProperty: String,
    formulaExpr: String,
  ) {
    mutateActiveProject { proj ->
      val targetObj = proj.objects.firstOrNull { it.id == targetObjectId }
      val updatedObjects =
        proj.objects.map { obj ->
          if (obj.id == targetObjectId) {
            obj.copy(
              properties = obj.properties + (targetProperty to PropertyValue.TextVal(formulaExpr))
            )
          } else obj
        }
      val rel =
        DataRelationship(
          name = "${targetObj?.name ?: "Object"} <- $sourceDetail",
          kind = RelationshipKind.PROPERTY_BINDING,
          sourceId = newId("src"),
          sourceDetail = sourceDetail,
          targetId = targetObjectId,
          targetDetail = "${targetObj?.name ?: "Object"}.$targetProperty",
        )
      proj.copy(objects = updatedObjects, relationships = proj.relationships + rel)
    }
  }

  fun deleteRelationship(relId: String) {
    mutateActiveProject { it.copy(relationships = it.relationships.filterNot { r -> r.id == relId }) }
  }

  // --- Stage 03: Rules & Variables ---

  fun upsertRule(rule: WorkshopRule) {
    mutateActiveProject { proj ->
      val exists = proj.rules.any { it.id == rule.id }
      val updated =
        if (exists) proj.rules.map { if (it.id == rule.id) rule else it }
        else proj.rules + rule
      proj.copy(rules = updated)
    }
  }

  fun deleteRule(ruleId: String) {
    mutateActiveProject { it.copy(rules = it.rules.filterNot { r -> r.id == ruleId }) }
  }

  fun addVariable(name: String, initialValue: String, valueType:String, persistent:Boolean) {
    val clean = name.trim().replace(" ", "_")
    if (clean.isEmpty()) return
    val v = WorkshopVariable(name = clean, initialValue = initialValue,valueType=valueType,persistent=persistent)
    mutateActiveProject { if(it.variables.any{old->old.name.equals(clean,true)}) it else it.copy(variables = it.variables + v) }
  }

  fun deleteVariable(varId: String) {
    mutateActiveProject { it.copy(variables = it.variables.filterNot { v -> v.id == varId }) }
  }

  // --- Stage 04: Direct Source Edit ---

  fun applyRawJsonEdit(rawJson: String): Boolean {
    val active = uiState.value.activeProject ?: return false
    return runCatching {
        val parsed = ProjectSerializer.fromJson(rawJson).copy(id = active.id)
        viewModelScope.launch {
          repository.saveProject(parsed)
          showToast("Applied project source")
        }
        true
      }
      .getOrElse {
        showToast("JSON parse error: ${it.message ?: "invalid syntax"}")
        false
      }
  }

  // --- Settings ---

  fun toggleGridSnap() {
    viewModelScope.launch {
      repository.updateSettings { it.copy(gridSnap = !it.gridSnap) }
    }
  }

  fun toggleSoundEffects() {
    viewModelScope.launch {
      repository.updateSettings { it.copy(soundEffects = !it.soundEffects) }
    }
  }

  fun toggleLearningHints() {
    viewModelScope.launch {
      repository.updateSettings { it.copy(showLearningHints = !it.showLearningHints) }
    }
  }

  // --- Live Execution Runner ---

  fun startRunner() {
    val project = uiState.value.activeProject ?: return
    startProjectRunner(project)
  }

  private fun startProjectRunner(project: WorkshopProject) {
    mediaPollJob?.cancel()
    mediaController.releaseAll()
    val started = WorkshopRuntime.startProject(project, loadKvMap())
    _isRunning.value = true
    applyRuntimeResult(null, started, project.rules)
    mediaPollJob = viewModelScope.launch {
      while (isActive && _isRunning.value) {
        delay(500L)
        mediaController.pollPositions()
      }
    }
  }

  fun stopRunner(persistRecords: Boolean = true) {
    val runState = _runtimeState.value
    val project = uiState.value.activeProject
    if (persistRecords && runState != null && project != null) {
      persistRuntimeChanges(null, runState)
    }
    mediaPollJob?.cancel()
    mediaController.releaseAll()
    _pendingFilePick.value = null
    _pendingFileExport.value = null
    _isRunning.value = false
    _runtimeState.value = null
  }

  fun resetRunner() {
    val project = uiState.value.activeProject ?: return
    val current = _runtimeState.value
    val base = com.example.engine.DrawingOperations.merge(
      current?.authoring?.savedChildren?.let { AuthoringOperations.mergeChildren(project, it) } ?: project,
      current?.savedDrawings.orEmpty(),
    )
    startProjectRunner(
      (current?.let { com.example.engine.VariablePersistence.merge(base, it) } ?: base)
        .copy(records = current?.records ?: project.records)
    )
  }

  private fun applyRuntimeResult(old: RuntimeState?, next: RuntimeState, rules: List<WorkshopRule>) {
    playQueuedSounds(next)
    val effects = next.pendingEffects
    val clean = next.copy(soundQueue = emptyList(), pendingEffects = emptyList())
    _runtimeState.value = clean
    persistRuntimeChanges(old, clean)
    if (effects.isNotEmpty()) {
      drainEffects(clean, effects, rules)
    }
  }

  private fun drainEffects(state: RuntimeState, effects: List<RuntimeEffect>, rules: List<WorkshopRule>) {
    effects.forEach { effect ->
      when (effect) {
        is RuntimeEffect.HttpRequest -> {
          viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { httpTransport.execute(effect.spec) }
            val latest = _runtimeState.value ?: return@launch
            if (!_isRunning.value) return@launch
            val next = WorkshopRuntime.onHttpResult(latest, rules, effect.spec.targetObjectId, result, effect.spec.responseVar)
            applyRuntimeResult(latest, next, rules)
          }
        }
        is RuntimeEffect.MediaCommand -> {
          val playerObj = state.objects.firstOrNull { it.id == effect.targetObjectId }
          val loop = playerObj?.properties?.get("loop")?.asBoolean() ?: false
          val volume = (playerObj?.properties?.get("volume")?.asDouble(0.8) ?: 0.8).toFloat()
          val tracks = MediaPlaylistCodec.decode(playerObj?.properties?.get("playlist")?.asString().orEmpty())
          val trackIndex = (playerObj?.properties?.get("trackIndex")?.asDouble(0.0) ?: 0.0).toInt()
          mediaController.handleCommand(
            objectId = effect.targetObjectId,
            command = effect.command,
            value = effect.value,
            extra = effect.extra,
            loop = loop,
            currentVolume = volume,
            tracks = tracks,
            trackIndex = trackIndex,
          )
        }
        is RuntimeEffect.PickFile -> _pendingFilePick.value = effect
        is RuntimeEffect.ExportFile -> _pendingFileExport.value = effect
        is RuntimeEffect.SaveKv -> saveKvEntry(effect.key, effect.value)
      }
    }
  }

  fun buildRuntimeCallbacks(): RuntimeObjectCallbacks = RuntimeObjectCallbacks(
    onMediaCommand = ::mediaCommandInRun,
    onHttpTrigger = ::triggerHttpInRun,
    onPickFile = ::requestPickFileInRun,
    onExportFile = ::requestExportFileInRun,
    onTouchPad = ::touchPadInRun,
    onTimerToggle = ::toggleTimerInRun,
    onDrawingQuickAction = ::drawingQuickActionInRun,
  )

  fun mediaCommandInRun(objectId: String, command: String, value: String) {
    val state = _runtimeState.value ?: return
    val project = uiState.value.activeProject ?: return
    val obj = state.objects.firstOrNull { it.id == objectId } ?: return
    val tracks = MediaPlaylistCodec.decode(obj.properties["playlist"]?.asString().orEmpty())
    val curIdx = (obj.properties["trackIndex"]?.asDouble(0.0) ?: 0.0).toInt()
    val loop = obj.properties["loop"]?.asBoolean() ?: false
    val vol = (obj.properties["volume"]?.asDouble(0.8) ?: 0.8).toFloat()
    var nextState = state
    when (command) {
      "play" -> {
        val url = value.ifBlank { obj.properties["url"]?.asString().orEmpty() }
          .ifBlank { tracks.getOrNull(curIdx)?.uri.orEmpty() }
        nextState = WorkshopRuntime.onObjectPropertyChanged(nextState, objectId, "isPlaying", PropertyValue.BoolVal(url.isNotBlank()))
        applyRuntimeResult(state, nextState, project.rules)
        mediaController.handleCommand(objectId, "play", url, obj.properties["title"]?.asString().orEmpty(), loop, vol, tracks, curIdx)
      }
      "pause" -> {
        nextState = WorkshopRuntime.onObjectPropertyChanged(nextState, objectId, "isPlaying", PropertyValue.BoolVal(false))
        applyRuntimeResult(state, nextState, project.rules)
        mediaController.handleCommand(objectId, "pause", "", "", loop, vol, tracks, curIdx)
      }
      "stop" -> {
        nextState = WorkshopRuntime.onObjectPropertyChanged(nextState, objectId, "isPlaying", PropertyValue.BoolVal(false))
        nextState = WorkshopRuntime.onObjectPropertyChanged(nextState, objectId, "positionMs", PropertyValue.NumberVal(0.0))
        applyRuntimeResult(state, nextState, project.rules)
        mediaController.handleCommand(objectId, "stop", "", "", loop, vol, tracks, curIdx)
      }
      "seek" -> {
        val ms = value.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
        nextState = WorkshopRuntime.onObjectPropertyChanged(nextState, objectId, "positionMs", PropertyValue.NumberVal(ms.toDouble()))
        applyRuntimeResult(state, nextState, project.rules)
        mediaController.handleCommand(objectId, "seek", ms.toString(), "", loop, vol, tracks, curIdx)
      }
      "volume" -> {
        val v = (value.toFloatOrNull() ?: 0.8f).coerceIn(0f, 1f)
        nextState = WorkshopRuntime.onObjectPropertyChanged(nextState, objectId, "volume", PropertyValue.NumberVal(v.toDouble()))
        applyRuntimeResult(state, nextState, project.rules)
        mediaController.handleCommand(objectId, "volume", v.toString(), "", loop, v, tracks, curIdx)
      }
      "next", "prev" -> {
        if (tracks.isEmpty()) return
        val delta = if (command == "next") 1 else -1
        val idx = ((curIdx + delta) % tracks.size + tracks.size) % tracks.size
        val track = tracks[idx]
        nextState = WorkshopRuntime.onMediaStateChanged(
          state = nextState,
          rules = project.rules,
          targetObjectId = objectId,
          isPlaying = true,
          positionMs = 0L,
          durationMs = track.durationMs,
          title = track.title,
          artist = track.artist,
          trackIndex = idx,
        )
        nextState = WorkshopRuntime.onObjectPropertyChanged(nextState, objectId, "url", PropertyValue.TextVal(track.uri))
        applyRuntimeResult(state, nextState, project.rules)
        mediaController.handleCommand(objectId, command, track.uri, track.title, loop, vol, tracks, idx)
      }
    }
  }

  fun triggerHttpInRun(objectId: String) {
    val state = _runtimeState.value ?: return
    val project = uiState.value.activeProject ?: return
    val obj = state.objects.firstOrNull { it.id == objectId } ?: return
    val url = obj.properties["url"]?.asString().orEmpty().trim()
    if (url.isBlank()) {
      showToast("Set a URL on ${obj.name} first")
      return
    }
    val authName = obj.properties["authType"]?.asString().orEmpty()
    val authType = runCatching { HttpAuthType.valueOf(authName) }.getOrDefault(HttpAuthType.NONE)
    val spec = HttpRequestSpec(
      targetObjectId = objectId,
      method = obj.properties["method"]?.asString().orEmpty().ifBlank { "GET" },
      url = url,
      authType = authType,
      authValue = obj.properties["authValue"]?.asString().orEmpty(),
      authHeaderName = obj.properties["authHeaderName"]?.asString().orEmpty().ifBlank { "X-API-Key" },
      headers = JsonPathHelper.parseKeyValues(obj.properties["headers"]?.asString().orEmpty()),
      params = JsonPathHelper.parseKeyValues(obj.properties["params"]?.asString().orEmpty()),
      body = obj.properties["body"]?.asString().orEmpty(),
    )
    val loading = WorkshopRuntime.onObjectPropertyChanged(state, objectId, "isLoading", PropertyValue.BoolVal(true))
    applyRuntimeResult(state, loading, project.rules)
    drainEffects(loading, listOf(RuntimeEffect.HttpRequest(spec)), project.rules)
  }

  fun requestPickFileInRun(objectId: String) {
    val state = _runtimeState.value ?: return
    val obj = state.objects.firstOrNull { it.id == objectId } ?: return
    val mime = obj.properties["mimeType"]?.asString().orEmpty().ifBlank { "*/*" }
    _pendingFilePick.value = RuntimeEffect.PickFile(objectId, mime)
  }

  fun onFilePickedResult(objectId: String, fileName: String, fileSize: Long, content: String) {
    val state = _runtimeState.value ?: return
    val project = uiState.value.activeProject ?: return
    val next = WorkshopRuntime.onFilePicked(state, project.rules, objectId, fileName, fileSize, content)
    applyRuntimeResult(state, next, project.rules)
  }

  fun requestExportFileInRun(objectId: String) {
    val state = _runtimeState.value ?: return
    val obj = state.objects.firstOrNull { it.id == objectId } ?: return
    val fileName = obj.properties["fileName"]?.asString().orEmpty().ifBlank { "export.txt" }
    val content = obj.properties["content"]?.asString().orEmpty()
    val mime = obj.properties["mimeType"]?.asString().orEmpty().ifBlank { "text/plain" }
    _pendingFileExport.value = RuntimeEffect.ExportFile(objectId, fileName, content, mime)
  }

  fun touchPadInRun(objectId: String, dx: Double, dy: Double, direction: String, active: Boolean) {
    val state = _runtimeState.value ?: return
    val project = uiState.value.activeProject ?: return
    val next = WorkshopRuntime.onTouchPadChange(state, project.rules, objectId, dx, dy, direction, active)
    applyRuntimeResult(state, next, project.rules)
  }

  fun toggleTimerInRun(objectId: String, running: Boolean) {
    val state = _runtimeState.value ?: return
    val project = uiState.value.activeProject ?: return
    val next = WorkshopRuntime.onObjectPropertyChanged(state, objectId, "running", PropertyValue.BoolVal(running))
    applyRuntimeResult(state, next, project.rules)
  }

  fun drawingQuickActionInRun(objectId: String, command: String, value: String) {
    val state = _runtimeState.value ?: return
    val project = uiState.value.activeProject ?: return
    val next = WorkshopRuntime.applyDrawingQuickAction(state, objectId, command, value)
    applyRuntimeResult(state, next, project.rules)
  }

  fun tapObjectInRun(objectId: String) {
    val state = _runtimeState.value ?: return
    val project = uiState.value.activeProject ?: return
    val next = WorkshopRuntime.onObjectTapped(state, project.rules, objectId)
    applyRuntimeResult(state, next, project.rules)
  }

  fun changeValueInRun(objectId: String, newValue: PropertyValue) {
    val state = _runtimeState.value ?: return
    val project = uiState.value.activeProject ?: return
    val next = WorkshopRuntime.onObjectValueChanged(state, project.rules, objectId, newValue)
    applyRuntimeResult(state, next, project.rules)
  }

  fun touchInRun(id: String, trigger: com.example.engine.EventTrigger, payload: com.example.engine.TouchPayload) {
    val state = _runtimeState.value ?: return
    val project = uiState.value.activeProject ?: return
    val next = WorkshopRuntime.onTouch(state, project.rules, id, trigger, payload)
    applyRuntimeResult(state, next, project.rules)
  }

  fun dragObjectInRun(objectId: String, newX: Float, newY: Float) {
    val state = _runtimeState.value ?: return
    _runtimeState.value = WorkshopRuntime.onObjectDraggedBy(state, objectId, newX, newY)
  }

  fun stepGameFrame(dtSeconds: Float, stageHeightDp: Float) {
    val state = _runtimeState.value ?: return
    val project = uiState.value.activeProject ?: return
    val next = WorkshopRuntime.stepFrame(state, project.rules, dtSeconds, stageHeightDp)
    applyRuntimeResult(state, next, project.rules)
  }

  private fun persistRuntimeChanges(old: RuntimeState?, next: RuntimeState) {
    val saved = next.authoring.savedChildren
    if (uiState.value.activeProject?.let { com.example.engine.VariablePersistence.changed(it, next) } == true || next.drawingRevision != (old?.drawingRevision ?: 0L) || next.records != old?.records || (saved != null && next.authoring.saveRevision != old?.authoring?.saveRevision)) {
      mutateActiveProject { project ->
        val updated = if (saved != null && next.authoring.saveRevision != old?.authoring?.saveRevision) AuthoringOperations.mergeChildren(project, saved) else project
        com.example.engine.VariablePersistence.merge(DrawingOperations.merge(updated, next.savedDrawings).copy(records = next.records), next)
      }
    }
  }
  fun selectAuthoredObject(id: String) { _runtimeState.value?.let { _runtimeState.value = AuthoringOperations.select(it, id) } }
  fun inspectAuthoredObject() { _runtimeState.value?.let { _runtimeState.value = AuthoringOperations.inspect(it, AuthoringOperations.SELECTED) } }
  fun dismissAuthoredInspector() { _runtimeState.value?.let { _runtimeState.value = it.copy(authoring = it.authoring.copy(inspectId = null)) } }
  fun applyAuthoredInspector(obj: WorkshopObject) { _runtimeState.value?.let { _runtimeState.value = AuthoringOperations.applyInspector(it, obj) } }

  private fun playQueuedSounds(state: RuntimeState) {
    if (uiState.value.settings.soundEffects) {
      state.soundQueue.forEach { (freq, dur) -> ToneSynthesizer.playTone(freq, dur) }
    }
  }
}
