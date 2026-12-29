package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.engine.EventTrigger
import com.example.engine.PropertyValue
import com.example.engine.RuntimeState
import com.example.engine.WorkshopProject
import com.example.ui.components.WorkshopStageObjectItem
import com.example.ui.components.DrawingLayer
import com.example.ui.components.drawingTouch
import com.example.engine.DrawingOperations
import com.example.engine.DrawingDocument
import androidx.compose.runtime.rememberUpdatedState
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.WorkshopBg
import com.example.ui.theme.WorkshopBorder
import com.example.ui.theme.WorkshopCard
import com.example.ui.theme.WorkshopCardElevated
import com.example.ui.theme.WorkshopCoral
import com.example.ui.theme.WorkshopMint
import com.example.ui.theme.WorkshopSurface
import com.example.ui.theme.WorkshopTextSecondary
import com.example.ui.theme.WorkshopViolet
import kotlin.math.abs
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkshopRunnerScreen(
  project: WorkshopProject,
  runtimeState: RuntimeState,
  onStop: () -> Unit,
  onReset: () -> Unit,
  onTapObject: (String) -> Unit,
  onChangeValue: (String, PropertyValue) -> Unit,
  onDragObject: (String, Float, Float) -> Unit,
  onTickFrame: (Float, Float) -> Unit,
  standalone: Boolean = false,
  onTouch: (String, EventTrigger, com.example.engine.TouchPayload) -> Unit = { _,_,_ -> },
  onAuthoringSelect: (String) -> Unit = {},
  onAuthoringInspect: () -> Unit = {},
  onAuthoringDismiss: () -> Unit = {},
  onAuthoringApply: (com.example.engine.WorkshopObject) -> Unit = {},
  objectCallbacks: com.example.ui.components.RuntimeObjectCallbacks = com.example.ui.components.RuntimeObjectCallbacks(),
) {
  if (!standalone) BackHandler(onBack = onStop)

  val latestTouch by rememberUpdatedState(onTouch)
  val stageTouch=project.rules.any { it.enabled && it.sourceObjectId==DrawingOperations.STAGE && it.trigger.isTouchEvent }
  var showTrace by remember { mutableStateOf(false) }
  var expandedTrace by remember { mutableStateOf(false) }
  val clipboard=LocalClipboardManager.current
  if(expandedTrace) AlertDialog(onDismissRequest={expandedTrace=false},title={Text("Live Execution Trace")},text={
    LazyColumn(Modifier.fillMaxWidth().height(430.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
      items(runtimeState.traces,key={it.id}){entry->Text("• ${entry.summary}",style=MaterialTheme.typography.labelSmall.copy(fontFamily=JetBrainsMonoFamily),color=WorkshopMint)}
    }
  },confirmButton={TextButton(onClick={expandedTrace=false}){Text("Close")}},dismissButton={TextButton(onClick={clipboard.setText(AnnotatedString(runtimeState.traces.joinToString("\n"){it.summary}))}){Text("Copy trace")}})
  var stageHeightDp by remember { mutableFloatStateOf(480f) }

  // Run deterministic 30fps loop whenever any object moves or an ON_TICK/ON_COLLISION rule exists
  val needsLoop =
    remember(project.rules, runtimeState.objects) {
      project.rules.any {
        it.enabled && (it.trigger == EventTrigger.ON_TICK || it.trigger == EventTrigger.ON_COLLISION)
      } ||
        runtimeState.objects.any { obj ->
          abs(obj.properties["vx"]?.asDouble() ?: 0.0) > 1e-5 ||
            abs(obj.properties["vy"]?.asDouble() ?: 0.0) > 1e-5 ||
            abs(obj.properties["rotationSpeed"]?.asDouble() ?: 0.0) > 1e-4 ||
            (obj.kind == com.example.engine.ObjectKind.TIMER && obj.properties["running"]?.asBoolean() == true) ||
            ((obj.kind == com.example.engine.ObjectKind.IMAGE || obj.kind == com.example.engine.ObjectKind.SPRITE) && obj.properties["animating"]?.asBoolean() == true)
        }
    }

  LaunchedEffect(needsLoop) {
    if (needsLoop) {
      while (true) {
        delay(33L)
        onTickFrame(0.033f, stageHeightDp)
      }
    }
  }

  val inspect = runtimeState.objects.firstOrNull { it.id == runtimeState.authoring.inspectId && it.parentId != null }
  if (inspect != null) {
    ObjectPropertyInspectorDialog(inspect,project.copy(objects=runtimeState.objects,tables=runtimeState.tables,records=runtimeState.records),
      onDismiss=onAuthoringDismiss,onSave=onAuthoringApply)
  }

  val evalContext =
    remember(runtimeState) { runtimeState.toEvalContext() }

  Scaffold(
    containerColor = WorkshopBg,
    topBar = {
      if(!project.fullScreen || !standalone) TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(containerColor = WorkshopBg),
        title = {
          Column {
            Text(project.name, style = MaterialTheme.typography.titleMedium)
            if (!standalone) Text("Live Execution", style = MaterialTheme.typography.labelSmall, color = WorkshopMint)
          }
        },
        actions = {
          if (!standalone) {
          IconButton(onClick = { showTrace = !showTrace }, modifier = Modifier.testTag("toggle_trace_button")) {
            Icon(
              Icons.Outlined.BugReport,
              contentDescription = "Toggle execution trace",
              tint = if (showTrace) WorkshopViolet else WorkshopTextSecondary,
            )
          }
          IconButton(onClick = onReset, modifier = Modifier.testTag("runner_reset_button")) {
            Icon(Icons.Outlined.Refresh, contentDescription = "Reset runtime state")
          }
          Surface(
            modifier =
              Modifier.padding(end = 12.dp)
                .clip(CircleShape)
                .clickable(onClick = onStop)
                .testTag("runner_stop_button"),
            color = WorkshopCoral.copy(alpha = 0.2f),
            shape = CircleShape,
            border = BorderStroke(1.dp, WorkshopCoral.copy(alpha = 0.6f)),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(Icons.Outlined.Stop, null, tint = WorkshopCoral, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text("Edit", style = MaterialTheme.typography.labelLarge, color = WorkshopCoral)
            }
          }
          }
        },
      )
    },
  ) { innerPadding ->
    Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
      BoxWithConstraints(
        modifier =
          Modifier.weight(1f)
            .fillMaxWidth()
            .padding(horizontal = if(project.fullScreen) 0.dp else 12.dp, vertical = if(project.fullScreen) 0.dp else 8.dp)
            .clip(RoundedCornerShape(if(project.fullScreen) 0.dp else 22.dp))
            .background(WorkshopSurface)
      ) {
        val density = LocalDensity.current
        val widthPx = with(density) { maxWidth.toPx() }
        val heightPx = with(density) { maxHeight.toPx() }
        stageHeightDp = maxHeight.value

        DrawingLayer(runtimeState.drawings[DrawingOperations.STAGE] ?: DrawingDocument(),Modifier.fillMaxSize().then(if(stageTouch) Modifier.drawingTouch(DrawingOperations.STAGE){id,t,payload->latestTouch(id,t,payload)} else Modifier))
        runtimeState.objects.filter { it.parentId == null }.forEach { obj ->
          WorkshopStageObjectItem(
            obj = obj,
            stageWidthPx = widthPx,
            stageHeightPx = heightPx,
            evalContext = evalContext,
            tables = runtimeState.tables,
            records = runtimeState.records,
            isEditMode = false,
            isSelected = false,
            onSelect = {},
            onDragDelta = { dx, dy -> onDragObject(obj.id, dx, dy) },
            onTapInRun = { onTapObject(obj.id) },
            onValueChangeInRun = { v -> onChangeValue(obj.id, v) },
            allObjects = runtimeState.objects,
            selectedChildId = runtimeState.authoring.selectedId,
            onChildSelect = onAuthoringSelect,
            onChildDrag = onDragObject,
            onInspectCurrent = onAuthoringInspect,
            onChildTap = onTapObject,
            onChildValue = onChangeValue,
            drawings = runtimeState.drawings,
            onTouch = onTouch,
            callbacks = objectCallbacks,
          )
        }

        // Latest runtime Display message banner
        val latestMsg = runtimeState.messages.lastOrNull()
        if (latestMsg != null) {
          Surface(
            modifier =
              Modifier.align(Alignment.BottomCenter)
                .padding(bottom = 14.dp)
                .testTag("runner_message_banner"),
            color = WorkshopCardElevated,
            shape = CircleShape,
            border = BorderStroke(1.dp, WorkshopViolet),
            tonalElevation = 8.dp,
          ) {
            Text(
              text = latestMsg.text,
              style = MaterialTheme.typography.labelLarge,
              color = Color.White,
              fontWeight = FontWeight.SemiBold,
              modifier = Modifier.padding(horizontal = 18.dp, vertical = 9.dp),
            )
          }
        }
      }

      AnimatedVisibility(visible = showTrace) {
        Surface(
          color = WorkshopCard,
          border = BorderStroke(1.dp, WorkshopBorder),
          modifier = Modifier.fillMaxWidth().height(170.dp),
        ) {
          Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment=Alignment.CenterVertically){
              Text("Live Execution Trace (Events -> Actions)",style=MaterialTheme.typography.labelLarge,color=WorkshopViolet,modifier=Modifier.weight(1f))
              IconButton(onClick={expandedTrace=true},modifier=Modifier.size(28.dp)){Icon(Icons.Outlined.Fullscreen,"Expand execution trace",tint=WorkshopViolet,modifier=Modifier.size(18.dp))}
            }
            Spacer(Modifier.height(6.dp))
            if (runtimeState.traces.isEmpty()) {
              Text(
                "Interact with objects on the stage to watch rules execute deterministically.",
                style = MaterialTheme.typography.bodySmall,
                color = WorkshopTextSecondary,
              )
            } else {
              LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(runtimeState.traces, key = { it.id }) { entry ->
                  Text(
                    text = "• ${entry.summary}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                    color = WorkshopMint,
                  )
                }
              }
            }
          }
        }
      }
    }
  }
}
