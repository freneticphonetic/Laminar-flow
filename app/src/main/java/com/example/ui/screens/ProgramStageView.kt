package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.DataObject
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.engine.ObjectKind
import com.example.engine.DrawingOperations
import androidx.compose.foundation.layout.heightIn
import com.example.engine.AuthoringOperations
import com.example.engine.CapabilityRegistry
import com.example.engine.ActionStep
import com.example.engine.ActionType
import com.example.engine.ConditionOp
import com.example.engine.EventTrigger
import com.example.engine.HttpAuthType
import com.example.engine.ProjectSerializer
import com.example.engine.RuleCondition
import com.example.engine.WorkshopProject
import com.example.engine.WorkshopRule
import com.example.ui.theme.WorkshopAmber
import com.example.ui.theme.WorkshopBorder
import com.example.ui.theme.WorkshopCard
import com.example.ui.theme.WorkshopCardElevated
import com.example.ui.theme.WorkshopCoral
import com.example.ui.theme.WorkshopCyan
import com.example.ui.theme.WorkshopMint
import com.example.ui.theme.WorkshopSurface
import com.example.ui.theme.WorkshopTextSecondary
import com.example.ui.theme.WorkshopViolet

@Composable
fun ProgramStageView(
  project: WorkshopProject,
  onUpsertRule: (WorkshopRule) -> Unit,
  onDeleteRule: (String) -> Unit,
  onAddVariable: (String, String, String, Boolean) -> Unit,
  onDeleteVariable: (String) -> Unit,
) {
  var editingRule by remember { mutableStateOf<WorkshopRule?>(null) }
  var flowView by remember { mutableStateOf(false) }
  var behaviorFilter by remember { mutableStateOf<String?>(null) }
  var createBehavior by remember { mutableStateOf(false) }
  var behaviorDraft by remember { mutableStateOf("") }
  var behaviorSource by remember { mutableStateOf(DrawingOperations.STAGE) }
  var showAddVarDialog by remember { mutableStateOf(false) }

  if(createBehavior) AlertDialog(
    onDismissRequest={createBehavior=false},
    title={Text("Create touch behavior")},
    text={
      Column {
        OutlinedTextField(behaviorDraft,{behaviorDraft=it},label={Text("Behavior name")},singleLine=true)
        Row(Modifier.horizontalScroll(rememberScrollState())) {
          (listOf(DrawingOperations.STAGE to "Whole screen","@behaviorTarget" to "Behavior target")+project.objects.filter{it.kind==ObjectKind.DRAWING_SURFACE}.map{it.id to it.name}).forEach{(id,name)->
            FilterChip(selected=behaviorSource==id,onClick={behaviorSource=id},label={Text(name)})
          }
        }
        Text("Creates empty begin, move, end and cancel handlers. Add your own actions to each.")
      }
    },
    confirmButton={Button(enabled=behaviorDraft.isNotBlank() && project.rules.none{it.behaviorName==behaviorDraft.trim() && it.sourceObjectId==behaviorSource},onClick={
      val name=behaviorDraft.trim()
      listOf(EventTrigger.ON_TOUCH_START,EventTrigger.ON_TOUCH_MOVE,EventTrigger.ON_TOUCH_END,EventTrigger.ON_TOUCH_CANCEL).forEach{trigger->
        onUpsertRule(WorkshopRule(trigger=trigger,sourceObjectId=behaviorSource,behaviorName=name))
      }
      behaviorFilter=name;createBehavior=false
    }){Text("Create")}},
    dismissButton={TextButton(onClick={createBehavior=false}){Text("Cancel")}}
  )
  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Outlined.Bolt, null, tint = WorkshopAmber, modifier = Modifier.size(20.dp))
          Spacer(Modifier.width(8.dp))
          Text("Event & Action Rules", style = MaterialTheme.typography.titleMedium)
        }
        Button(
          onClick = {
            editingRule =
              WorkshopRule(
                trigger = if(behaviorFilter!=null) EventTrigger.ON_GESTURE_TAP else EventTrigger.ON_TAP,
                sourceObjectId = project.rules.firstOrNull{it.behaviorName==behaviorFilter}?.sourceObjectId ?: project.objects.firstOrNull()?.id ?: DrawingOperations.STAGE,
                actions = emptyList(),
                behaviorName=behaviorFilter.orEmpty(),
              )
          },
          modifier = Modifier.testTag("new_rule_button"),
        ) {
          Icon(Icons.Outlined.Add, null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text("New Rule")
        }
      }
    }

    item {
      Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        FilterChip(selected=!flowView,onClick={flowView=false},label={Text("Rule list")})
        FilterChip(selected=flowView,onClick={flowView=true},label={Text("Flow nodes")})
        TextButton(onClick={behaviorDraft="";behaviorSource=DrawingOperations.STAGE;createBehavior=true}) { Text("+ Touch behavior") }
      }
    }
    item {
      Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
        FilterChip(selected=behaviorFilter==null,onClick={behaviorFilter=null},label={Text("All behaviors")})
        project.rules.map{it.behaviorName}.filter{it.isNotBlank()}.distinct().forEach { name ->
          FilterChip(selected=behaviorFilter==name,onClick={behaviorFilter=name},label={Text(name)})
        }
      }
    }
    if (project.rules.isEmpty()) {
      item {
        Surface(
          color = WorkshopCard,
          shape = RoundedCornerShape(14.dp),
          border = BorderStroke(1.dp, WorkshopBorder),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            "No rules yet. Tap \"New Rule\" to connect an object event (like Tap or Collision) to actions.",
            style = MaterialTheme.typography.bodySmall,
            color = WorkshopTextSecondary,
            modifier = Modifier.padding(16.dp),
          )
        }
      }
    } else {
      items(project.rules.filter{behaviorFilter==null || it.behaviorName==behaviorFilter}.sortedBy{it.behaviorName}, key = { it.id }) { rule ->
        val srcName = project.objects.firstOrNull { it.id == rule.sourceObjectId }?.name ?: if(rule.sourceObjectId==DrawingOperations.STAGE) "Screen" else "Project"
        val secName = project.objects.firstOrNull { it.id == rule.secondaryObjectId }?.name ?: "?"
        val triggerText =
          when (rule.trigger) {
            EventTrigger.ON_BEHAVIOR_CALL -> "Behavior: ${rule.behaviorName.ifBlank{rule.id}}"
            EventTrigger.ON_CUSTOM_EVENT -> "When custom event \"${rule.behaviorName.ifBlank{"event"}}\" fires"
            EventTrigger.ON_SCREEN_LOAD -> "When project starts"
            EventTrigger.ON_TICK -> "Every frame (game tick)"
            EventTrigger.ON_COLLISION -> "When $srcName touches $secName"
            else -> "When $srcName ${rule.trigger.phrase}"
          }

        Surface(
          color = WorkshopCard,
          shape = RoundedCornerShape(16.dp),
          border = BorderStroke(1.dp, WorkshopBorder),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = triggerText,
                style = MaterialTheme.typography.titleMedium,
                color = WorkshopAmber,
                modifier = Modifier.weight(1f),
              )
              Switch(
                checked = rule.enabled,
                onCheckedChange = { onUpsertRule(rule.copy(enabled = it)) },
              )
              IconButton(onClick = { editingRule = rule }) {
                Icon(Icons.Outlined.Edit, "Edit rule", tint = WorkshopViolet)
              }
              IconButton(onClick = { onDeleteRule(rule.id) }) {
                Icon(Icons.Outlined.DeleteOutline, "Delete rule", tint = WorkshopCoral)
              }
            }

            if(rule.behaviorName.isNotBlank()) Text("Behavior: ${rule.behaviorName}",color=WorkshopViolet,style=MaterialTheme.typography.labelMedium)
            rule.condition?.let { cond ->
              Surface(
                color = WorkshopCardElevated,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Text(
                  text = "If ${cond.leftExpr} ${cond.op.label} ${cond.rightExpr}".trim(),
                  style = MaterialTheme.typography.labelMedium,
                  color = WorkshopCyan,
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                )
              }
            }

            rule.actions.forEachIndexed { index, act ->
              if(flowView) FlowActionNode(act,project,index+1,{editingRule=rule})
              else Surface(
                color = WorkshopCardElevated,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth().clickable { editingRule=rule },
              ) {
                Text("→  ${ProjectSerializer.describeAction(act, project)}",style=MaterialTheme.typography.bodySmall,color=WorkshopMint,modifier=Modifier.padding(horizontal=10.dp,vertical=7.dp))
              }
            }
          }
        }
      }
    }

    item { HorizontalDivider(color = WorkshopBorder) }

    // Variables section
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Outlined.DataObject, null, tint = WorkshopViolet, modifier = Modifier.size(20.dp))
          Spacer(Modifier.width(8.dp))
          Text("Variables", style = MaterialTheme.typography.titleMedium)
        }
        OutlinedButton(onClick = { showAddVarDialog = true }) {
          Icon(Icons.Outlined.Add, null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text("Variable")
        }
      }
    }

    if (project.variables.isEmpty()) {
      item {
        Text(
          "No project variables yet. Variables store shared state across rules and formulas.",
          style = MaterialTheme.typography.bodySmall,
          color = WorkshopTextSecondary,
        )
      }
    } else {
      items(project.variables, key = { it.id }) { variable ->
        Surface(
          color = WorkshopCard,
          shape = RoundedCornerShape(12.dp),
          border = BorderStroke(1.dp, WorkshopBorder),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "${variable.name} = ${variable.storedValue ?: variable.initialValue}" + if(variable.persistent) " • saved" else "",
              style = MaterialTheme.typography.labelMedium,
            )
            IconButton(onClick = { onDeleteVariable(variable.id) }, modifier = Modifier.size(32.dp)) {
              Icon(Icons.Outlined.DeleteOutline, "Delete variable", tint = WorkshopCoral, modifier = Modifier.size(18.dp))
            }
          }
        }
      }
    }

    item { Spacer(Modifier.height(24.dp)) }
  }

  editingRule?.let { rule ->
    RuleBuilderDialog(
      initialRule = rule,
      project = project,
      onDismiss = { editingRule = null },
      onSave = { updated ->
        onUpsertRule(updated)
        editingRule = null
      },
    )
  }

  if (showAddVarDialog) {
    var varName by remember { mutableStateOf("") }
    var varVal by remember { mutableStateOf("0") }
    var valueKind by remember { mutableStateOf("Number") }
    var persistent by remember { mutableStateOf(false) }
    AlertDialog(
      onDismissRequest = { showAddVarDialog = false },
      containerColor = WorkshopSurface,
      title = { Text("New Variable") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("What information would you like to remember?")
          Row(verticalAlignment=Alignment.CenterVertically){Text("Keep value across restarts",modifier=Modifier.weight(1f));Switch(checked=persistent,onCheckedChange={persistent=it})}
          listOf("Text" to "Words or messages","Number" to "Scores, amounts or measurements","Yes / No" to "Whether something is true","Color" to "A color name or hex value").forEach{(kind,hint)->
            FilterChip(selected=valueKind==kind,onClick={valueKind=kind;varVal=when(kind){"Number"->"0";"Yes / No"->"false";"Color"->"violet";else->""}},label={Text("$kind · $hint")})
          }
          OutlinedTextField(
            value = varName,
            onValueChange = { varName = it },
            label = { Text("Variable name (e.g. combo)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          OutlinedTextField(
            value = varVal,
            onValueChange = { varVal = it },
            label = { Text("Initial value") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            onAddVariable(varName,varVal,valueKind,persistent)
            showAddVarDialog = false
          }, enabled=varName.isNotBlank() && project.variables.none{it.name.equals(varName.trim().replace(" ","_"),true)} && (valueKind!="Number" || varVal.toDoubleOrNull()?.isFinite()==true) && (valueKind!="Yes / No" || varVal in listOf("true","false"))
        ) { Text("Add") }
      },
      dismissButton = { OutlinedButton(onClick = { showAddVarDialog = false }) { Text("Cancel") } },
    )
  }
}

@Composable
private fun FlowActionNode(step:ActionStep,project:WorkshopProject,index:Int,onEdit:()->Unit) {
  Column(Modifier.fillMaxWidth(),horizontalAlignment=Alignment.CenterHorizontally) {
    Text("↓",color=WorkshopViolet)
    Surface(color=WorkshopCardElevated,border=BorderStroke(1.dp,WorkshopBorder),shape=RoundedCornerShape(10.dp),modifier=Modifier.fillMaxWidth().clickable(onClick=onEdit)) {
      Column(Modifier.padding(10.dp)) {
        Text("$index · ${ProjectSerializer.describeAction(step,project)}",style=MaterialTheme.typography.bodySmall,color=WorkshopMint)
        if(step.type==ActionType.IF_ELSE || step.type==ActionType.REPEAT) {
          Text(if(step.type==ActionType.IF_ELSE)"True →" else "Repeat →",color=WorkshopCyan,style=MaterialTheme.typography.labelSmall)
          step.nestedSteps.forEachIndexed{i,child->FlowActionNode(child,project,i+1,onEdit)}
          if(step.type==ActionType.IF_ELSE) {
            Text("False →",color=WorkshopAmber,style=MaterialTheme.typography.labelSmall)
            step.elseSteps.forEachIndexed{i,child->FlowActionNode(child,project,i+1,onEdit)}
          }
        }
      }
    }
  }
}

@Composable
fun RuleBuilderDialog(
  initialRule: WorkshopRule,
  project: WorkshopProject,
  onDismiss: () -> Unit,
  onSave: (WorkshopRule) -> Unit,
) {
  var behaviorName by remember { mutableStateOf(initialRule.behaviorName) }
  var behaviorInputType by remember { mutableStateOf(initialRule.behaviorInputType) }
  var eventQuery by remember { mutableStateOf("") }
  var trigger by remember { mutableStateOf(initialRule.trigger) }
  var sourceObjId by remember { mutableStateOf(initialRule.sourceObjectId) }
  var secondaryObjId by remember { mutableStateOf(initialRule.secondaryObjectId) }
  var useCondition by remember { mutableStateOf(initialRule.condition != null) }
  var condLeft by remember { mutableStateOf(initialRule.condition?.leftExpr ?: "") }
  var condOp by remember { mutableStateOf(initialRule.condition?.op ?: ConditionOp.IS_NOT_EMPTY) }
  var condRight by remember { mutableStateOf(initialRule.condition?.rightExpr ?: "") }
  var actions by remember { mutableStateOf(initialRule.actions) }
  var showAddActionDialog by remember { mutableStateOf(false) }
  var editIndex by remember { mutableStateOf<Int?>(null) }

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = WorkshopSurface,
    title = { Text("Rule Builder") },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        OutlinedTextField(behaviorName,{behaviorName=it},label={Text(when(trigger){EventTrigger.ON_BEHAVIOR_CALL->"Reusable behavior name";EventTrigger.ON_CUSTOM_EVENT->"Custom event name";else->"Behavior group (optional)"})},singleLine=true,modifier=Modifier.fillMaxWidth())
        Text("1. Event (When...)", style = MaterialTheme.typography.labelLarge, color = WorkshopAmber)
        OutlinedTextField(eventQuery,{eventQuery=it},label={Text("Find an event")},singleLine=true,modifier=Modifier.fillMaxWidth())
        Row(
          modifier = Modifier.horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          CapabilityRegistry.events.filter { it.phrase.contains(eventQuery,true) }.forEach { trig ->
            FilterChip(
              selected = trigger == trig,
              onClick = { trigger = trig; if(trig.isTouchEvent && project.objects.none { it.id==sourceObjId && it.kind==ObjectKind.DRAWING_SURFACE }) sourceObjId=DrawingOperations.STAGE else if(!trig.isTouchEvent && sourceObjId==DrawingOperations.STAGE) sourceObjId=project.objects.firstOrNull()?.id ?: "" },
              label = { Text(trig.phrase) },
            )
          }
        }

        if (trigger != EventTrigger.ON_SCREEN_LOAD && trigger != EventTrigger.ON_TICK && trigger != EventTrigger.ON_BEHAVIOR_CALL && trigger != EventTrigger.ON_CUSTOM_EVENT) {
          Text("Source Object", style = MaterialTheme.typography.labelSmall, color = WorkshopTextSecondary)
          Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            if(trigger.isTouchEvent) FilterChip(selected=sourceObjId==DrawingOperations.STAGE,onClick={sourceObjId=DrawingOperations.STAGE},label={Text("Whole screen")})
            project.objects.filter { !trigger.isTouchEvent || it.kind==ObjectKind.DRAWING_SURFACE }.forEach { obj ->
              FilterChip(
                selected = sourceObjId == obj.id,
                onClick = { sourceObjId = obj.id },
                label = { Text(obj.name) },
              )
            }
          }
        }

        if (trigger == EventTrigger.ON_COLLISION) {
          Text("Collides With", style = MaterialTheme.typography.labelSmall, color = WorkshopTextSecondary)
          Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            project.objects.filter { it.id != sourceObjId }.forEach { obj ->
              FilterChip(
                selected = secondaryObjId == obj.id,
                onClick = { secondaryObjId = obj.id },
                label = { Text(obj.name) },
              )
            }
          }
        }

        if(trigger==EventTrigger.ON_BEHAVIOR_CALL) {
          Text("Called by other rules. Use Behavior input and the Behavior target object in actions; each call has its own input and locals.",style=MaterialTheme.typography.bodySmall,color=WorkshopTextSecondary)
          Text("Input type")
          Row(Modifier.horizontalScroll(rememberScrollState())){listOf("Any","Text","Number","Yes / No","Color").forEach{kind->FilterChip(selected=behaviorInputType==kind,onClick={behaviorInputType=kind},label={Text(kind)})}}
        }
        if(trigger.isTouchEvent) Text("Touch values include position (0–1), finger count, displacement (dp), elapsed time (ms), transform scale and rotation. Use gesture tap with touchCount = 2 or 3 for commands.",style=MaterialTheme.typography.bodySmall,color=WorkshopTextSecondary)
        HorizontalDivider(color = WorkshopBorder)
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text("2. Condition (Optional If)", style = MaterialTheme.typography.labelLarge, color = WorkshopCyan)
          Switch(checked = useCondition, onCheckedChange = { useCondition = it })
        }

        if (useCondition) {
          if(trigger.isTouchEvent) Row(Modifier.horizontalScroll(rememberScrollState())) {
            com.example.engine.TouchCapabilities.inputs.forEach { input ->
              FilterChip(selected=condLeft==input.name,onClick={condLeft=input.name},label={Text(input.meaning+(if(input.unit.isNotBlank()) " (${input.unit})" else ""))})
            }
          }
          VisualExpressionField(project,condLeft,{condLeft=it},"Left value")
          Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            ConditionOp.entries.forEach { op ->
              FilterChip(
                selected = condOp == op,
                onClick = { condOp = op },
                label = { Text(op.label) },
              )
            }
          }
          if (condOp !in setOf(ConditionOp.IS_NOT_EMPTY,ConditionOp.IS_TRUE)) {
            VisualExpressionField(project,condRight,{condRight=it},"Compare value")
          }
        }

        HorizontalDivider(color = WorkshopBorder)
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text("3. Actions (Do...)", style = MaterialTheme.typography.labelLarge, color = WorkshopMint)
          TextButton(onClick = { editIndex=null; showAddActionDialog = true }) { Text("+ Add Action") }
        }

        actions.forEachIndexed { idx, act ->
          Surface(
            color = WorkshopCardElevated,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                "${idx + 1}. ${ProjectSerializer.describeAction(act, project)}",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f),
              )
              TextButton(onClick={editIndex=idx;showAddActionDialog=true}) { Text("Edit") }
              if(idx>0) TextButton(onClick={actions=actions.toMutableList().apply{add(idx-1,removeAt(idx))}}) { Text("↑") }
              IconButton(
                onClick = { actions = actions.filterIndexed { i, _ -> i != idx } },
                modifier = Modifier.size(28.dp),
              ) {
                Icon(Icons.Outlined.DeleteOutline, "Remove action", tint = WorkshopCoral, modifier = Modifier.size(16.dp))
              }
            }
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          onSave(
            initialRule.copy(
              behaviorName=behaviorName.trim(),
              behaviorInputType=if(trigger==EventTrigger.ON_BEHAVIOR_CALL) behaviorInputType else "Any",
              trigger = trigger,
              sourceObjectId = if(trigger==EventTrigger.ON_BEHAVIOR_CALL || trigger==EventTrigger.ON_CUSTOM_EVENT) "" else sourceObjId,
              secondaryObjectId = secondaryObjId,
              condition =
                if (useCondition && condLeft.isNotBlank()) {
                  RuleCondition(condLeft.trim(), condOp, condRight.trim())
                } else null,
              actions = actions,
            )
          )
        }
      ) { Text("Save Rule") }
    },
    dismissButton = { OutlinedButton(onClick = onDismiss) { Text("Cancel") } },
  )

  if (showAddActionDialog) {
    AddActionStepDialog(
      project = project,
      initial=editIndex?.let{actions[it]},
      onDismiss = { showAddActionDialog = false },
      onAdd = { step ->
        actions = if(editIndex==null) actions+step else actions.mapIndexed{i,a->if(i==editIndex)step else a}
        showAddActionDialog = false
      },
    )
  }
}

@Composable
private fun AddActionStepDialog(
  project: WorkshopProject,
  onDismiss: () -> Unit,
  onAdd: (ActionStep) -> Unit,
  initial: ActionStep? = null,
) {
  var query by remember { mutableStateOf("") }
  var selectedCategory by remember { mutableStateOf("All") }
  val categories = remember { listOf("All") + CapabilityRegistry.actions.map { it.category }.distinct() }
  var diagnostic by remember { mutableStateOf<String?>(null) }
  var nested by remember { mutableStateOf(initial?.nestedSteps.orEmpty()) }
  var otherwise by remember { mutableStateOf(initial?.elseSteps.orEmpty()) }
  var editingChild by remember { mutableStateOf<Pair<Boolean,Int>?>(null) }
  var op by remember { mutableStateOf(ConditionOp.entries.firstOrNull{it.name==initial?.propertyKey} ?: ConditionOp.EQUALS) }
  var actionType by remember { mutableStateOf(initial?.type ?: ActionType.SHOW_MESSAGE) }
  var targetId by remember { mutableStateOf(initial?.targetId ?: project.objects.firstOrNull()?.id ?: "") }
  var tableId by remember { mutableStateOf(initial?.targetId ?: project.tables.firstOrNull()?.id ?: "") }
  var propKey by remember { mutableStateOf(initial?.propertyKey ?: "value") }
  var expr by remember { mutableStateOf(initial?.expression ?: "\"Record saved\"") }
  var secondaryExpr by remember { mutableStateOf(initial?.secondaryExpr ?: "0") }
  var repeatCount by remember { mutableStateOf(initial?.repeatCountExpr ?: "3") }
  var objectKind by remember { mutableStateOf(ObjectKind.entries.firstOrNull{it.name==initial?.propertyKey} ?: ObjectKind.BUTTON) }
  val fieldMappings = remember { mutableStateMapOf<String, String>().apply{putAll(initial?.fieldMappings.orEmpty())} }

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = WorkshopSurface,
    title = { Text("Add Action Step") },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedTextField(query,{query=it},label={Text("Find an action")},singleLine=true,modifier=Modifier.fillMaxWidth())
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          categories.forEach { cat ->
            FilterChip(selected = selectedCategory == cat, onClick = { selectedCategory = cat }, label = { Text(cat) })
          }
        }
        Column(Modifier.heightIn(max=170.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(3.dp)) {
          CapabilityRegistry.actions.filter{(selectedCategory == "All" || it.category == selectedCategory) && it.id.label.contains(query,true)}.forEach { capability ->
            val t=capability.id
            FilterChip(
              selected = actionType == t,
              onClick = {
                actionType = t
                diagnostic=null
                when (t) {
                  ActionType.CALL_BEHAVIOR -> {targetId=project.rules.firstOrNull{it.trigger==EventTrigger.ON_BEHAVIOR_CALL}?.id.orEmpty();expr="";secondaryExpr=""}
                  ActionType.UPDATE_RECORD,ActionType.DELETE_RECORD,ActionType.FOR_EACH_RECORD -> {tableId=project.tables.firstOrNull()?.id.orEmpty();expr="recordId";secondaryExpr="";propKey=project.tables.firstOrNull()?.fields?.firstOrNull()?.name.orEmpty()}
                  ActionType.IF_ELSE -> {expr="";secondaryExpr="";targetId=""}
                  ActionType.BEGIN_PATH, ActionType.APPEND_POINT, ActionType.END_PATH, ActionType.CLEAR_DRAWING, ActionType.UNDO_DRAWING, ActionType.REDO_DRAWING, ActionType.CANCEL_PATH, ActionType.SAVE_DRAWING -> {
                    targetId=project.objects.firstOrNull{it.kind==ObjectKind.DRAWING_SURFACE}?.id ?: DrawingOperations.STAGE
                    expr="touchX"; secondaryExpr="touchY"
                  }
                  ActionType.SHOW_MESSAGE -> expr = "\"Done!\""
                  ActionType.INCREMENT_PROPERTY -> {
                    propKey = "value"
                    expr = "1"
                  }
                  ActionType.PLAY_TONE -> {
                    expr = "587.33"
                    secondaryExpr = "120"
                  }
                  ActionType.CREATE_OBJECT -> { targetId = project.objects.firstOrNull{it.kind==ObjectKind.AUTHORING_CANVAS}?.id ?: ""; expr="" }
                  ActionType.SELECT_OBJECT -> targetId=AuthoringOperations.LAST_CREATED
                  ActionType.OPEN_INSPECTOR, ActionType.DELETE_OBJECT -> targetId=AuthoringOperations.SELECTED
                  ActionType.SAVE_DEFINITION, ActionType.UNDO_AUTHORING -> targetId=""
                  ActionType.MOVE_OBJECT -> {
                    expr = "0.05"
                    secondaryExpr = "0"
                  }
                  ActionType.MEDIA_LOAD, ActionType.MEDIA_PLAY, ActionType.MEDIA_PAUSE, ActionType.MEDIA_STOP,
                  ActionType.MEDIA_SEEK, ActionType.MEDIA_SET_VOLUME, ActionType.MEDIA_NEXT, ActionType.MEDIA_PREV, ActionType.MEDIA_ADD_TRACK -> {
                    targetId = project.objects.firstOrNull { it.kind == ObjectKind.MEDIA_PLAYER }?.id.orEmpty()
                    expr = when (t) { ActionType.MEDIA_SET_VOLUME -> "0.8"; ActionType.MEDIA_SEEK -> "0"; else -> "" }
                    secondaryExpr = ""
                  }
                  ActionType.HTTP_REQUEST -> {
                    targetId = project.objects.firstOrNull { it.kind == ObjectKind.HTTP_CLIENT }?.id.orEmpty()
                    propKey = "GET"; expr = ""; secondaryExpr = ""
                  }
                  ActionType.PARSE_JSON -> { targetId = ""; expr = "httpBody"; secondaryExpr = "" }
                  ActionType.PICK_FILE, ActionType.EXPORT_FILE -> {
                    targetId = project.objects.firstOrNull { it.kind == ObjectKind.FILE_STORE }?.id.orEmpty()
                    expr = if (t == ActionType.PICK_FILE) "*/*" else ""
                    secondaryExpr = "export.txt"
                  }
                  ActionType.SAVE_KEY_VALUE, ActionType.LOAD_KEY_VALUE -> { targetId = "myKey"; expr = ""; secondaryExpr = "" }
                  ActionType.ADD_LAYER, ActionType.SELECT_LAYER, ActionType.SET_LAYER_VISIBLE, ActionType.DELETE_LAYER, ActionType.SET_BRUSH -> {
                    targetId = project.objects.firstOrNull { it.kind == ObjectKind.DRAWING_SURFACE }?.id ?: DrawingOperations.STAGE
                    expr = if (t == ActionType.SET_BRUSH) "violet" else "Layer 2"
                    secondaryExpr = if (t == ActionType.SET_LAYER_VISIBLE) "true" else "4"
                  }
                  ActionType.PLAY_ANIMATION, ActionType.STOP_ANIMATION -> {
                    targetId = project.objects.firstOrNull { it.kind == ObjectKind.IMAGE || it.kind == ObjectKind.SPRITE }?.id.orEmpty()
                    expr = "6"
                  }
                  ActionType.SET_VELOCITY -> { expr = "0.2"; secondaryExpr = "0" }
                  ActionType.START_TIMER, ActionType.STOP_TIMER, ActionType.RESET_TIMER -> {
                    targetId = project.objects.firstOrNull { it.kind == ObjectKind.TIMER }?.id.orEmpty()
                  }
                  ActionType.EMIT_EVENT -> { expr = "\"myEvent\""; secondaryExpr = "" }
                  else -> {}
                }
              },
              label = { Text(t.label) },
            )
          }
        }

        Text("Event inputs (when available)",style=MaterialTheme.typography.labelSmall)
        Row(Modifier.horizontalScroll(rememberScrollState())) {
          com.example.engine.TouchCapabilities.inputs.forEach { input ->
            FilterChip(selected=expr==input.name,onClick={expr=input.name},label={Text(input.meaning+(if(input.unit.isNotBlank()) " (${input.unit})" else ""))})
          }
        }
        val info=CapabilityRegistry.action(actionType)
        if(info.args.isNotEmpty()) Text(info.args.joinToString(" · "){ "${it.label}: ${it.type.name.lowercase()}" },style=MaterialTheme.typography.labelSmall,color=WorkshopTextSecondary)
        diagnostic?.let{Text(it,color=WorkshopCoral)}
        when (actionType) {
          ActionType.BEGIN_PATH, ActionType.APPEND_POINT, ActionType.END_PATH, ActionType.CLEAR_DRAWING, ActionType.UNDO_DRAWING, ActionType.REDO_DRAWING, ActionType.CANCEL_PATH, ActionType.SAVE_DRAWING -> {
            Text("Drawing target")
            Column {
              (listOf(DrawingOperations.STAGE to "Whole screen","@behaviorTarget" to "Behavior target")+project.objects.filter{it.kind==ObjectKind.DRAWING_SURFACE}.map{it.id to it.name}).forEach{(id,name)->FilterChip(selected=targetId==id,onClick={targetId=id},label={Text(name)})}
            }
            Text(when(actionType){
              ActionType.BEGIN_PATH -> "Start a new stroke at a coordinate."
              ActionType.APPEND_POINT -> "Extend the active stroke to a coordinate."
              ActionType.END_PATH -> "Finish the active stroke."
              ActionType.CLEAR_DRAWING -> "Remove all strokes."
              ActionType.UNDO_DRAWING -> "Remove the most recent stroke."
              ActionType.REDO_DRAWING -> "Restore the most recently undone stroke."
              ActionType.CANCEL_PATH -> "Discard the active stroke."
              else -> "Save the current strokes locally, so they reopen later."
            })
            if(actionType in setOf(ActionType.BEGIN_PATH,ActionType.APPEND_POINT)) {
              VisualExpressionField(project,expr,{expr=it},"Horizontal coordinate")
              VisualExpressionField(project,secondaryExpr,{secondaryExpr=it},"Vertical coordinate")
              TextButton(onClick={expr="touchX";secondaryExpr="touchY"}) { Text("Use touch position") }
            }
            if(actionType==ActionType.BEGIN_PATH) {
              OutlinedTextField(fieldMappings["color"] ?: "",{fieldMappings["color"]=it},label={Text("Color (optional, e.g. black)")},modifier=Modifier.fillMaxWidth())
              OutlinedTextField(fieldMappings["width"] ?: "",{fieldMappings["width"]=it},label={Text("Stroke width (optional, dp)")},modifier=Modifier.fillMaxWidth())
              OutlinedTextField(fieldMappings["tool"] ?: "",{fieldMappings["tool"]=it},label={Text("Tool (pen, eraser, line, rect, circle)")},modifier=Modifier.fillMaxWidth())
              OutlinedTextField(fieldMappings["opacity"] ?: "",{fieldMappings["opacity"]=it},label={Text("Opacity (0.1–1.0)")},modifier=Modifier.fillMaxWidth())
            }
          }
          ActionType.ADD_LAYER, ActionType.SELECT_LAYER, ActionType.SET_LAYER_VISIBLE, ActionType.DELETE_LAYER, ActionType.SET_BRUSH -> {
            Text("Drawing surface")
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              (listOf(DrawingOperations.STAGE to "Whole screen") + project.objects.filter { it.kind == ObjectKind.DRAWING_SURFACE }.map { it.id to it.name }).forEach { (id, name) ->
                FilterChip(selected = targetId == id, onClick = { targetId = id }, label = { Text(name) })
              }
            }
            if (actionType == ActionType.SET_BRUSH) {
              VisualExpressionField(project, expr, { expr = it }, "Brush color (e.g. cyan, #FF0000)")
              VisualExpressionField(project, secondaryExpr, { secondaryExpr = it }, "Stroke width (dp)")
              Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("pen", "eraser", "line", "rect", "circle").forEach { tool ->
                  FilterChip(selected = fieldMappings["tool"] == tool, onClick = { fieldMappings["tool"] = tool }, label = { Text(tool) })
                }
              }
              OutlinedTextField(
                value = fieldMappings["opacity"] ?: "",
                onValueChange = { fieldMappings["opacity"] = it },
                label = { Text("Brush opacity (0.05–1.0, optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("action_brush_opacity_input"),
              )
            } else {
              VisualExpressionField(project, expr, { expr = it }, "Layer name or ID")
              if (actionType == ActionType.SET_LAYER_VISIBLE) {
                VisualExpressionField(project, secondaryExpr, { secondaryExpr = it }, "Visible (true / false)")
              }
            }
          }
          ActionType.MEDIA_LOAD, ActionType.MEDIA_PLAY, ActionType.MEDIA_PAUSE, ActionType.MEDIA_STOP,
          ActionType.MEDIA_SEEK, ActionType.MEDIA_SET_VOLUME, ActionType.MEDIA_NEXT, ActionType.MEDIA_PREV, ActionType.MEDIA_ADD_TRACK -> {
            Text("Media Player")
            val players = project.objects.filter { it.kind == ObjectKind.MEDIA_PLAYER }
            if (players.isEmpty()) Text("Add a Media Player in Assemble first.", color = WorkshopCoral)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              players.forEach { p -> FilterChip(selected = targetId == p.id, onClick = { targetId = p.id }, label = { Text(p.name) }) }
            }
            if (actionType in setOf(ActionType.MEDIA_LOAD, ActionType.MEDIA_ADD_TRACK)) {
              VisualExpressionField(project, expr, { expr = it }, "Media URL or URI")
              VisualExpressionField(project, secondaryExpr, { secondaryExpr = it }, "Title (optional)")
            }
            if (actionType == ActionType.MEDIA_ADD_TRACK) {
              OutlinedTextField(fieldMappings["artist"] ?: "", { fieldMappings["artist"] = it }, label = { Text("Artist (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
            if (actionType == ActionType.MEDIA_SEEK) VisualExpressionField(project, expr, { expr = it }, "Seek position (ms)")
            if (actionType == ActionType.MEDIA_SET_VOLUME) VisualExpressionField(project, expr, { expr = it }, "Volume (0.0 to 1.0)")
          }
          ActionType.HTTP_REQUEST -> {
            Text("HTTP Request client")
            val clients = project.objects.filter { it.kind == ObjectKind.HTTP_CLIENT }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              clients.forEach { c -> FilterChip(selected = targetId == c.id, onClick = { targetId = c.id }, label = { Text(c.name) }) }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              listOf("GET", "POST", "PUT", "PATCH", "DELETE").forEach { m ->
                FilterChip(selected = propKey == m, onClick = { propKey = m }, label = { Text(m) })
              }
            }
            VisualExpressionField(project, expr, { expr = it }, "URL (blank uses client URL)")
            VisualExpressionField(project, secondaryExpr, { secondaryExpr = it }, "Request body (optional)")
            OutlinedTextField(fieldMappings["params"] ?: "", { fieldMappings["params"] = it }, label = { Text("Query params (k=v; k2=v2 or JSON)") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(fieldMappings["headers"] ?: "", { fieldMappings["headers"] = it }, label = { Text("Headers (Name: Value; ... or JSON)") }, modifier = Modifier.fillMaxWidth())
            Text("Auth override (optional)", style = MaterialTheme.typography.labelSmall)
            val selAuth = fieldMappings["authType"].orEmpty()
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              FilterChip(selected = selAuth.isBlank(), onClick = { fieldMappings.remove("authType") }, label = { Text("Use client") })
              HttpAuthType.entries.forEach { at ->
                FilterChip(selected = selAuth == at.name, onClick = { fieldMappings["authType"] = at.name }, label = { Text(at.label) })
              }
            }
            if (selAuth.isNotBlank() && selAuth != HttpAuthType.NONE.name) {
              OutlinedTextField(
                value = fieldMappings["authValue"] ?: "",
                onValueChange = { fieldMappings["authValue"] = it },
                label = { Text(if (selAuth == HttpAuthType.BASIC.name) "Username:password" else "Token or API key") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("action_http_auth_value_input"),
              )
              if (selAuth == HttpAuthType.API_KEY.name) {
                OutlinedTextField(
                  value = fieldMappings["authHeaderName"] ?: "",
                  onValueChange = { fieldMappings["authHeaderName"] = it },
                  label = { Text("API key header name (default X-API-Key)") },
                  singleLine = true,
                  modifier = Modifier.fillMaxWidth(),
                )
              }
            }
            OutlinedTextField(fieldMappings["responseVar"] ?: "", { fieldMappings["responseVar"] = it }, label = { Text("Store response in variable (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
          }
          ActionType.PARSE_JSON -> {
            OutlinedTextField(targetId, { targetId = it }, label = { Text("Save result into variable name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            VisualExpressionField(project, expr, { expr = it }, "JSON text (e.g. httpBody)")
            VisualExpressionField(project, secondaryExpr, { secondaryExpr = it }, "JSON path (e.g. items[0].name)")
          }
          ActionType.PICK_FILE, ActionType.EXPORT_FILE -> {
            val stores = project.objects.filter { it.kind == ObjectKind.FILE_STORE }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              stores.forEach { s -> FilterChip(selected = targetId == s.id, onClick = { targetId = s.id }, label = { Text(s.name) }) }
            }
            if (actionType == ActionType.PICK_FILE) {
              VisualExpressionField(project, expr, { expr = it }, "MIME filter (e.g. */*, application/json)")
            } else {
              VisualExpressionField(project, expr, { expr = it }, "Content to export")
              VisualExpressionField(project, secondaryExpr, { secondaryExpr = it }, "Filename (e.g. notes.txt)")
            }
          }
          ActionType.SAVE_KEY_VALUE, ActionType.LOAD_KEY_VALUE -> {
            OutlinedTextField(targetId, { targetId = it }, label = { Text("Storage key") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            if (actionType == ActionType.SAVE_KEY_VALUE) {
              VisualExpressionField(project, expr, { expr = it }, "Value to persist locally")
            } else {
              OutlinedTextField(expr, { expr = it }, label = { Text("Load into variable name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
              VisualExpressionField(project, secondaryExpr, { secondaryExpr = it }, "Default if missing")
            }
          }
          ActionType.PLAY_ANIMATION, ActionType.STOP_ANIMATION, ActionType.SET_VELOCITY -> {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              project.objects.forEach { o -> FilterChip(selected = targetId == o.id, onClick = { targetId = o.id }, label = { Text(o.name) }) }
            }
            if (actionType == ActionType.PLAY_ANIMATION) VisualExpressionField(project, expr, { expr = it }, "Frames per second (FPS)")
            if (actionType == ActionType.SET_VELOCITY) {
              VisualExpressionField(project, expr, { expr = it }, "Velocity X")
              VisualExpressionField(project, secondaryExpr, { secondaryExpr = it }, "Velocity Y")
            }
          }
          ActionType.START_TIMER, ActionType.STOP_TIMER, ActionType.RESET_TIMER -> {
            val timers = project.objects.filter { it.kind == ObjectKind.TIMER }
            if (timers.isEmpty()) Text("Add a Timer in Assemble first.", color = WorkshopCoral)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              timers.forEach { t -> FilterChip(selected = targetId == t.id, onClick = { targetId = t.id }, label = { Text(t.name) }) }
            }
          }
          ActionType.EMIT_EVENT -> {
            VisualExpressionField(project, expr, { expr = it }, "Custom event name")
            VisualExpressionField(project, secondaryExpr, { secondaryExpr = it }, "Payload value (optional)")
          }
          ActionType.CREATE_OBJECT -> {
            Text("Destination editable canvas")
            Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){
              project.objects.filter{it.kind==ObjectKind.AUTHORING_CANVAS}.forEach{ obj -> FilterChip(selected=targetId==obj.id,onClick={targetId=obj.id},label={Text(obj.name)})}
            }
            if(project.objects.none{it.kind==ObjectKind.AUTHORING_CANVAS}) Text("Add an Editable Canvas in Assemble first.",color=WorkshopCoral)
            Text("Object type")
            Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){
              ObjectKind.entries.filter{AuthoringOperations.canNest(it)}.forEach{ kind->FilterChip(selected=objectKind==kind,onClick={objectKind=kind},label={Text(kind.displayName)}) }
            }
            OutlinedTextField(expr,{expr=it},label={Text("Optional name or expression")},modifier=Modifier.fillMaxWidth())
          }
          ActionType.SELECT_OBJECT, ActionType.OPEN_INSPECTOR, ActionType.DELETE_OBJECT -> {
            Text("Choose an editable canvas object")
            Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){
              listOf(AuthoringOperations.SELECTED to "Selected object",AuthoringOperations.LAST_CREATED to "Last created").plus(project.objects.filter{it.parentId!=null}.map{it.id to it.name}).forEach{ (id,name)->FilterChip(selected=targetId==id,onClick={targetId=id},label={Text(name)}) }
            }
          }
          ActionType.SAVE_DEFINITION -> Text("Persist the current editable canvas objects in this project on this device.")
          ActionType.UNDO_AUTHORING -> Text("Restore the preceding canvas editing operation. Save separately to persist the result.")
          ActionType.CALL_BEHAVIOR -> {
            Text("Reusable behavior")
            if(project.rules.none{it.trigger==EventTrigger.ON_BEHAVIOR_CALL}) Text("Create a rule with the reusable behavior event first.",color=WorkshopCoral)
            project.rules.filter{it.trigger==EventTrigger.ON_BEHAVIOR_CALL}.forEach { rule ->
              FilterChip(selected=targetId==rule.id,onClick={targetId=rule.id},label={Text(rule.behaviorName.ifBlank{rule.id})})
            }
            VisualExpressionField(project,expr,{expr=it},"Behavior input")
            Text("Target (optional)")
            Row(Modifier.horizontalScroll(rememberScrollState())){
              (listOf("" to "None",DrawingOperations.STAGE to "Whole screen","@behaviorTarget" to "Current behavior target")+project.objects.map{it.id to it.name}).forEach{(id,name)->
                FilterChip(selected=secondaryExpr==id,onClick={secondaryExpr=id},label={Text(name)})
              }
            }
          }
          ActionType.UPDATE_RECORD,ActionType.DELETE_RECORD,ActionType.FOR_EACH_RECORD -> {
            Text("Data type")
            Row(Modifier.horizontalScroll(rememberScrollState())){
              project.tables.forEach{table->FilterChip(selected=tableId==table.id,onClick={tableId=table.id;propKey=table.fields.firstOrNull()?.name.orEmpty()},label={Text(table.name)})}
            }
            if(actionType==ActionType.FOR_EACH_RECORD){
              Text("Each record has a Current record ID; at most 50 rows per call.",color=WorkshopTextSecondary)
              nested.forEachIndexed{i,a->Row(verticalAlignment=Alignment.CenterVertically){
                TextButton(onClick={editingChild=false to i},modifier=Modifier.weight(1f)){Text(ProjectSerializer.describeAction(a,project))}
                IconButton(onClick={nested=nested.filterIndexed{j,_->j!=i}}){Icon(Icons.Outlined.DeleteOutline,"Remove step")}
              }}
              TextButton(onClick={editingChild=false to -1}){Text("+ Add step")}
            } else {
              VisualExpressionField(project,expr,{expr=it},"Record ID (select list value or current record ID)")
              if(actionType==ActionType.UPDATE_RECORD){
                Row(Modifier.horizontalScroll(rememberScrollState())){
                  project.tables.firstOrNull{it.id==tableId}?.fields.orEmpty().forEach{field->FilterChip(selected=propKey==field.name,onClick={propKey=field.name},label={Text("${field.name} · ${field.type.label}")})}
                }
                VisualExpressionField(project,secondaryExpr,{secondaryExpr=it},"New field value")
              }
            }
          }
          ActionType.CREATE_RECORD -> {
            if (project.tables.isEmpty()) {
              Text("Create a Data Type in 02 Connect first.", color = WorkshopCoral, style = MaterialTheme.typography.bodySmall)
            } else {
              Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                project.tables.forEach { tbl ->
                  FilterChip(
                    selected = tableId == tbl.id,
                    onClick = { tableId = tbl.id },
                    label = { Text(tbl.name) },
                  )
                }
              }
              val tbl = project.tables.firstOrNull { it.id == tableId } ?: project.tables.first()
              tbl.fields.forEach { fld ->
                OutlinedTextField(
                  value = fieldMappings[fld.name] ?: if (fld.name.equals("Date", true)) "Current date" else "",
                  onValueChange = { fieldMappings[fld.name] = it },
                  label = { Text("${fld.name} = (expression)") },
                  singleLine = true,
                  modifier = Modifier.fillMaxWidth(),
                )
              }
            }
          }
          ActionType.SHOW_MESSAGE -> {
            VisualExpressionField(project,expr,{expr=it},"Message expression")
          }
          ActionType.SET_PROPERTY,
          ActionType.INCREMENT_PROPERTY,
          ActionType.MOVE_OBJECT,
          ActionType.CLEAR_INPUT -> {
            Row(
              modifier = Modifier.horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              FilterChip(selected=targetId=="@behaviorTarget",onClick={targetId="@behaviorTarget"},label={Text("Behavior target")})
              FilterChip(selected = targetId == AuthoringOperations.SELECTED, onClick = { targetId = AuthoringOperations.SELECTED }, label = { Text("Selected object") })
              project.objects.forEach { obj ->
                FilterChip(
                  selected = targetId == obj.id,
                  onClick = { targetId = obj.id },
                  label = { Text(obj.name) },
                )
              }
            }
            if (actionType == ActionType.SET_PROPERTY || actionType == ActionType.INCREMENT_PROPERTY) {
              Row(Modifier.horizontalScroll(rememberScrollState())){
                project.objects.firstOrNull{it.id==targetId}?.properties?.keys.orEmpty().forEach{key->FilterChip(selected=propKey==key,onClick={propKey=key},label={Text(key)})}
              }
              OutlinedTextField(
                value = propKey,
                onValueChange = { propKey = it },
                label = { Text("Property (value, text, x, y)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
              )
              VisualExpressionField(project,expr,{expr=it},"Expression")
            } else if (actionType == ActionType.MOVE_OBJECT) {
              VisualExpressionField(project,expr,{expr=it},"Delta X (-0.5..0.5)")
              VisualExpressionField(project,secondaryExpr,{secondaryExpr=it},"Delta Y (-0.5..0.5)")
            }
          }
          ActionType.SET_VARIABLE, ActionType.SET_SESSION_VALUE, ActionType.SET_LOCAL_VALUE -> {
            OutlinedTextField(
              value = targetId,
              onValueChange = { targetId = it },
              label = { Text("Variable name") },
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
            )
            VisualExpressionField(project,expr,{expr=it},"Value expression")
          }
          ActionType.PLAY_TONE -> {
            VisualExpressionField(project,expr,{expr=it},"Frequency Hz (e.g. 587.33)")
            VisualExpressionField(project,secondaryExpr,{secondaryExpr=it},"Duration ms (e.g. 120)")
          }
          ActionType.REPEAT, ActionType.IF_ELSE -> {
            if(actionType==ActionType.REPEAT) VisualExpressionField(project,repeatCount,{repeatCount=it},"Repeat count")
            else {
              VisualExpressionField(project,expr,{expr=it},"If this value")
              Row(Modifier.horizontalScroll(rememberScrollState())) { ConditionOp.entries.forEach { c -> FilterChip(selected=op==c,onClick={op=c},label={Text(c.label)}) } }
              if(op !in setOf(ConditionOp.IS_NOT_EMPTY,ConditionOp.IS_TRUE)) VisualExpressionField(project,secondaryExpr,{secondaryExpr=it},"Compare with")
            }
            Text(if(actionType==ActionType.IF_ELSE)"Then" else "Repeated steps",color=WorkshopMint)
            nested.forEachIndexed{i,a -> Row(verticalAlignment=Alignment.CenterVertically){
              TextButton(onClick={editingChild=false to i},modifier=Modifier.weight(1f)){Text(ProjectSerializer.describeAction(a,project))}
              IconButton(onClick={nested=nested.filterIndexed{j,_->j!=i}}){Icon(Icons.Outlined.DeleteOutline,"Delete nested action")}
            }}
            TextButton(onClick={editingChild=false to -1}){Text("+ Add step")}
            if(actionType==ActionType.IF_ELSE) {
              Text("Otherwise",color=WorkshopCyan)
              otherwise.forEachIndexed{i,a -> Row(verticalAlignment=Alignment.CenterVertically){
                TextButton(onClick={editingChild=true to i},modifier=Modifier.weight(1f)){Text(ProjectSerializer.describeAction(a,project))}
                IconButton(onClick={otherwise=otherwise.filterIndexed{j,_->j!=i}}){Icon(Icons.Outlined.DeleteOutline,"Delete alternative action")}
              }}
              TextButton(onClick={editingChild=true to -1}){Text("+ Add alternative step")}
            }
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val step =
            when (actionType) {
              ActionType.BEGIN_PATH, ActionType.APPEND_POINT, ActionType.END_PATH, ActionType.CLEAR_DRAWING, ActionType.UNDO_DRAWING, ActionType.REDO_DRAWING, ActionType.CANCEL_PATH, ActionType.SAVE_DRAWING,
              ActionType.HTTP_REQUEST, ActionType.MEDIA_ADD_TRACK, ActionType.SET_BRUSH, ActionType.EXPORT_FILE -> ActionStep(type=actionType,targetId=targetId,propertyKey=propKey,expression=expr,secondaryExpr=secondaryExpr,fieldMappings=fieldMappings.toMap())
              ActionType.CREATE_OBJECT -> ActionStep(type=actionType,targetId=targetId,propertyKey=objectKind.name,expression=expr)
              ActionType.CREATE_RECORD -> {
                val tbl = project.tables.firstOrNull { it.id == tableId } ?: project.tables.firstOrNull()
                val maps =
                  tbl?.fields?.associate { f ->
                    f.name to (fieldMappings[f.name] ?: if (f.name.equals("Date", true)) "Current date" else "")
                  } ?: emptyMap()
                ActionStep(
                  type = ActionType.CREATE_RECORD,
                  targetId = tbl?.id ?: "",
                  fieldMappings = maps,
                )
              }
              ActionType.FOR_EACH_RECORD -> ActionStep(type=actionType,targetId=tableId,nestedSteps=nested)
              ActionType.UPDATE_RECORD,ActionType.DELETE_RECORD -> ActionStep(type=actionType,targetId=tableId,propertyKey=propKey,expression=expr,secondaryExpr=secondaryExpr)
              ActionType.REPEAT -> ActionStep(type=actionType,repeatCountExpr=repeatCount,nestedSteps=nested)
              ActionType.IF_ELSE -> ActionStep(type=actionType,propertyKey=op.name,expression=expr,secondaryExpr=secondaryExpr,nestedSteps=nested,elseSteps=otherwise)
              else ->
                ActionStep(
                  type = actionType,
                  targetId = targetId,
                  propertyKey = propKey,
                  expression = expr,
                  secondaryExpr = secondaryExpr,
                )
            }
          diagnostic=CapabilityRegistry.diagnostic(step,project)
          if(diagnostic==null) onAdd(if(initial!=null)step.copy(id=initial.id) else step)
        }
      ) { Text("Add Step") }
    },
    dismissButton = { OutlinedButton(onClick = onDismiss) { Text("Cancel") } },
  )
  editingChild?.let { (alt,index) ->
    val current=if(alt) otherwise else nested
    AddActionStepDialog(project,onDismiss={editingChild=null},onAdd={ step ->
      val modified=if(index<0) current+step else current.mapIndexed{i,a->if(i==index)step else a}
      if(alt) otherwise=modified else nested=modified
      editingChild=null
    },initial=current.getOrNull(index))
  }
}
