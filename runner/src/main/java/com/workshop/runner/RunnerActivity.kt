package com.workshop.runner

import android.os.Bundle
import android.provider.OpenableColumns
import android.util.AtomicFile
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import com.example.engine.*
import com.example.media.AndroidMediaPlayerController
import com.example.ui.components.RuntimeObjectCallbacks
import com.example.ui.screens.WorkshopRunnerScreen
import com.example.ui.theme.WorkshopTheme
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

class RunnerActivity : ComponentActivity() {
  private lateinit var project: WorkshopProject
  private var state by mutableStateOf<RuntimeState?>(null)
  private lateinit var recordsFile: AtomicFile
  private lateinit var kvFile: AtomicFile
  private lateinit var mediaController: AndroidMediaPlayerController
  private var mediaPollJob: Job? = null
  private var pendingPick by mutableStateOf<RuntimeEffect.PickFile?>(null)
  private var pendingExport by mutableStateOf<RuntimeEffect.ExportFile?>(null)

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    recordsFile = AtomicFile(File(filesDir, "records.json"))
    kvFile = AtomicFile(File(filesDir, "kv_store.json"))
    mediaController = AndroidMediaPlayerController(
      context = applicationContext,
      onStateUpdate = { objId, playing, pos, dur, title, artist, trackIdx ->
        val cur = state ?: return@AndroidMediaPlayerController
        accept(
          WorkshopRuntime.onMediaStateChanged(
            state = cur,
            rules = project.rules,
            targetObjectId = objId,
            isPlaying = playing,
            positionMs = pos,
            durationMs = dur,
            title = title,
            artist = artist,
            trackIndex = trackIdx,
            triggerEvent = title != null || !playing,
          )
        )
      },
      onError = { _, msg ->
        val cur = state ?: return@AndroidMediaPlayerController
        state = cur.copy(messages = (cur.messages + RuntimeMessage(text = msg)).takeLast(4))
      },
    )

    val loaded = runCatching {
      val source = assets.open("project.json").bufferedReader().use { it.readText() }
      val original = ProjectSerializer.fromJson(source)
      val saved = if (recordsFile.baseFile.exists()) ProjectSerializer.fromJson(recordsFile.openRead().bufferedReader().use { it.readText() }) else null
      project = if (saved != null) DrawingOperations.merge(AuthoringOperations.mergeChildren(original, AuthoringOperations.children(saved.objects)), saved.objects.filter { it.kind == ObjectKind.DRAWING_SURFACE }.mapNotNull { o -> o.properties[DrawingOperations.STORED]?.asString()?.let { o.id to it } }.toMap() + (DrawingOperations.STAGE to saved.stageDrawing)).copy(records = saved.records, variables = original.variables.map { v -> if (v.persistent) v.copy(storedValue = saved.variables.firstOrNull { it.id == v.id }?.storedValue ?: v.storedValue) else v }) else original
      accept(WorkshopRuntime.startProject(project, loadKv()))
      mediaPollJob = lifecycleScope.launch {
        while (isActive) {
          delay(500L)
          mediaController.pollPositions()
        }
      }
    }

    setContent {
      WorkshopTheme {
        val scope = rememberCoroutineScope()
        var activePick by remember { mutableStateOf<RuntimeEffect.PickFile?>(null) }
        var activeExport by remember { mutableStateOf<RuntimeEffect.ExportFile?>(null) }

        val pickLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
          val req = activePick
          activePick = null
          if (uri != null && req != null) {
            scope.launch {
              val res = withContext(Dispatchers.IO) {
                runCatching {
                  var name = "file"
                  var size = 0L
                  contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                    if (c.moveToFirst()) {
                      name = c.getString(0) ?: name
                      if (!c.isNull(1)) size = c.getLong(1)
                    }
                  }
                  val bytes = contentResolver.openInputStream(uri)?.use { stream ->
                    val maxBytes = 512_000
                    val buffer = ByteArrayOutputStream()
                    val chunk = ByteArray(8192)
                    var total = 0
                    while (total < maxBytes) {
                      val read = stream.read(chunk, 0, minOf(chunk.size, maxBytes - total))
                      if (read <= 0) break
                      buffer.write(chunk, 0, read)
                      total += read
                    }
                    buffer.toByteArray()
                  } ?: ByteArray(0)
                  if (size <= 0L) size = bytes.size.toLong()
                  Triple(name, size, bytes.toString(Charsets.UTF_8))
                }
              }
              res.onSuccess { (name, size, content) ->
                state?.let { accept(WorkshopRuntime.onFilePicked(it, project.rules, req.targetObjectId, name, size, content)) }
              }.onFailure { err ->
                state?.let { cur -> state = cur.copy(messages = (cur.messages + RuntimeMessage(text = err.message ?: "File read failed")).takeLast(4)) }
              }
            }
          }
        }

        val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri ->
          val req = activeExport
          activeExport = null
          if (uri != null && req != null) {
            scope.launch {
              val res = withContext(Dispatchers.IO) {
                runCatching {
                  contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(req.content.toByteArray(Charsets.UTF_8))
                  } ?: error("Cannot open destination")
                }
              }
              state?.let { cur ->
                val msg = res.fold(
                  onSuccess = { "Saved ${req.fileName}" },
                  onFailure = { "Export failed: ${it.message}" },
                )
                state = cur.copy(messages = (cur.messages + RuntimeMessage(text = msg)).takeLast(4))
              }
            }
          }
        }

        LaunchedEffect(pendingPick) {
          val req = pendingPick ?: return@LaunchedEffect
          activePick = req
          pendingPick = null
          pickLauncher.launch(arrayOf(req.mimeType.ifBlank { "*/*" }, "*/*"))
        }

        LaunchedEffect(pendingExport) {
          val req = pendingExport ?: return@LaunchedEffect
          activeExport = req
          pendingExport = null
          exportLauncher.launch(req.fileName.ifBlank { "export.txt" })
        }

        val callbacks = remember { buildCallbacks() }
        val current = state
        if (loaded.isFailure || current == null) Text("Unable to open project: ${loaded.exceptionOrNull()?.message ?: "Unknown error"}")
        else WorkshopRunnerScreen(
          project = project,
          runtimeState = current,
          standalone = true,
          onStop = { finish() },
          onReset = {
            mediaController.releaseAll()
            accept(WorkshopRuntime.startProject(project.copy(records = state!!.records), loadKv()))
          },
          onTapObject = { id -> accept(WorkshopRuntime.onObjectTapped(state!!, project.rules, id)) },
          onChangeValue = { id, value -> accept(WorkshopRuntime.onObjectValueChanged(state!!, project.rules, id, value)) },
          onTouch = { id, trigger, payload -> accept(WorkshopRuntime.onTouch(state!!, project.rules, id, trigger, payload)) },
          onDragObject = { id, x, y -> accept(WorkshopRuntime.onObjectDraggedBy(state!!, id, x, y)) },
          onTickFrame = { dt, height -> accept(WorkshopRuntime.stepFrame(state!!, project.rules, dt, height)) },
          onAuthoringSelect = { id -> accept(AuthoringOperations.select(state!!, id)) },
          onAuthoringInspect = { accept(AuthoringOperations.inspect(state!!, AuthoringOperations.SELECTED)) },
          onAuthoringDismiss = { val c = state!!; accept(c.copy(authoring = c.authoring.copy(inspectId = null))) },
          onAuthoringApply = { obj -> accept(AuthoringOperations.applyInspector(state!!, obj)) },
          objectCallbacks = callbacks,
        )
      }
    }
  }

  override fun onDestroy() {
    mediaPollJob?.cancel()
    mediaController.releaseAll()
    super.onDestroy()
  }

  private fun buildCallbacks(): RuntimeObjectCallbacks = RuntimeObjectCallbacks(
    onMediaCommand = { objectId, command, value ->
      val cur = state ?: return@RuntimeObjectCallbacks
      val obj = cur.objects.firstOrNull { it.id == objectId } ?: return@RuntimeObjectCallbacks
      val tracks = MediaPlaylistCodec.decode(obj.properties["playlist"]?.asString().orEmpty())
      val curIdx = (obj.properties["trackIndex"]?.asDouble(0.0) ?: 0.0).toInt()
      val loop = obj.properties["loop"]?.asBoolean() ?: false
      val vol = (obj.properties["volume"]?.asDouble(0.8) ?: 0.8).toFloat()
      when (command) {
        "play" -> {
          val url = value.ifBlank { obj.properties["url"]?.asString().orEmpty() }.ifBlank { tracks.getOrNull(curIdx)?.uri.orEmpty() }
          accept(WorkshopRuntime.onObjectPropertyChanged(cur, objectId, "isPlaying", PropertyValue.BoolVal(url.isNotBlank())))
          mediaController.handleCommand(objectId, "play", url, obj.properties["title"]?.asString().orEmpty(), loop, vol, tracks, curIdx)
        }
        "pause" -> {
          accept(WorkshopRuntime.onObjectPropertyChanged(cur, objectId, "isPlaying", PropertyValue.BoolVal(false)))
          mediaController.handleCommand(objectId, "pause", "", "", loop, vol, tracks, curIdx)
        }
        "stop" -> {
          var next = WorkshopRuntime.onObjectPropertyChanged(cur, objectId, "isPlaying", PropertyValue.BoolVal(false))
          next = WorkshopRuntime.onObjectPropertyChanged(next, objectId, "positionMs", PropertyValue.NumberVal(0.0))
          accept(next)
          mediaController.handleCommand(objectId, "stop", "", "", loop, vol, tracks, curIdx)
        }
        "seek" -> {
          val ms = value.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
          accept(WorkshopRuntime.onObjectPropertyChanged(cur, objectId, "positionMs", PropertyValue.NumberVal(ms.toDouble())))
          mediaController.handleCommand(objectId, "seek", ms.toString(), "", loop, vol, tracks, curIdx)
        }
        "volume" -> {
          val v = (value.toFloatOrNull() ?: 0.8f).coerceIn(0f, 1f)
          accept(WorkshopRuntime.onObjectPropertyChanged(cur, objectId, "volume", PropertyValue.NumberVal(v.toDouble())))
          mediaController.handleCommand(objectId, "volume", v.toString(), "", loop, v, tracks, curIdx)
        }
        "next", "prev" -> {
          if (tracks.isEmpty()) return@RuntimeObjectCallbacks
          val delta = if (command == "next") 1 else -1
          val idx = ((curIdx + delta) % tracks.size + tracks.size) % tracks.size
          val track = tracks[idx]
          var next = WorkshopRuntime.onMediaStateChanged(cur, project.rules, objectId, true, 0L, track.durationMs, track.title, track.artist, idx)
          next = WorkshopRuntime.onObjectPropertyChanged(next, objectId, "url", PropertyValue.TextVal(track.uri))
          accept(next)
          mediaController.handleCommand(objectId, command, track.uri, track.title, loop, vol, tracks, idx)
        }
      }
    },
    onHttpTrigger = { objectId ->
      val cur = state ?: return@RuntimeObjectCallbacks
      accept(
        WorkshopRuntime.onHttpResult(
          cur,
          project.rules,
          objectId,
          HttpResult(0, "", error = "Network access is disabled in exported offline APKs."),
        )
      )
    },
    onPickFile = { objectId ->
      val cur = state ?: return@RuntimeObjectCallbacks
      val mime = cur.objects.firstOrNull { it.id == objectId }?.properties?.get("mimeType")?.asString().orEmpty().ifBlank { "*/*" }
      pendingPick = RuntimeEffect.PickFile(objectId, mime)
    },
    onExportFile = { objectId ->
      val cur = state ?: return@RuntimeObjectCallbacks
      val obj = cur.objects.firstOrNull { it.id == objectId } ?: return@RuntimeObjectCallbacks
      val fileName = obj.properties["fileName"]?.asString().orEmpty().ifBlank { obj.properties["defaultName"]?.asString().orEmpty() }.ifBlank { "export.txt" }
      val content = obj.properties["content"]?.asString().orEmpty()
      val mime = obj.properties["mimeType"]?.asString().orEmpty().ifBlank { "text/plain" }
      pendingExport = RuntimeEffect.ExportFile(objectId, fileName, content, mime)
    },
    onTouchPad = { objectId, dx, dy, direction, active ->
      state?.let { accept(WorkshopRuntime.onTouchPadChange(it, project.rules, objectId, dx, dy, direction, active)) }
    },
    onTimerToggle = { objectId, running ->
      state?.let { accept(WorkshopRuntime.onObjectPropertyChanged(it, objectId, "running", PropertyValue.BoolVal(running))) }
    },
    onDrawingQuickAction = { objectId, command, value ->
      state?.let { accept(WorkshopRuntime.applyDrawingQuickAction(it, objectId, command, value)) }
    },
  )

  private fun accept(next: RuntimeState) {
    val old = state
    val effects = next.pendingEffects
    val clean = next.copy(soundQueue = emptyList(), pendingEffects = emptyList())
    val saved = clean.authoring.savedChildren
    val saveObjects = saved != null && clean.authoring.saveRevision != old?.authoring?.saveRevision
    if (VariablePersistence.changed(project, clean) || clean.records != (old?.records ?: project.records) || saveObjects || clean.drawingRevision != (old?.drawingRevision ?: 0L)) {
      val updated = VariablePersistence.merge(DrawingOperations.merge(if (saveObjects) AuthoringOperations.mergeChildren(project, saved!!) else project, clean.savedDrawings).copy(records = clean.records), clean)
      var stream: java.io.FileOutputStream? = null
      try {
        stream = recordsFile.startWrite()
        stream.write(ProjectSerializer.toJson(updated).toByteArray(Charsets.UTF_8))
        recordsFile.finishWrite(stream)
        project = updated
      } catch (e: Exception) {
        stream?.let { recordsFile.failWrite(it) }
        state = clean.copy(drawingRevision = old?.drawingRevision ?: 0L, savedDrawings = old?.savedDrawings.orEmpty(), authoring = clean.authoring.copy(saveRevision = old?.authoring?.saveRevision ?: 0, savedChildren = old?.authoring?.savedChildren), messages = (clean.messages + RuntimeMessage(text = "Save failed: ${e.message}")).takeLast(4))
        return
      }
    }
    next.soundQueue.forEach { (frequency, duration) -> ToneSynthesizer.playTone(frequency, duration) }
    state = clean
    if (effects.isNotEmpty()) drainEffects(clean, effects)
  }

  private fun drainEffects(current: RuntimeState, effects: List<RuntimeEffect>) {
    effects.forEach { effect ->
      when (effect) {
        is RuntimeEffect.MediaCommand -> {
          val playerObj = current.objects.firstOrNull { it.id == effect.targetObjectId }
          val loop = playerObj?.properties?.get("loop")?.asBoolean() ?: false
          val volume = (playerObj?.properties?.get("volume")?.asDouble(0.8) ?: 0.8).toFloat()
          val tracks = MediaPlaylistCodec.decode(playerObj?.properties?.get("playlist")?.asString().orEmpty())
          val trackIndex = (playerObj?.properties?.get("trackIndex")?.asDouble(0.0) ?: 0.0).toInt()
          mediaController.handleCommand(effect.targetObjectId, effect.command, effect.value, effect.extra, loop, volume, tracks, trackIndex)
        }
        is RuntimeEffect.HttpRequest -> {
          accept(
            WorkshopRuntime.onHttpResult(
              state ?: current,
              project.rules,
              effect.spec.targetObjectId,
              HttpResult(0, "", error = "Network access is disabled in exported offline APKs."),
              effect.spec.responseVar,
            )
          )
        }
        is RuntimeEffect.PickFile -> pendingPick = effect
        is RuntimeEffect.ExportFile -> pendingExport = effect
        is RuntimeEffect.SaveKv -> saveKv(effect.key, effect.value)
      }
    }
  }

  private fun loadKv(): Map<String, String> = runCatching {
    if (!kvFile.baseFile.exists()) return emptyMap()
    val raw = kvFile.openRead().bufferedReader().use { it.readText() }
    val obj = JSONObject(raw)
    obj.keys().asSequence().associateWith { obj.optString(it, "") }
  }.getOrDefault(emptyMap())

  private fun saveKv(key: String, value: String) {
    val map = loadKv().toMutableMap().apply { put(key, value) }
    var stream: java.io.FileOutputStream? = null
    runCatching {
      stream = kvFile.startWrite()
      stream!!.write(JSONObject(map as Map<*, *>).toString().toByteArray(Charsets.UTF_8))
      kvFile.finishWrite(stream)
    }.onFailure {
      stream?.let { kvFile.failWrite(it) }
    }
  }
}
