package com.example.engine

import org.json.JSONArray
import org.json.JSONObject

/**
 * Deterministic JSON serialization, human-readable Smalltalk/HyperCard blueprint generation,
 * and self-contained offline HTML5 single-file export for Workshop projects.
 */
object ProjectSerializer {

  fun toJson(project: WorkshopProject): String {
    val root = JSONObject()
    fun recursiveActions(steps:List<ActionStep>):Boolean = steps.any{it.type in setOf(ActionType.CREATE_OBJECT,ActionType.SELECT_OBJECT,ActionType.OPEN_INSPECTOR,ActionType.SAVE_DEFINITION,ActionType.UNDO_AUTHORING,ActionType.DELETE_OBJECT) || recursiveActions(it.nestedSteps) || recursiveActions(it.elseSteps)}
    val requiresV2=project.objects.any{it.parentId!=null || it.kind in setOf(ObjectKind.AUTHORING_CANVAS,ObjectKind.OBJECT_INSPECTOR)} || project.rules.any{recursiveActions(it.actions)}
    fun drawingActions(steps: List<ActionStep>): Boolean = steps.any { it.type in setOf(ActionType.IF_ELSE,ActionType.BEGIN_PATH,ActionType.APPEND_POINT,ActionType.END_PATH,ActionType.CLEAR_DRAWING,ActionType.UNDO_DRAWING,ActionType.SAVE_DRAWING) || drawingActions(it.nestedSteps) || drawingActions(it.elseSteps) }
    val requiresV3=project.fullScreen || project.stageDrawing.isNotBlank() || project.objects.any { it.kind==ObjectKind.DRAWING_SURFACE } || project.rules.any { it.trigger in setOf(EventTrigger.ON_TOUCH_START,EventTrigger.ON_TOUCH_MOVE,EventTrigger.ON_TOUCH_END) || drawingActions(it.actions) }
    fun newActions(steps:List<ActionStep>):Boolean=steps.any{it.type in setOf(ActionType.REDO_DRAWING,ActionType.CANCEL_PATH,ActionType.SET_SESSION_VALUE) || newActions(it.nestedSteps) || newActions(it.elseSteps)}
    val requiresV4=project.objects.any{it.rotationDegrees!=0f || it.fillHeight} || project.rules.any{it.behaviorName.isNotBlank() || it.trigger in setOf(EventTrigger.ON_TOUCH_CANCEL,EventTrigger.ON_GESTURE_TAP,EventTrigger.ON_GESTURE_TRANSFORM) || newActions(it.actions)}
    val requiresV5=project.variables.any{it.valueType!="Any" || it.persistent || it.storedValue!=null} || project.relationships.any{CapabilityRegistry.newExpression(it.sourceDetail)} || project.objects.any{obj->obj.properties.values.any{CapabilityRegistry.newExpression(it.asString())}} || project.rules.any { it.trigger==EventTrigger.ON_BEHAVIOR_CALL || it.condition?.op==ConditionOp.IS_TRUE || it.condition?.let{c->CapabilityRegistry.newExpression(c.leftExpr)||CapabilityRegistry.newExpression(c.rightExpr)}==true || CapabilityRegistry.requiresV5(it.actions) }
    val requiresV6=project.objects.any{it.kind in CapabilityRegistry.v6ObjectKinds || it.properties.values.any{v->CapabilityRegistry.newExpressionV6(v.asString())} || (it.kind==ObjectKind.DRAWING_SURFACE && (it.properties["savedDrawing"]?.asString()?.trimStart()?.startsWith("{")==true || it.properties.containsKey("brushTool")))} || project.rules.any { it.trigger in CapabilityRegistry.v6Triggers || it.condition?.let{c->CapabilityRegistry.newExpressionV6(c.leftExpr)||CapabilityRegistry.newExpressionV6(c.rightExpr)}==true || CapabilityRegistry.requiresV6(it.actions) }
    root.put("formatVersion", if(requiresV6) 6 else if(requiresV5) 5 else if(requiresV4) 4 else if(requiresV3) 3 else if(requiresV2) 2 else 1)
    root.put("id", project.id)
    root.put("name", project.name)
    root.put("lens", project.lens.name)
    root.put("description", project.description)
    root.put("stageBackground", project.stageBackground)
    if(project.fullScreen) root.put("fullScreen",true)
    if(project.stageDrawing.isNotBlank()) root.put("stageDrawing",project.stageDrawing)
    root.put("updatedAt", project.updatedAt)

    root.put("objects", JSONArray().apply { project.objects.forEach { put(objectToJson(it)) } })
    root.put("tables", JSONArray().apply { project.tables.forEach { put(tableToJson(it)) } })
    root.put("records", JSONArray().apply { project.records.forEach { put(recordToJson(it)) } })
    root.put(
      "relationships",
      JSONArray().apply { project.relationships.forEach { put(relationshipToJson(it)) } },
    )
    root.put("rules", JSONArray().apply { project.rules.forEach { put(ruleToJson(it)) } })
    root.put(
      "variables",
      JSONArray().apply {
        project.variables.forEach { v ->
          put(
            JSONObject()
              .put("id", v.id)
              .put("name", v.name)
              .put("initialValue", v.initialValue).apply { if(v.valueType!="Any") put("valueType",v.valueType); if(v.persistent) put("persistent",true); if(v.storedValue!=null && v.persistent) put("storedValue",v.storedValue) }
          )
        }
      },
    )
    return root.toString(2)
  }

  fun fromJson(jsonStr: String): WorkshopProject {
    require(jsonStr.length <= 8_000_000) { "Project exceeds the current size limit" }
    val root = JSONObject(jsonStr)
    require(root.optInt("formatVersion", 1) in 1..6) { "Unsupported Workshop project version" }
    require(root.has("name") && root.has("lens") && root.optJSONArray("objects") != null) { "Not a Workshop project" }
    val lens =
      runCatching { ProjectLens.valueOf(root.optString("lens", ProjectLens.APPLICATION.name)) }
        .getOrDefault(ProjectLens.APPLICATION)

    val objects = mutableListOf<WorkshopObject>()
    val objArr = root.optJSONArray("objects") ?: JSONArray()
    for (i in 0 until objArr.length()) {
      objects += jsonToObject(objArr.getJSONObject(i))
    }

    val tables = mutableListOf<DataTypeSchema>()
    val tblArr = root.optJSONArray("tables") ?: JSONArray()
    for (i in 0 until tblArr.length()) {
      tables += jsonToTable(tblArr.getJSONObject(i))
    }

    val records = mutableListOf<DataRecord>()
    val recArr = root.optJSONArray("records") ?: JSONArray()
    for (i in 0 until recArr.length()) {
      records += jsonToRecord(recArr.getJSONObject(i))
    }

    val relationships = mutableListOf<DataRelationship>()
    val relArr = root.optJSONArray("relationships") ?: JSONArray()
    for (i in 0 until relArr.length()) {
      relationships += jsonToRelationship(relArr.getJSONObject(i))
    }

    val rules = mutableListOf<WorkshopRule>()
    val rulArr = root.optJSONArray("rules") ?: JSONArray()
    for (i in 0 until rulArr.length()) {
      rules += jsonToRule(rulArr.getJSONObject(i))
    }

    val variables = mutableListOf<WorkshopVariable>()
    val varArr = root.optJSONArray("variables") ?: JSONArray()
    for (i in 0 until varArr.length()) {
      val v = varArr.getJSONObject(i)
      variables +=
        WorkshopVariable(
          id = v.optString("id", newId("var")),
          name = v.optString("name", "var"),
          initialValue = v.optString("initialValue", "0"),
          valueType=v.optString("valueType","Any"),
          persistent=v.optBoolean("persistent",false),
          storedValue=if(v.optBoolean("persistent",false) && v.has("storedValue")) v.optString("storedValue") else null,
        )
    }

    require(objects.map { it.id }.distinct().size == objects.size) { "Duplicate object IDs" }
    require(objects.all { obj -> obj.parentId == null || (obj.kind !in setOf(ObjectKind.AUTHORING_CANVAS, ObjectKind.OBJECT_INSPECTOR) && objects.any { it.id == obj.parentId && it.kind == ObjectKind.AUTHORING_CANVAS && it.parentId == null }) }) { "Invalid canvas relationship" }
    require(tables.map { it.id }.distinct().size == tables.size) { "Duplicate table IDs" }
    require(objects.all { it.x.isFinite() && it.y.isFinite() && it.widthFraction in 0.01f..1f && it.heightDp in 1f..4000f && it.rotationDegrees.isFinite() }) { "Invalid object geometry" }
    return WorkshopProject(
      id = root.optString("id", newId("prj")),
      name = root.optString("name", "Untitled Project"),
      lens = lens,
      description = root.optString("description", ""),
      objects = objects,
      tables = tables,
      records = records,
      relationships = relationships,
      rules = rules,
      variables = variables,
      stageBackground = root.optString("stageBackground", "obsidian"),
      fullScreen=root.optBoolean("fullScreen",false),
      stageDrawing=root.optString("stageDrawing",""),
      updatedAt = root.optLong("updatedAt", System.currentTimeMillis()),
    )
  }

  fun componentToJson(component: ReusableComponent): String {
    val root = JSONObject()
    root.put("id", component.id)
    root.put("name", component.name)
    root.put("category", component.category.name)
    root.put("obj", objectToJson(component.obj))
    root.put(
      "attachedRules",
      JSONArray().apply { component.attachedRules.forEach { put(ruleToJson(it)) } },
    )
    root.put("createdAt", component.createdAt)
    return root.toString()
  }

  fun componentFromJson(jsonStr: String): ReusableComponent {
    val root = JSONObject(jsonStr)
    val cat =
      runCatching { ProjectLens.valueOf(root.optString("category", ProjectLens.APPLICATION.name)) }
        .getOrDefault(ProjectLens.APPLICATION)
    val rules = mutableListOf<WorkshopRule>()
    val arr = root.optJSONArray("attachedRules") ?: JSONArray()
    for (i in 0 until arr.length()) rules += jsonToRule(arr.getJSONObject(i))
    return ReusableComponent(
      id = root.optString("id", newId("cmp")),
      name = root.optString("name", "Component"),
      category = cat,
      obj = jsonToObject(root.getJSONObject("obj")),
      attachedRules = rules,
      createdAt = root.optLong("createdAt", System.currentTimeMillis()),
    )
  }

  fun objectToJson(obj: WorkshopObject): JSONObject {
    val j = JSONObject()
    j.put("id", obj.id)
    j.put("name", obj.name)
    j.put("kind", obj.kind.name)
    obj.parentId?.let { j.put("parentId", it) }
    j.put("x", obj.x.toDouble())
    j.put("y", obj.y.toDouble())
    j.put("widthFraction", obj.widthFraction.toDouble())
    j.put("heightDp", obj.heightDp.toDouble())
    if(obj.rotationDegrees!=0f) j.put("rotationDegrees",obj.rotationDegrees.toDouble())
    if(obj.fillHeight) j.put("fillHeight",true)
    val props = JSONObject()
    obj.properties.forEach { (k, v) ->
      val pv = JSONObject()
      when (v) {
        is PropertyValue.TextVal -> pv.put("t", "text").put("v", v.value)
        is PropertyValue.NumberVal -> pv.put("t", "num").put("v", v.value)
        is PropertyValue.BoolVal -> pv.put("t", "bool").put("v", v.value)
        is PropertyValue.ColorVal -> pv.put("t", "color").put("v", v.hexName)
      }
      props.put(k, pv)
    }
    j.put("properties", props)
    return j
  }

  private fun jsonToObject(j: JSONObject): WorkshopObject {
    val kind =
      runCatching { ObjectKind.valueOf(j.optString("kind", ObjectKind.LABEL.name)) }
        .getOrDefault(ObjectKind.LABEL)
    val propsObj = j.optJSONObject("properties") ?: JSONObject()
    val props = mutableMapOf<String, PropertyValue>()
    val keys = propsObj.keys()
    while (keys.hasNext()) {
      val k = keys.next()
      val pv = propsObj.optJSONObject(k) ?: continue
      props[k] =
        when (pv.optString("t", "text")) {
          "num" -> PropertyValue.NumberVal(pv.optDouble("v", 0.0))
          "bool" -> PropertyValue.BoolVal(pv.optBoolean("v", false))
          "color" -> PropertyValue.ColorVal(pv.optString("v", "violet"))
          else -> PropertyValue.TextVal(pv.optString("v", ""))
        }
    }
    return WorkshopObject(
      id = j.optString("id", newId("obj")),
      name = j.optString("name", kind.displayName),
      kind = kind,
      x = j.optDouble("x", 0.06).toFloat(),
      y = j.optDouble("y", 0.08).toFloat(),
      widthFraction = j.optDouble("widthFraction", kind.defaultWidthFraction.toDouble()).toFloat(),
      heightDp = j.optDouble("heightDp", kind.defaultHeightDp.toDouble()).toFloat(),
      rotationDegrees=j.optDouble("rotationDegrees",0.0).toFloat(),
      fillHeight=j.optBoolean("fillHeight",false),
      properties = props,
      parentId = j.optString("parentId", "").ifBlank { null },
    )
  }

  private fun tableToJson(t: DataTypeSchema): JSONObject {
    val j = JSONObject()
    j.put("id", t.id)
    j.put("name", t.name)
    j.put(
      "fields",
      JSONArray().apply {
        t.fields.forEach { f ->
          put(
            JSONObject()
              .put("id", f.id)
              .put("name", f.name)
              .put("type", f.type.name)
              .put("targetTableId", f.targetTableId ?: JSONObject.NULL)
          )
        }
      },
    )
    return j
  }

  private fun jsonToTable(j: JSONObject): DataTypeSchema {
    val fields = mutableListOf<DataField>()
    val arr = j.optJSONArray("fields") ?: JSONArray()
    for (i in 0 until arr.length()) {
      val fj = arr.getJSONObject(i)
      val type =
        runCatching { FieldType.valueOf(fj.optString("type", FieldType.TEXT.name)) }
          .getOrDefault(FieldType.TEXT)
      val target =
        if (fj.isNull("targetTableId")) null else fj.optString("targetTableId", "").ifBlank { null }
      fields +=
        DataField(
          id = fj.optString("id", newId("fld")),
          name = fj.optString("name", "Field"),
          type = type,
          targetTableId = target,
        )
    }
    return DataTypeSchema(
      id = j.optString("id", newId("tbl")),
      name = j.optString("name", "Table"),
      fields = fields,
    )
  }

  private fun recordToJson(r: DataRecord): JSONObject {
    val j = JSONObject()
    j.put("id", r.id)
    j.put("tableId", r.tableId)
    j.put("createdAt", r.createdAt)
    j.put("values", JSONObject(r.values))
    return j
  }

  private fun jsonToRecord(j: JSONObject): DataRecord {
    val valsObj = j.optJSONObject("values") ?: JSONObject()
    val vals = mutableMapOf<String, String>()
    val keys = valsObj.keys()
    while (keys.hasNext()) {
      val k = keys.next()
      vals[k] = valsObj.optString(k, "")
    }
    return DataRecord(
      id = j.optString("id", newId("rec")),
      tableId = j.optString("tableId", ""),
      values = vals,
      createdAt = j.optLong("createdAt", System.currentTimeMillis()),
    )
  }

  private fun relationshipToJson(rel: DataRelationship): JSONObject =
    JSONObject()
      .put("id", rel.id)
      .put("name", rel.name)
      .put("kind", rel.kind.name)
      .put("sourceId", rel.sourceId)
      .put("sourceDetail", rel.sourceDetail)
      .put("targetId", rel.targetId)
      .put("targetDetail", rel.targetDetail)

  private fun jsonToRelationship(j: JSONObject): DataRelationship =
    DataRelationship(
      id = j.optString("id", newId("rel")),
      name = j.optString("name", "Connection"),
      kind =
        runCatching {
            RelationshipKind.valueOf(j.optString("kind", RelationshipKind.PROPERTY_BINDING.name))
          }
          .getOrDefault(RelationshipKind.PROPERTY_BINDING),
      sourceId = j.optString("sourceId", ""),
      sourceDetail = j.optString("sourceDetail", ""),
      targetId = j.optString("targetId", ""),
      targetDetail = j.optString("targetDetail", ""),
    )

  private fun ruleToJson(r: WorkshopRule): JSONObject {
    val j = JSONObject()
    j.put("id", r.id)
    j.put("trigger", r.trigger.name)
    j.put("sourceObjectId", r.sourceObjectId)
    j.put("secondaryObjectId", r.secondaryObjectId)
    j.put("enabled", r.enabled)
    if(r.behaviorName.isNotBlank()) j.put("behaviorName",r.behaviorName)
    if(r.behaviorInputType!="Any") j.put("behaviorInputType",r.behaviorInputType)
    r.condition?.let { c ->
      j.put(
        "condition",
        JSONObject()
          .put("leftExpr", c.leftExpr)
          .put("op", c.op.name)
          .put("rightExpr", c.rightExpr),
      )
    }
    j.put("actions", JSONArray().apply { r.actions.forEach { put(actionToJson(it)) } })
    return j
  }

  private fun jsonToRule(j: JSONObject): WorkshopRule {
    val trig =
      runCatching { EventTrigger.valueOf(j.optString("trigger", EventTrigger.ON_TAP.name)) }
        .getOrDefault(EventTrigger.ON_TAP)
    val condObj = j.optJSONObject("condition")
    val cond =
      if (condObj != null) {
        RuleCondition(
          leftExpr = condObj.optString("leftExpr", ""),
          op =
            runCatching { ConditionOp.valueOf(condObj.optString("op", ConditionOp.EQUALS.name)) }
              .getOrDefault(ConditionOp.EQUALS),
          rightExpr = condObj.optString("rightExpr", ""),
        )
      } else null
    val actions = mutableListOf<ActionStep>()
    val arr = j.optJSONArray("actions") ?: JSONArray()
    for (i in 0 until arr.length()) actions += jsonToAction(arr.getJSONObject(i))
    return WorkshopRule(
      id = j.optString("id", newId("rul")),
      trigger = trig,
      sourceObjectId = j.optString("sourceObjectId", ""),
      secondaryObjectId = j.optString("secondaryObjectId", ""),
      condition = cond,
      actions = actions,
      enabled = j.optBoolean("enabled", true),
      behaviorName=j.optString("behaviorName",""),
      behaviorInputType=j.optString("behaviorInputType","Any"),
    )
  }

  private fun actionToJson(a: ActionStep): JSONObject {
    val j = JSONObject()
    j.put("id", a.id)
    j.put("type", a.type.name)
    j.put("targetId", a.targetId)
    j.put("propertyKey", a.propertyKey)
    j.put("expression", a.expression)
    j.put("secondaryExpr", a.secondaryExpr)
    j.put("fieldMappings", JSONObject(a.fieldMappings))
    j.put("repeatCountExpr", a.repeatCountExpr)
    j.put("nestedSteps", JSONArray().apply { a.nestedSteps.forEach { put(actionToJson(it)) } })
    if(a.elseSteps.isNotEmpty()) j.put("elseSteps",JSONArray().apply{a.elseSteps.forEach{put(actionToJson(it))}})
    return j
  }

  private fun jsonToAction(j: JSONObject, depth: Int = 0): ActionStep {
    require(depth <= 16) { "Action nesting exceeds 16 levels" }
    val type =
      runCatching { ActionType.valueOf(j.optString("type", ActionType.SHOW_MESSAGE.name)) }
        .getOrDefault(ActionType.SHOW_MESSAGE)
    val fmObj = j.optJSONObject("fieldMappings") ?: JSONObject()
    val fm = mutableMapOf<String, String>()
    val keys = fmObj.keys()
    while (keys.hasNext()) {
      val k = keys.next()
      fm[k] = fmObj.optString(k, "")
    }
    val nested = mutableListOf<ActionStep>()
    val arr = j.optJSONArray("nestedSteps") ?: JSONArray()
    for (i in 0 until arr.length()) nested += jsonToAction(arr.getJSONObject(i), depth + 1)
    val otherwise=j.optJSONArray("elseSteps") ?: JSONArray()
    return ActionStep(
      id = j.optString("id", newId("act")),
      type = type,
      targetId = j.optString("targetId", ""),
      propertyKey = j.optString("propertyKey", ""),
      expression = j.optString("expression", ""),
      secondaryExpr = j.optString("secondaryExpr", ""),
      fieldMappings = fm,
      repeatCountExpr = j.optString("repeatCountExpr", "3"),
      nestedSteps = nested,
      elseSteps=List(otherwise.length()){jsonToAction(otherwise.getJSONObject(it),depth+1)},
    )
  }

  /**
   * Generates a readable, deterministic blueprint listing all five core concepts
   * for Stage 04 (Extend & Inspect).
   */
  fun toReadableBlueprint(project: WorkshopProject): String {
    val sb = StringBuilder()
    sb.appendLine("// WORKSHOP BLUEPRINT — ${project.name} (${project.lens.label})")
    sb.appendLine("// Objects: ${project.objects.size} | Types: ${project.tables.size} | Rules: ${project.rules.size}")
    sb.appendLine()

    sb.appendLine("OBJECTS & PROPERTIES:")
    if (project.objects.isEmpty()) sb.appendLine("  (none)")
    project.objects.forEach { obj ->
      val props = obj.properties.entries.joinToString(", ") { "${it.key}=${it.value.asString()}" }
      sb.appendLine("  object \"${obj.name}\" : ${obj.kind.displayName} { $props }")
    }
    sb.appendLine()

    sb.appendLine("DATA TYPES:")
    if (project.tables.isEmpty()) sb.appendLine("  (none)")
    project.tables.forEach { tbl ->
      val fields =
        tbl.fields.joinToString(", ") { f ->
          if (f.type == FieldType.REFERENCE && f.targetTableId != null) {
            val targetName = project.tables.firstOrNull { it.id == f.targetTableId }?.name ?: f.targetTableId
            "${f.name}: Link->$targetName"
          } else "${f.name}: ${f.type.label}"
        }
      sb.appendLine("  type ${tbl.name} ($fields) [${project.records.count { it.tableId == tbl.id }} records]")
    }
    sb.appendLine()

    sb.appendLine("RELATIONSHIPS:")
    if (project.relationships.isEmpty()) sb.appendLine("  (none)")
    project.relationships.forEach { rel ->
      sb.appendLine("  ${rel.kind.label}: ${rel.sourceDetail} -> ${rel.targetDetail}")
    }
    sb.appendLine()

    sb.appendLine("VARIABLES:")
    if (project.variables.isEmpty()) sb.appendLine("  (none)")
    project.variables.forEach { v -> sb.appendLine("  var ${v.name} = ${v.initialValue}") }
    sb.appendLine()

    sb.appendLine("EVENTS & ACTIONS:")
    if (project.rules.isEmpty()) sb.appendLine("  (none)")
    project.rules.forEach { rule ->
      val srcName = project.objects.firstOrNull { it.id == rule.sourceObjectId }?.name ?: if(rule.sourceObjectId==DrawingOperations.STAGE) "Screen" else "Project"
      val secName = project.objects.firstOrNull { it.id == rule.secondaryObjectId }?.name
      val triggerLine =
        when (rule.trigger) {
          EventTrigger.ON_BEHAVIOR_CALL -> "Behavior ${rule.behaviorName.ifBlank { rule.id }} (behaviorInput: ${rule.behaviorInputType}, behaviorTarget)"
          EventTrigger.ON_CUSTOM_EVENT -> "When custom event \"${rule.behaviorName.ifBlank { "event" }}\" fires"
          EventTrigger.ON_SCREEN_LOAD -> "When project starts"
          EventTrigger.ON_TICK -> "Every frame (tick)"
          EventTrigger.ON_COLLISION -> "When $srcName touches ${secName ?: "?"}"
          else -> "When $srcName ${rule.trigger.phrase}"
        }
      sb.appendLine("  $triggerLine")
      rule.condition?.let { c ->
        sb.appendLine("    If ${c.leftExpr} ${c.op.label} ${c.rightExpr}")
      }
      rule.actions.forEach { act ->
        sb.appendLine("    -> ${describeAction(act, project)}")
      }
    }
    return sb.toString()
  }

  fun describeAction(act: ActionStep, project: WorkshopProject): String {
    val targetObj = when(act.targetId) { DrawingOperations.STAGE -> "whole screen"; "@behaviorTarget" -> "behavior target"; AuthoringOperations.SELECTED -> "selected object"; AuthoringOperations.LAST_CREATED -> "last created object"; else -> project.objects.firstOrNull { it.id == act.targetId }?.name ?: act.targetId }
    val targetTbl = project.tables.firstOrNull { it.id == act.targetId }?.name ?: act.targetId
    return when (act.type) {
      ActionType.CALL_BEHAVIOR -> "Call ${project.rules.firstOrNull { it.id==act.targetId }?.behaviorName ?: act.targetId} (${act.expression}) on ${act.secondaryExpr}"
      ActionType.UPDATE_RECORD -> "Update $targetTbl record ${act.expression}.${act.propertyKey} = ${act.secondaryExpr}"
      ActionType.DELETE_RECORD -> "Delete $targetTbl record ${act.expression}"
      ActionType.FOR_EACH_RECORD -> "For each $targetTbl record (${act.nestedSteps.size} steps)"
      ActionType.CREATE_RECORD -> {
        val maps = act.fieldMappings.entries.joinToString(", ") { "${it.key} = ${it.value}" }
        "Create $targetTbl record ($maps)"
      }
      ActionType.SET_PROPERTY -> "Set $targetObj.${act.propertyKey} = ${act.expression}"
      ActionType.INCREMENT_PROPERTY -> "Add ${act.expression} to $targetObj.${act.propertyKey}"
      ActionType.SET_VARIABLE -> "Set var ${act.targetId} = ${act.expression}"
      ActionType.SET_LOCAL_VALUE -> "Set local ${act.targetId} = ${act.expression}"
      ActionType.SET_SESSION_VALUE -> "Set session ${act.targetId} = ${act.expression}"
      ActionType.SHOW_MESSAGE -> "Display ${act.expression}"
      ActionType.MOVE_OBJECT -> "Move $targetObj by (${act.expression}, ${act.secondaryExpr})"
      ActionType.CLEAR_INPUT -> "Clear $targetObj"
      ActionType.PLAY_TONE -> "Play chime (${act.expression} Hz)"
      ActionType.CREATE_OBJECT -> "Create ${ObjectKind.entries.firstOrNull{it.name==act.propertyKey}?.displayName ?: act.propertyKey} in $targetObj"
      ActionType.SELECT_OBJECT -> "Select $targetObj"
      ActionType.OPEN_INSPECTOR -> "Inspect $targetObj"
      ActionType.SAVE_DEFINITION -> "Save authored objects"
      ActionType.UNDO_AUTHORING -> "Undo authoring edit"
      ActionType.DELETE_OBJECT -> "Delete $targetObj"
      ActionType.BEGIN_PATH, ActionType.APPEND_POINT -> "${act.type.label} on $targetObj at (${act.expression}, ${act.secondaryExpr})"
      ActionType.END_PATH, ActionType.CLEAR_DRAWING, ActionType.UNDO_DRAWING, ActionType.REDO_DRAWING, ActionType.CANCEL_PATH, ActionType.SAVE_DRAWING -> "${act.type.label} on $targetObj"
      ActionType.ADD_LAYER -> "Add layer \"${act.expression}\" on $targetObj"
      ActionType.SELECT_LAYER -> "Select layer \"${act.expression}\" on $targetObj"
      ActionType.SET_LAYER_VISIBLE -> "Set layer \"${act.expression}\" visible=${act.secondaryExpr} on $targetObj"
      ActionType.DELETE_LAYER -> "Delete layer \"${act.expression}\" on $targetObj"
      ActionType.SET_BRUSH -> "Set brush on $targetObj (color=${act.expression}, width=${act.secondaryExpr})"
      ActionType.MEDIA_LOAD -> "Load media ${act.expression} in $targetObj"
      ActionType.MEDIA_PLAY -> "Play $targetObj"
      ActionType.MEDIA_PAUSE -> "Pause $targetObj"
      ActionType.MEDIA_STOP -> "Stop $targetObj"
      ActionType.MEDIA_SEEK -> "Seek $targetObj to ${act.expression} ms"
      ActionType.MEDIA_SET_VOLUME -> "Set $targetObj volume to ${act.expression}"
      ActionType.MEDIA_NEXT -> "Next track on $targetObj"
      ActionType.MEDIA_PREV -> "Previous track on $targetObj"
      ActionType.MEDIA_ADD_TRACK -> "Add track ${act.secondaryExpr} (${act.expression}) to $targetObj"
      ActionType.HTTP_REQUEST -> "HTTP ${act.propertyKey.ifBlank { "GET" }} ${act.expression.ifBlank { targetObj }}"
      ActionType.PARSE_JSON -> "Parse JSON ${act.secondaryExpr} -> var ${act.targetId}"
      ActionType.PICK_FILE -> "Pick file (${act.expression.ifBlank { "*/*" }}) into $targetObj"
      ActionType.EXPORT_FILE -> "Export ${act.secondaryExpr.ifBlank { "file" }}"
      ActionType.SAVE_KEY_VALUE -> "Save key ${act.targetId} = ${act.expression}"
      ActionType.LOAD_KEY_VALUE -> "Load key ${act.targetId} -> ${act.expression}"
      ActionType.PLAY_ANIMATION -> "Play animation on $targetObj"
      ActionType.STOP_ANIMATION -> "Stop animation on $targetObj"
      ActionType.SET_VELOCITY -> "Set $targetObj velocity (${act.expression}, ${act.secondaryExpr})"
      ActionType.START_TIMER -> "Start timer $targetObj"
      ActionType.STOP_TIMER -> "Stop timer $targetObj"
      ActionType.RESET_TIMER -> "Reset timer $targetObj"
      ActionType.EMIT_EVENT -> "Emit event \"${act.expression}\" (${act.secondaryExpr})"
      ActionType.IF_ELSE -> "If ${act.expression} ${act.propertyKey} ${act.secondaryExpr} → ${act.nestedSteps.size} steps; otherwise → ${act.elseSteps.size} steps"
      ActionType.REPEAT -> "Repeat ${act.repeatCountExpr} times (${act.nestedSteps.size} steps)"
    }
  }

  /**
   * Generates a self-contained, zero-dependency offline HTML5 runtime so users can export
   * and distribute their creation independently of Workshop.
   */
  fun toStandaloneHtml(project: WorkshopProject): String {
    val json = toJson(project).replace("</", "<\\/")
    val escapedTitle = project.name.replace("<", "&lt;").replace(">", "&gt;")
    return """
<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="utf-8"/>
<meta name="viewport" content="width=device-width,initial-scale=1"/>
<title>$escapedTitle — Built with Workshop</title>
<style>
  :root { color-scheme: dark; --bg:#0b0a10; --card:#171422; --accent:#b784ff; --text:#f6f4fa; --muted:#9e98b3; }
  body { margin:0; font-family:system-ui,-apple-system,sans-serif; background:var(--bg); color:var(--text); }
  header { padding:14px 18px; border-bottom:1px solid #2b2540; display:flex; justify-content:space-between; align-items:center; }
  #stage { position:relative; width:100%; max-width:540px; height:78vh; margin:16px auto; background:var(--card); border:1px solid #2e2842; border-radius:20px; overflow:hidden; }
  .obj { position:absolute; box-sizing:border-box; border-radius:12px; padding:8px 12px; font-size:14px; }
  button.obj { background:var(--accent); color:#120d1d; font-weight:700; border:none; cursor:pointer; }
  input.obj { background:#231e33; color:var(--text); border:1px solid #3c3459; }
  #toast { position:fixed; bottom:20px; left:50%; transform:translateX(-50%); background:#27203d; border:1px solid var(--accent); padding:10px 16px; border-radius:999px; display:none; }
</style>
</head>
<body>
<header><strong>$escapedTitle</strong><span style="color:var(--muted);font-size:12px">Offline Workshop Export</span></header>
<div id="stage"></div>
<div id="toast"></div>
<script>
const PROJECT = $json;
let state = { objects: structuredClone(PROJECT.objects), records: structuredClone(PROJECT.records), vars: {} };
(PROJECT.variables || []).forEach(v => state.vars[v.name] = v.initialValue);
function prop(o, k, d='') { return o.properties && o.properties[k] ? o.properties[k].v : d; }
function setProp(o, k, v) { if(!o.properties) o.properties={}; const t = typeof v==='number'?'num':typeof v==='boolean'?'bool':'text'; o.properties[k]={t, v}; }
function showMsg(t) { const el=document.getElementById('toast'); el.textContent=t; el.style.display='block'; setTimeout(()=>el.style.display='none', 2400); }
function evalExpr(raw) {
  if (!raw) return '';
  let s = String(raw).trim();
  if (s.startsWith('=')) s = s.slice(1).trim();
  if ((s.startsWith('"') && s.endsWith('"')) || (s.startsWith("'") && s.endsWith("'"))) return s.slice(1,-1);
  if (/^current\s*date$/i.test(s) || /^currentDate\(\)$/i.test(s)) return new Date().toISOString().slice(0,10);
  if (s.includes('.')) {
    const [oName, pName] = s.split('.');
    const obj = state.objects.find(o => o.name.toLowerCase()===oName.trim().toLowerCase() || o.id===oName.trim());
    if (obj) return prop(obj, pName.trim(), '');
  }
  const countMatch = s.match(/^count\(([^)]+)\)$/i);
  if (countMatch) {
    const tbl = (PROJECT.tables||[]).find(t => t.name.toLowerCase()===countMatch[1].trim().toLowerCase());
    return tbl ? state.records.filter(r => r.tableId===tbl.id).length : 0;
  }
  return state.vars[s] ?? s;
}
function runTrigger(trigger, srcId) {
  (PROJECT.rules||[]).filter(r => r.enabled && r.trigger===trigger && (!srcId || r.sourceObjectId===srcId)).forEach(rule => {
    (rule.actions||[]).forEach(act => {
      if (act.type==='CREATE_RECORD') {
        const vals = {};
        Object.entries(act.fieldMappings||{}).forEach(([k,v]) => vals[k]=String(evalExpr(v)));
        state.records.unshift({ id:'rec_'+Date.now(), tableId:act.targetId, values:vals });
      } else if (act.type==='SHOW_MESSAGE') {
        showMsg(evalExpr(act.expression));
      } else if (act.type==='INCREMENT_PROPERTY') {
        const o = state.objects.find(x => x.id===act.targetId);
        if (o) setProp(o, act.propertyKey, Number(prop(o, act.propertyKey, 0)) + Number(evalExpr(act.expression)||1));
      } else if (act.type==='CLEAR_INPUT') {
        const o = state.objects.find(x => x.id===act.targetId);
        if (o) setProp(o, 'value', '');
      }
    });
  });
  render();
}
function escapeText(value) { return String(value).replace(/&/g,'&amp;').replace(/</g,'&lt;').replace(/>/g,'&gt;').replace(/\x22/g,'&quot;'); }
function render() {
  const stage = document.getElementById('stage');
  stage.innerHTML = '';
  state.objects.forEach(o => {
    let el;
    if (o.kind==='BUTTON') {
      el = document.createElement('button');
      el.textContent = prop(o, 'text', o.name);
      el.onclick = () => runTrigger('ON_TAP', o.id);
    } else if (o.kind==='TEXT_INPUT') {
      el = document.createElement('input');
      el.placeholder = prop(o, 'placeholder', o.name);
      el.value = prop(o, 'value', '');
      el.oninput = e => setProp(o, 'value', e.target.value);
    } else if (o.kind==='RECORD_LIST') {
      el = document.createElement('div');
      el.style.background = '#1e1a2d'; el.style.border = '1px solid #352e52'; el.style.overflow = 'auto';
      const tid = prop(o, 'tableId', '');
      const rows = state.records.filter(r => !tid || r.tableId===tid);
      el.innerHTML = '<div style="font-weight:700;margin-bottom:6px">' + escapeText(prop(o,'title',o.name)) + ' (' + rows.length + ')</div>' +
        rows.map(r => '<div style="padding:4px 0;border-top:1px solid #2c2642;font-size:12px">' + Object.entries(r.values).map(([k,v])=>escapeText(k)+': '+escapeText(v)).join(' · ') + '</div>').join('');
    } else {
      el = document.createElement('div');
      const formula = prop(o, 'formula', '');
      el.textContent = formula ? (prop(o,'label','') ? prop(o,'label','') + ': ' + evalExpr(formula) : evalExpr(formula)) : prop(o, 'text', prop(o, 'label', o.name) + (o.kind==='SCOREBOARD' ? ': ' + prop(o,'value',0) : ''));
      if (o.kind==='SPRITE') { el.style.background='#4ade80'; el.style.borderRadius='999px'; el.onclick=()=>runTrigger('ON_TAP', o.id); }
    }
    el.className = 'obj';
    el.style.left = (o.x * 100) + '%';
    el.style.top = (o.y * 100) + '%';
    el.style.width = (o.widthFraction * 100) + '%';
    el.style.minHeight = o.heightDp + 'px';
    if(o.rotationDegrees) el.style.transform = "rotate("+o.rotationDegrees+"deg)";
    if(o.fillHeight) el.style.height = (100-o.y*100)+"%";
    stage.appendChild(el);
  });
}
runTrigger('ON_SCREEN_LOAD', '');
render();
</script>
</body>
</html>
""".trimIndent()
  }
}
