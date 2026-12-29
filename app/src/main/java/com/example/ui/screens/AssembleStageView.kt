package com.example.ui.screens

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.runtime.saveable.rememberSaveable
import com.example.engine.WorkshopRule
import com.example.engine.EventTrigger
import com.example.engine.DrawingOperations
import com.example.engine.ProjectSerializer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.engine.ExpressionEvaluator
import com.example.engine.ObjectKind
import com.example.engine.PropertyValue
import com.example.engine.ReusableComponent
import com.example.engine.WorkshopObject
import com.example.engine.WorkshopProject
import com.example.ui.components.WorkshopStageObjectItem
import com.example.ui.theme.WorkshopBorder
import com.example.ui.theme.WorkshopCard
import com.example.ui.theme.WorkshopCardElevated
import com.example.ui.theme.WorkshopCoral
import com.example.ui.theme.WorkshopSurface
import com.example.ui.theme.WorkshopTextMuted
import com.example.ui.theme.WorkshopTextSecondary
import com.example.ui.theme.WorkshopViolet
import com.example.ui.theme.accentColorForToken

@Composable
fun AssembleStageView(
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
  onUpsertRule: (WorkshopRule) -> Unit,
  onDeleteRule: (String) -> Unit,
  onAddBinding:(String,String,String,String)->Unit,
  onSetFullScreen:(Boolean)->Unit,
  onDuplicateObject:(WorkshopObject)->Unit,
  showConnections:Boolean, onShowConnections:(Boolean)->Unit,
) {
  var showInspectorDialog by remember { mutableStateOf(false) }
  var contextId by remember { mutableStateOf<String?>(null) }
  var editingRule by remember { mutableStateOf<WorkshopRule?>(null) }
  var bindingId by remember { mutableStateOf<String?>(null) }
  var showPalette by remember { mutableStateOf(false) }
  val selectedObj = project.objects.firstOrNull { it.id == selectedObjectId }
  val evalCtx =
    remember(project) {
      ExpressionEvaluator.EvalContext(
        objects = project.objects,
        tables = project.tables,
        records = project.records,
        variables = project.variables.associate { it.name to it.initialValue },
      )
    }

  Column(modifier = Modifier.fillMaxSize()) {
    // Stage Canvas
    BoxWithConstraints(
      modifier =
        Modifier.weight(1f)
          .fillMaxWidth()
          .padding(horizontal = 12.dp, vertical = 8.dp)
          .clip(RoundedCornerShape(20.dp))
          .background(WorkshopSurface)
          .clickable(
            indication = null,
            interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
          ) { onSelectObject(null) }
          .drawBehind {
            if(showConnections) {
              val roots=project.objects.filter{it.parentId==null}.associateBy{it.id}
              fun anchor(o:WorkshopObject)=Offset((o.x+o.widthFraction/2)*size.width,o.y*size.height+o.heightDp.dp.toPx()/2)
              fun targets(steps:List<com.example.engine.ActionStep>):List<String> = steps.flatMap{listOf(it.targetId)+targets(it.nestedSteps)+targets(it.elseSteps)}
              project.rules.filter{it.enabled}.forEach { rule ->
                val src=roots[rule.sourceObjectId] ?: return@forEach
                targets(rule.actions).distinct().filter{it!=src.id}.forEach { id ->
                  val dst=roots[id] ?: return@forEach
                  val emphasized=selectedObjectId==src.id || selectedObjectId==dst.id
                  val ink=WorkshopViolet.copy(alpha=if(emphasized) .66f else .13f)
                  val a=anchor(src);val b=anchor(dst)
                  drawLine(ink,a,b,strokeWidth=if(emphasized) 2.dp.toPx() else 1.dp.toPx())
                }
              }
              roots.values.filter{ obj -> project.rules.any{it.sourceObjectId==obj.id || obj.id in targets(it.actions)} || project.relationships.any{it.targetId==obj.id} }.forEach { o ->
                drawCircle(WorkshopViolet.copy(alpha=if(o.id==selectedObjectId) .85f else .27f),3.dp.toPx(),Offset((o.x+o.widthFraction)*size.width+4.dp.toPx(),o.y*size.height+o.heightDp.dp.toPx()/2))
              }
            }
            val step = 28.dp.toPx()
            val dotColor = Color(0xFF28223C)
            var x = step
            while (x < size.width) {
              var y = step
              while (y < size.height) {
                drawCircle(color = dotColor, radius = 1.6f, center = Offset(x, y))
                y += step
              }
              x += step
            }
          }
    ) {
      val density = LocalDensity.current
      val widthPx = with(density) { maxWidth.toPx() }
      val heightPx = with(density) { maxHeight.toPx() }

      if (project.objects.isEmpty()) {
        Column(
          modifier = Modifier.align(Alignment.Center).padding(24.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          Text("Empty Stage", style = MaterialTheme.typography.titleMedium)
          Spacer(Modifier.height(4.dp))
          Text(
            "Tap a component below to place your first object.",
            style = MaterialTheme.typography.bodySmall,
            color = WorkshopTextSecondary,
          )
        }
      }

      project.objects.filter { it.parentId == null }.forEach { obj ->
        WorkshopStageObjectItem(
          obj = obj,
          stageWidthPx = widthPx,
          stageHeightPx = heightPx,
          evalContext = evalCtx,
          tables = project.tables,
          records = project.records,
          isEditMode = true,
          isSelected = obj.id == selectedObjectId,
          onSelect = { onSelectObject(obj.id) },
          onDragDelta = { dx, dy ->
            onSelectObject(obj.id)
            onMoveObject(obj.id, dx, dy)
          },
          onTapInRun = {},
          onValueChangeInRun = {},
          allObjects = project.objects,
          selectedChildId = selectedObjectId,
          onChildSelect = { onSelectObject(it) },
          onChildDrag = onMoveObject,
          onContext = { id -> onSelectObject(id);contextId=id },
          onTransform = onUpdateObject,
        )
      }

      // Floating Selected Object quick bar
      if (selectedObj != null) {
        Surface(
          modifier =
            Modifier.align(Alignment.BottomCenter)
              .padding(10.dp)
              .testTag("selected_object_bar"),
          color = WorkshopCardElevated,
          shape = RoundedCornerShape(16.dp),
          border = BorderStroke(1.dp, WorkshopViolet.copy(alpha = 0.6f)),
          tonalElevation = 6.dp,
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Column(modifier = Modifier.weight(1f, fill = false)) {
              Text(
                selectedObj.name,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                selectedObj.kind.displayName,
                style = MaterialTheme.typography.labelSmall,
                color = WorkshopTextSecondary,
              )
            }
            OutlinedButton(
              onClick = { showInspectorDialog = true },
              modifier = Modifier.testTag("inspect_object_button"),
            ) {
              Icon(Icons.Outlined.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text("Properties")
            }
            IconButton(onClick={contextId=selectedObj.id}) {
              Icon(Icons.Outlined.MoreVert,"Object actions")
            }
          }
        }
      }
    }

    // Bottom Component Palette
    Surface(
      color = WorkshopCard,
      border = BorderStroke(1.dp, WorkshopBorder),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(modifier = Modifier.padding(vertical = 8.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
          Button(onClick = { showPalette = true }, modifier = Modifier.weight(1f).testTag("component_library")) {
            Icon(Icons.Outlined.Add, null); Text("Components")
          }
          IconButton(onClick={onShowConnections(!showConnections)}) { Icon(if(showConnections) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,if(showConnections) "Hide relationships" else "Show relationships", tint=WorkshopTextSecondary) }
          IconButton(onClick={contextId=DrawingOperations.STAGE}) { Icon(Icons.Outlined.Fullscreen,"Screen actions",tint=WorkshopTextSecondary) }
        }

        if (reusableComponents.isNotEmpty()) {
          Spacer(Modifier.height(6.dp))
          Row(
            modifier =
              Modifier.fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              "Saved:",
              style = MaterialTheme.typography.labelSmall,
              color = WorkshopTextMuted,
            )
            reusableComponents.forEach { comp ->
              Surface(
                modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { onAddReusableComponent(comp) },
                color = WorkshopViolet.copy(alpha = 0.14f),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, WorkshopViolet.copy(alpha = 0.4f)),
              ) {
                Text(
                  text = "+ ${comp.name}",
                  style = MaterialTheme.typography.labelSmall,
                  color = WorkshopViolet,
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                )
              }
            }
          }
        }
      }
    }
  }

  if (showPalette) {
    var query by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("All") }
    val categories = mapOf(
      "Controls" to setOf(ObjectKind.BUTTON, ObjectKind.TEXT_INPUT, ObjectKind.MULTILINE_INPUT, ObjectKind.TOGGLE, ObjectKind.CHECKBOX, ObjectKind.SLIDER, ObjectKind.CHOICE, ObjectKind.TOUCH_PAD),
      "Layout" to setOf(ObjectKind.PANEL, ObjectKind.DIVIDER, ObjectKind.AUTHORING_CANVAS),
      "Authoring" to setOf(ObjectKind.AUTHORING_CANVAS, ObjectKind.OBJECT_INSPECTOR),
      "Display" to setOf(ObjectKind.LABEL, ObjectKind.HEADING, ObjectKind.PARAGRAPH, ObjectKind.PROGRESS, ObjectKind.FORMULA_BLOCK, ObjectKind.IMAGE),
      "Data" to setOf(ObjectKind.RECORD_LIST, ObjectKind.FORMULA_BLOCK, ObjectKind.FILE_STORE),
      "Media" to setOf(ObjectKind.MEDIA_PLAYER, ObjectKind.IMAGE),
      "Network" to setOf(ObjectKind.HTTP_CLIENT),
      "Graphics" to setOf(ObjectKind.DRAWING_SURFACE, ObjectKind.IMAGE),
      "Games" to setOf(ObjectKind.SPRITE, ObjectKind.OBSTACLE, ObjectKind.SCOREBOARD, ObjectKind.TIMER, ObjectKind.TOUCH_PAD)
    )
    val options = ObjectKind.entries.filter { (category == "All" || it in categories[category].orEmpty()) && it.displayName.contains(query, true) }
    AlertDialog(onDismissRequest = { showPalette = false }, title = { Text("Component library") }, text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (selectedObj?.kind == ObjectKind.AUTHORING_CANVAS) Text("Adding into selected canvas (authoring tools stay on main stage).",style=MaterialTheme.typography.bodySmall,color=WorkshopViolet)
        OutlinedTextField(query, { query = it }, label = { Text("Find a component") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          (listOf("All") + categories.keys).forEach { name -> FilterChip(selected = category == name, onClick = { category = name }, label = { Text(name) }) }
        }
        Column(Modifier.heightIn(max = 340.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          options.forEach { kind ->
            Surface(modifier = Modifier.fillMaxWidth().clickable { onAddObject(kind); showPalette = false }.testTag("palette_add_${kind.name.lowercase()}"), shape = RoundedCornerShape(12.dp), color = WorkshopCardElevated) {
              Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Add, null, tint = WorkshopViolet); Spacer(Modifier.width(8.dp)); Column { Text(kind.displayName); if(kind==ObjectKind.DRAWING_SURFACE) Text("A programmable surface for paths and touch events",style=MaterialTheme.typography.bodySmall,color=WorkshopTextSecondary) }
              }
            }
          }
          if (options.isEmpty()) Text("No matching components")
        }
      }
    }, confirmButton = { TextButton(onClick = { showPalette = false }) { Text("Close") } })
  }

  contextId?.let { id ->
    val target=project.objects.firstOrNull{it.id==id}
    val rules=project.rules.filter{it.sourceObjectId==id}
    AlertDialog(onDismissRequest={contextId=null}, title={Text(target?.name ?: "Whole screen")},text={
      Column(Modifier.heightIn(max=440.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(6.dp)) {
        if(id==DrawingOperations.STAGE) {
          Row(verticalAlignment=Alignment.CenterVertically) { Text("Use entire app content area",Modifier.weight(1f)); Switch(project.fullScreen,onSetFullScreen) }
          Text("Screen touch rules cover empty areas without placing a canvas.",style=MaterialTheme.typography.bodySmall)
        } else {
          TextButton(onClick={contextId=null;showInspectorDialog=true}) { Text("Appearance & arrangement") }
          TextButton(onClick={contextId=null;bindingId=id}) { Text("Connect to information") }
          TextButton(onClick={target?.let(onDuplicateObject);contextId=null}) { Text("Duplicate object") }
          TextButton(onClick={target?.let(onSaveAsReusable);contextId=null}) { Text("Save as reusable component") }
          TextButton(onClick={onDeleteObject(id);contextId=null}) { Text("Delete object",color=WorkshopCoral) }
        }
        HorizontalDivider()
        Text("Behavior",style=MaterialTheme.typography.titleSmall)
        rules.forEach{rule -> Row(verticalAlignment=Alignment.CenterVertically){
          TextButton(onClick={contextId=null;editingRule=rule},modifier=Modifier.weight(1f)){Text(rule.trigger.phrase+" · "+rule.actions.size+" actions")}
          IconButton(onClick={onDeleteRule(rule.id)}){Icon(Icons.Outlined.DeleteOutline,"Delete behavior")}
        }}
        Button(onClick={contextId=null;editingRule=WorkshopRule(trigger=if(id==DrawingOperations.STAGE || target?.kind==ObjectKind.DRAWING_SURFACE)EventTrigger.ON_TOUCH_START else EventTrigger.ON_TAP,sourceObjectId=id)}){Text("Add behavior")}
        if(target!=null) {
          val attached=project.relationships.filter{it.targetId==id || it.sourceId==id}
          if(attached.isNotEmpty()) { Text("Connections");attached.forEach{Text(it.name,style=MaterialTheme.typography.bodySmall)} }
        }
      }
    },confirmButton={TextButton(onClick={contextId=null}){Text("Done")}})
  }
  editingRule?.let { rule -> RuleBuilderDialog(rule,project,{editingRule=null},{onUpsertRule(it);editingRule=null}) }
  bindingId?.let { id -> BindingEditorDialog(project,id,{bindingId=null},onAddBinding) }

  if (showInspectorDialog && selectedObj != null) {
    ObjectPropertyInspectorDialog(
      obj = selectedObj,
      project = project,
      onDismiss = { showInspectorDialog = false },
      onSave = { updated ->
        onUpdateObject(updated)
        showInspectorDialog = false
      },
    )
  }
}

