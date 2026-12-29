package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.WorkshopSettings
import com.example.engine.FieldType
import com.example.engine.ObjectKind
import com.example.engine.ReusableComponent
import com.example.engine.WorkshopObject
import com.example.engine.WorkshopProject
import com.example.engine.WorkshopRule
import com.example.ui.ProgressiveStage
import com.example.ui.theme.WorkshopBg
import com.example.ui.theme.WorkshopBorder
import com.example.ui.theme.WorkshopCard
import com.example.ui.theme.WorkshopCardElevated
import com.example.ui.theme.WorkshopMint
import com.example.ui.theme.WorkshopSurface
import com.example.ui.theme.WorkshopTextSecondary
import com.example.ui.theme.WorkshopViolet
import com.example.ui.theme.accentColorForLens

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkshopEditorScreen(
  project: WorkshopProject,
  selectedObjectId: String?,
  activeStage: ProgressiveStage,
  reusableComponents: List<ReusableComponent>,
  settings: WorkshopSettings,
  onBack: () -> Unit,
  onSelectStage: (ProgressiveStage) -> Unit,
  onRunProject: () -> Unit,
  onRenameProject: (String) -> Unit,
  onSelectObject: (String?) -> Unit,
  onAddObject: (ObjectKind) -> Unit,
  onAddReusableComponent: (ReusableComponent) -> Unit,
  onMoveObject: (String, Float, Float) -> Unit,
  onUpdateObject: (WorkshopObject) -> Unit,
  onDeleteObject: (String) -> Unit,
  onSaveAsReusable: (WorkshopObject) -> Unit,
  onSetFullScreen:(Boolean)->Unit,
  onDuplicateObject:(WorkshopObject)->Unit,
  onAddTable: (String) -> Unit,
  onAddField: (String, String, FieldType, String?) -> Unit,
  onDeleteTable: (String) -> Unit,
  onAddRecord: (String, Map<String, String>) -> Unit,
  onDeleteRecord: (String) -> Unit,
  onAddBinding: (String, String, String, String) -> Unit,
  onDeleteRelationship: (String) -> Unit,
  onUpsertRule: (WorkshopRule) -> Unit,
  onDeleteRule: (String) -> Unit,
  onAddVariable: (String, String, String, Boolean) -> Unit,
  onDeleteVariable: (String) -> Unit,
  onApplyRawJson: (String) -> Boolean,
  onDeleteReusable: (String) -> Unit,
  onExportApk: () -> Unit,
  onExportJson: () -> Unit,
) {
  BackHandler(onBack = onBack)

  var showConnections by rememberSaveable(project.id){mutableStateOf(true)}
  var showRenameDialog by remember { mutableStateOf(false) }
  val lensAccent = WorkshopViolet

  Scaffold(
    containerColor = WorkshopBg,
    topBar = {
      TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(containerColor = WorkshopBg),
        navigationIcon = {
          IconButton(onClick = onBack, modifier = Modifier.testTag("editor_back_button")) {
            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back to projects")
          }
        },
        title = {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.clickable { showRenameDialog = true },
          ) {
            Column(modifier = Modifier.weight(1f, fill = false)) {
              Text(
                text = project.name,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text = project.lens.label,
                style = MaterialTheme.typography.labelSmall,
                color = lensAccent,
              )
            }
            Spacer(Modifier.width(6.dp))
            Icon(
              Icons.Outlined.Edit,
              contentDescription = "Rename project",
              tint = WorkshopTextSecondary,
              modifier = Modifier.size(14.dp),
            )
          }
        },
        actions = {
          Surface(
            modifier =
              Modifier.padding(end = 12.dp)
                .clip(CircleShape)
                .clickable(onClick = onRunProject)
                .testTag("editor_run_button"),
            color = WorkshopViolet,
            shape = CircleShape,
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(
                Icons.Outlined.PlayArrow,
                contentDescription = "Run project",
                tint = Color(0xFF181320),
                modifier = Modifier.size(18.dp),
              )
              Spacer(Modifier.width(4.dp))
              Text(
                "Run",
                style = MaterialTheme.typography.labelLarge,
                color = Color(0xFF181320),
                fontWeight = FontWeight.Bold,
              )
            }
          }
        },
      )
    },
  ) { innerPadding ->
    BoxWithConstraints(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
      val isWide = maxWidth >= 700.dp

      if (isWide) {
        Row(modifier = Modifier.fillMaxSize()) {
          NavigationRail(containerColor = WorkshopSurface) {
            ProgressiveStage.entries.forEach { stage ->
              NavigationRailItem(
                selected = activeStage == stage,
                onClick = { onSelectStage(stage) },
                icon = {
                  Text(
                    stage.stepNum,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (activeStage == stage) WorkshopViolet else WorkshopTextSecondary,
                  )
                },
                label = { Text(stage.title) },
              )
            }
          }
          Column(modifier = Modifier.fillMaxHeight().weight(1f)) {
            if (settings.showLearningHints) {
              StageHintBanner(activeStage)
            }
            StageContent(
              activeStage = activeStage,
              project = project,
              selectedObjectId = selectedObjectId,
              reusableComponents = reusableComponents,
              onSelectObject = onSelectObject,
              onAddObject = onAddObject,
              onAddReusableComponent = onAddReusableComponent,
              onMoveObject = onMoveObject,
              onUpdateObject = onUpdateObject,
              onDeleteObject = onDeleteObject,
              onSaveAsReusable = onSaveAsReusable,
              onSetFullScreen=onSetFullScreen, onDuplicateObject=onDuplicateObject,
              showConnections=showConnections,onShowConnections={showConnections=it},
              onAddTable = onAddTable,
              onAddField = onAddField,
              onDeleteTable = onDeleteTable,
              onAddRecord = onAddRecord,
              onDeleteRecord = onDeleteRecord,
              onAddBinding = onAddBinding,
              onDeleteRelationship = onDeleteRelationship,
              onUpsertRule = onUpsertRule,
              onDeleteRule = onDeleteRule,
              onAddVariable = onAddVariable,
              onDeleteVariable = onDeleteVariable,
              onApplyRawJson = onApplyRawJson,
              onDeleteReusable = onDeleteReusable,
              onExportApk = onExportApk,
              onExportJson = onExportJson,
            )
          }
        }
      } else {
        Column(modifier = Modifier.fillMaxSize()) {
          // 01-04 Progressive Complexity Switcher
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            ProgressiveStage.entries.forEach { stage ->
              val selected = activeStage == stage
              Surface(
                modifier =
                  Modifier.weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onSelectStage(stage) }
                    .testTag("stage_tab_${stage.stepNum}"),
                color = if (selected) WorkshopViolet.copy(alpha = 0.2f) else WorkshopCard,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, if (selected) WorkshopViolet else WorkshopBorder),
              ) {
                Column(
                  modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
                  horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                  Text(
                    stage.stepNum,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selected) WorkshopViolet else WorkshopTextSecondary,
                  )
                  Text(
                    stage.title,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
            }
          }

          if (settings.showLearningHints) {
            StageHintBanner(activeStage)
          }

          Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            StageContent(
              activeStage = activeStage,
              project = project,
              selectedObjectId = selectedObjectId,
              reusableComponents = reusableComponents,
              onSelectObject = onSelectObject,
              onAddObject = onAddObject,
              onAddReusableComponent = onAddReusableComponent,
              onMoveObject = onMoveObject,
              onUpdateObject = onUpdateObject,
              onDeleteObject = onDeleteObject,
              onSaveAsReusable = onSaveAsReusable,
              onSetFullScreen=onSetFullScreen, onDuplicateObject=onDuplicateObject,
              showConnections=showConnections,onShowConnections={showConnections=it},
              onAddTable = onAddTable,
              onAddField = onAddField,
              onDeleteTable = onDeleteTable,
              onAddRecord = onAddRecord,
              onDeleteRecord = onDeleteRecord,
              onAddBinding = onAddBinding,
              onDeleteRelationship = onDeleteRelationship,
              onUpsertRule = onUpsertRule,
              onDeleteRule = onDeleteRule,
              onAddVariable = onAddVariable,
              onDeleteVariable = onDeleteVariable,
              onApplyRawJson = onApplyRawJson,
              onDeleteReusable = onDeleteReusable,
              onExportApk = onExportApk,
              onExportJson = onExportJson,
            )
          }
        }
      }
    }
  }

  if (showRenameDialog) {
    var draftName by remember(project.id) { mutableStateOf(project.name) }
    AlertDialog(
      onDismissRequest = { showRenameDialog = false },
      containerColor = WorkshopSurface,
      title = { Text("Rename Project") },
      text = {
        OutlinedTextField(
          value = draftName,
          onValueChange = { draftName = it },
          label = { Text("Project name") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
      },
      confirmButton = {
        Button(
          onClick = {
            onRenameProject(draftName)
            showRenameDialog = false
          }
        ) { Text("Save") }
      },
      dismissButton = { OutlinedButton(onClick = { showRenameDialog = false }) { Text("Cancel") } },
    )
  }
}

@Composable
private fun StageHintBanner(stage: ProgressiveStage) {
  Surface(
    color = WorkshopCardElevated,
    shape = RoundedCornerShape(10.dp),
    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
  ) {
    Text(
      text = "${stage.stepNum} ${stage.title}: ${stage.subtitle}",
      style = MaterialTheme.typography.bodySmall,
      color = WorkshopTextSecondary,
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
    )
  }
}

@Composable
private fun StageContent(
  activeStage: ProgressiveStage,
  project: WorkshopProject,
  selectedObjectId: String?,
  reusableComponents: List<ReusableComponent>,
  onSelectObject: (String?) -> Unit,
  onAddObject: (ObjectKind) -> Unit,
  onAddReusableComponent: (ReusableComponent) -> Unit,
  onMoveObject: (String, Float, Float) -> Unit,
  onUpdateObject: (WorkshopObject) -> Unit,
  onDeleteObject: (String) -> Unit,
  onSaveAsReusable: (WorkshopObject) -> Unit,
  onSetFullScreen:(Boolean)->Unit,
  onDuplicateObject:(WorkshopObject)->Unit,
  showConnections:Boolean,onShowConnections:(Boolean)->Unit,
  onAddTable: (String) -> Unit,
  onAddField: (String, String, FieldType, String?) -> Unit,
  onDeleteTable: (String) -> Unit,
  onAddRecord: (String, Map<String, String>) -> Unit,
  onDeleteRecord: (String) -> Unit,
  onAddBinding: (String, String, String, String) -> Unit,
  onDeleteRelationship: (String) -> Unit,
  onUpsertRule: (WorkshopRule) -> Unit,
  onDeleteRule: (String) -> Unit,
  onAddVariable: (String, String, String, Boolean) -> Unit,
  onDeleteVariable: (String) -> Unit,
  onApplyRawJson: (String) -> Boolean,
  onDeleteReusable: (String) -> Unit,
  onExportApk: () -> Unit,
  onExportJson: () -> Unit,
) {
  when (activeStage) {
    ProgressiveStage.ASSEMBLE ->
      AssembleStageView(
        project = project,
        selectedObjectId = selectedObjectId,
        reusableComponents = reusableComponents,
        onSelectObject = onSelectObject,
        onAddObject = onAddObject,
        onAddReusableComponent = onAddReusableComponent,
        onMoveObject = onMoveObject,
        onUpdateObject = onUpdateObject,
        onDeleteObject = onDeleteObject,
        onSaveAsReusable = onSaveAsReusable,
        onUpsertRule=onUpsertRule,onDeleteRule=onDeleteRule,onAddBinding=onAddBinding,
        onSetFullScreen=onSetFullScreen,onDuplicateObject=onDuplicateObject,
        showConnections=showConnections,onShowConnections=onShowConnections,
      )
    ProgressiveStage.CONNECT ->
      ConnectStageView(
        project = project,
        onAddTable = onAddTable,
        onAddField = onAddField,
        onDeleteTable = onDeleteTable,
        onAddRecord = onAddRecord,
        onDeleteRecord = onDeleteRecord,
        onAddBinding = onAddBinding,
        onDeleteRelationship = onDeleteRelationship,
      )
    ProgressiveStage.PROGRAM ->
      ProgramStageView(
        project = project,
        onUpsertRule = onUpsertRule,
        onDeleteRule = onDeleteRule,
        onAddVariable = onAddVariable,
        onDeleteVariable = onDeleteVariable,
      )
    ProgressiveStage.EXTEND ->
      ExtendStageView(
        project = project,
        reusableComponents = reusableComponents,
        onApplyRawJson = onApplyRawJson,
        onDeleteReusable = onDeleteReusable,
        onExportApk = onExportApk,
        onExportJson = onExportJson,
      )
  }
}
