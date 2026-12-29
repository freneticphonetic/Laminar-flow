package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedTextField
import com.example.source.SourceRepositoryStore
import com.example.source.SourceProject
import com.example.ui.screens.SourceRepositoryScreen
import android.provider.OpenableColumns
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.unit.dp
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.engine.RuntimeEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.engine.ProjectSerializer
import com.example.ui.WorkshopViewModel
import com.example.ui.screens.WorkshopEditorScreen
import com.example.ui.screens.WorkshopHomeScreen
import com.example.ui.screens.WorkshopRunnerScreen
import com.example.ui.theme.WorkshopTheme

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      WorkshopTheme {
        val vm: WorkshopViewModel = viewModel()
        val state by vm.uiState.collectAsStateWithLifecycle()
        val snackbarHostState = remember { SnackbarHostState() }

        LaunchedEffect(state.statusToast) {
          val msg = state.statusToast
          if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            vm.clearToast()
          }
        }

        val scope = rememberCoroutineScope()
        var exportingApk by remember { mutableStateOf(false) }
        val exportApkLauncher =
          rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("application/vnd.android.package-archive")
          ) { uri ->
            val project = state.activeProject
            if (uri != null && project != null) {
              exportingApk = true
              scope.launch {
                val result = withContext(Dispatchers.IO) {
                  runCatching {
                    val tempApk = java.io.File(cacheDir, "export-${project.id.hashCode()}-${System.nanoTime()}.apk")
                    try {
                      val pkgId = com.example.build.OfflineApkBuilder.build(applicationContext, project, tempApk)
                      contentResolver.openOutputStream(uri)?.use { out ->
                        tempApk.inputStream().use { input -> input.copyTo(out) }
                      } ?: error("Cannot open destination")
                      pkgId
                    } finally {
                      tempApk.delete()
                    }
                  }
                }
                exportingApk = false
                result.onSuccess { pkgId ->
                  vm.showToast("Exported signed APK ($pkgId)")
                }.onFailure { err ->
                  vm.showToast("APK export failed: ${err.message ?: err.javaClass.simpleName}")
                }
              }
            }
          }
        if (exportingApk) {
          AlertDialog(
            onDismissRequest = {},
            title = { Text("Building Android APK") },
            text = {
              Column {
                Text("Packaging and signing offline APK…")
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(Modifier.fillMaxWidth())
              }
            },
            confirmButton = {},
          )
        }

        val pendingFilePick by vm.pendingFilePick.collectAsStateWithLifecycle()
        val pendingFileExport by vm.pendingFileExport.collectAsStateWithLifecycle()
        var activePickRequest by remember { mutableStateOf<RuntimeEffect.PickFile?>(null) }
        var activeExportRequest by remember { mutableStateOf<RuntimeEffect.ExportFile?>(null) }

        val runtimePickFileLauncher =
          rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            val req = activePickRequest
            activePickRequest = null
            if (uri != null && req != null) {
              scope.launch {
                val result = withContext(Dispatchers.IO) {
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
                      val buffer = java.io.ByteArrayOutputStream()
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
                result.onSuccess { (name, size, content) ->
                  vm.onFilePickedResult(req.targetObjectId, name, size, content)
                }.onFailure {
                  vm.showToast("Could not read file: ${it.message}")
                }
              }
            }
          }

        val runtimeExportFileLauncher =
          rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri ->
            val req = activeExportRequest
            activeExportRequest = null
            if (uri != null && req != null) {
              scope.launch {
                val ok = withContext(Dispatchers.IO) {
                  runCatching {
                    contentResolver.openOutputStream(uri)?.use { out ->
                      out.write(req.content.toByteArray(Charsets.UTF_8))
                    } ?: error("Cannot open output stream")
                  }
                }
                ok.onSuccess { vm.showToast("Saved ${req.fileName}") }
                  .onFailure { vm.showToast("Export failed: ${it.message}") }
              }
            }
          }

        LaunchedEffect(pendingFilePick) {
          val req = pendingFilePick ?: return@LaunchedEffect
          activePickRequest = req
          vm.consumeFilePick()
          runtimePickFileLauncher.launch(arrayOf(req.mimeType.ifBlank { "*/*" }, "*/*"))
        }

        LaunchedEffect(pendingFileExport) {
          val req = pendingFileExport ?: return@LaunchedEffect
          activeExportRequest = req
          vm.consumeFileExport()
          runtimeExportFileLauncher.launch(req.fileName.ifBlank { "export.txt" })
        }

        val sourceStore = remember { SourceRepositoryStore(applicationContext) }
        var sourceProjects by remember { mutableStateOf(sourceStore.list()) }
        var activeSource by remember { mutableStateOf<SourceProject?>(null) }
        var showImportChoice by remember { mutableStateOf(false) }
        var showImportUrl by remember { mutableStateOf(false) }
        var urlDraft by remember { mutableStateOf("") }
        var importing by remember { mutableStateOf(false) }
        val importSourceLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
          if (uri != null) {
            importing=true
            scope.launch {
              try {
                val project = withContext(Dispatchers.IO) {
                  val name=contentResolver.query(uri,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)?.use { if(it.moveToFirst()) it.getString(0) else null } ?: "Android project.zip"
                  contentResolver.openInputStream(uri)?.use { sourceStore.importZip(it,name) } ?: error("Cannot open archive")
                }
                sourceProjects=sourceStore.list();activeSource=project
              } catch(e:Exception){vm.showToast("Import failed: ${e.message}")} finally {importing=false}
            }
          }
        }
        if(importing) AlertDialog(onDismissRequest={},title={Text("Importing Android source")},text={LinearProgressIndicator(Modifier.fillMaxWidth())},confirmButton={})
        // Storage Access Framework: user-selected project files only.
        val exportJsonLauncher =
          rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("application/json")
          ) { uri ->
            val project = state.activeProject
            if (uri != null && project != null) {
              runCatching {
                contentResolver.openOutputStream(uri)?.use { out ->
                  out.write(ProjectSerializer.toJson(project).toByteArray(Charsets.UTF_8))
                }
                vm.showToast("Saved JSON project bundle")
              }.onFailure { vm.showToast("Save failed: ${it.message}") }
            }
          }

        val importJsonLauncher =
          rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
              runCatching {
                contentResolver.openInputStream(uri)?.bufferedReader()?.use { reader ->
                  vm.importProjectJson(reader.readText())
                }
              }.onFailure { vm.showToast("Could not read file") }
            }
          }

        if(showImportChoice) AlertDialog(onDismissRequest={showImportChoice=false},title={Text("Import project")},text={
          Column {
            TextButton(onClick={showImportChoice=false;importJsonLauncher.launch(arrayOf("application/json","*/*"))}) { Text("Workshop project (JSON)") }
            TextButton(onClick={showImportChoice=false;importSourceLauncher.launch(arrayOf("application/zip","application/octet-stream","*/*"))}) { Text("Android source archive (ZIP)") }
            TextButton(onClick={showImportChoice=false;showImportUrl=true}) { Text("Public GitHub repository / HTTPS ZIP URL") }
          }
        },confirmButton={TextButton(onClick={showImportChoice=false}){Text("Cancel")}})
        if(showImportUrl) AlertDialog(onDismissRequest={showImportUrl=false},title={Text("Import repository")},text={
          Column { Text("Optional internet download. GitHub default branch or direct HTTPS ZIP archive; no account required.")
            OutlinedTextField(value=urlDraft,onValueChange={urlDraft=it},label={Text("HTTPS URL")},singleLine=true,modifier=Modifier.fillMaxWidth())
          }
        },confirmButton={TextButton(enabled=urlDraft.isNotBlank(),onClick={
          showImportUrl=false;importing=true
          scope.launch {try{val project=withContext(Dispatchers.IO){sourceStore.importUrl(urlDraft)};sourceProjects=sourceStore.list();activeSource=project}
            catch(e:Exception){vm.showToast("Import failed: ${e.message}")}finally{importing=false}}
        }){Text("Import")}},dismissButton={TextButton(onClick={showImportUrl=false}){Text("Cancel")}})
        Box(modifier = Modifier.fillMaxSize()) {
          val activeProject = state.activeProject
          val runtime = state.runtimeState

          when {
              activeSource != null -> SourceRepositoryScreen(activeSource!!, sourceStore, onBack = { activeSource=null })
              activeProject != null && state.isRunning && runtime != null -> {
                val callbacks = remember(vm) { vm.buildRuntimeCallbacks() }
                WorkshopRunnerScreen(
                  project = activeProject,
                  runtimeState = runtime,
                  onStop = { vm.stopRunner(persistRecords = true) },
                  onReset = vm::resetRunner,
                  onTapObject = vm::tapObjectInRun,
                  onChangeValue = vm::changeValueInRun,
                  onDragObject = vm::dragObjectInRun,
                  onTouch = vm::touchInRun,
                  onTickFrame = vm::stepGameFrame,
                  onAuthoringSelect = vm::selectAuthoredObject,
                  onAuthoringInspect = vm::inspectAuthoredObject,
                  onAuthoringDismiss = vm::dismissAuthoredInspector,
                  onAuthoringApply = vm::applyAuthoredInspector,
                  objectCallbacks = callbacks,
                )
              }

              activeProject != null -> {
                WorkshopEditorScreen(
                  project = activeProject,
                  selectedObjectId = state.selectedObjectId,
                  activeStage = state.activeStage,
                  reusableComponents = state.reusableComponents,
                  settings = state.settings,
                  onBack = vm::closeProject,
                  onSelectStage = vm::setStage,
                  onRunProject = vm::startRunner,
                  onRenameProject = vm::renameActiveProject,
                  onSelectObject = vm::selectObject,
                  onAddObject = vm::addObject,
                  onAddReusableComponent = vm::addFromReusableComponent,
                  onMoveObject = vm::moveObject,
                  onUpdateObject = vm::updateObject,
                  onDeleteObject = vm::deleteObject,
                  onSaveAsReusable = vm::saveObjectAsReusable,
                  onSetFullScreen=vm::setFullScreen,onDuplicateObject=vm::duplicateObject,
                  onAddTable = vm::addTable,
                  onAddField = vm::addFieldToTable,
                  onDeleteTable = vm::deleteTable,
                  onAddRecord = vm::addRecord,
                  onDeleteRecord = vm::deleteRecord,
                  onAddBinding = vm::addPropertyBinding,
                  onDeleteRelationship = vm::deleteRelationship,
                  onUpsertRule = vm::upsertRule,
                  onDeleteRule = vm::deleteRule,
                  onAddVariable = vm::addVariable,
                  onDeleteVariable = vm::deleteVariable,
                  onApplyRawJson = vm::applyRawJsonEdit,
                  onDeleteReusable = vm::deleteReusableComponent,
                  onExportApk = {
                    val slug = activeProject.name.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "project" }
                    exportApkLauncher.launch("${slug}.apk")
                  },
                  onExportJson = {
                    val slug = activeProject.name.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "project" }
                    exportJsonLauncher.launch("${slug}.workshop.json")
                  },
                )
              }

              else -> {
                WorkshopHomeScreen(
                  projects = state.projects,
                  sourceProjects = sourceProjects,
                  onOpenSource = { activeSource=it },
                  settings = state.settings,
                  onOpenProject = vm::openProject,
                  onCreateProject = vm::createProject,
                  onDuplicateProject = vm::duplicateProject,
                  onDeleteProject = vm::deleteProject,
                  onImportJson = { showImportChoice=true },
                  onToggleGridSnap = vm::toggleGridSnap,
                  onToggleSound = vm::toggleSoundEffects,
                  onToggleHints = vm::toggleLearningHints,
                )
              }
            }
          SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding(),
          )
        }
      }
    }
  }
}
