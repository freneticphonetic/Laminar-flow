package com.example.engine

import java.util.UUID

enum class ProjectLens(val label: String, val subtitle: String) {
  APPLICATION("Applications", "Custom utilities and interfaces"),
  DATABASE("Databases", "Organize and connect information"),
  GAME("Games", "Interactive worlds and mechanics"),
  DOCUMENT("Documents", "Living, interactive publications"),
}

enum class ObjectKind(
  val displayName: String,
  val category: ProjectLens,
  val defaultWidthFraction: Float,
  val defaultHeightDp: Float,
) {
  BUTTON("Button", ProjectLens.APPLICATION, 0.44f, 48f),
  TEXT_INPUT("Text Field", ProjectLens.APPLICATION, 0.88f, 58f),
  LABEL("Label", ProjectLens.APPLICATION, 0.88f, 44f),
  TOGGLE("Toggle", ProjectLens.APPLICATION, 0.88f, 52f),
  SLIDER("Slider", ProjectLens.APPLICATION, 0.88f, 68f),
  RECORD_LIST("Record List", ProjectLens.DATABASE, 0.88f, 180f),
  SPRITE("Sprite", ProjectLens.GAME, 0.16f, 56f),
  SCOREBOARD("Scoreboard", ProjectLens.GAME, 0.44f, 52f),
  OBSTACLE("Wall / Block", ProjectLens.GAME, 0.24f, 44f),
  HEADING("Heading", ProjectLens.DOCUMENT, 0.88f, 48f),
  PARAGRAPH("Paragraph", ProjectLens.DOCUMENT, 0.88f, 88f),
  FORMULA_BLOCK("Formula", ProjectLens.DOCUMENT, 0.88f, 64f),
  MULTILINE_INPUT("Text Area", ProjectLens.APPLICATION, 0.88f, 112f),
  CHECKBOX("Checkbox", ProjectLens.APPLICATION, 0.88f, 52f),
  CHOICE("Choice List", ProjectLens.APPLICATION, 0.88f, 62f),
  PROGRESS("Progress Bar", ProjectLens.APPLICATION, 0.88f, 54f),
  PANEL("Panel", ProjectLens.APPLICATION, 0.88f, 104f),
  DIVIDER("Divider", ProjectLens.DOCUMENT, 0.88f, 36f),
  AUTHORING_CANVAS("Editable Canvas", ProjectLens.APPLICATION, 0.88f, 232f),
  OBJECT_INSPECTOR("Object Inspector", ProjectLens.APPLICATION, 0.88f, 70f),
  DRAWING_SURFACE("Drawing Surface", ProjectLens.APPLICATION, 0.88f, 260f),
  MEDIA_PLAYER("Media Player", ProjectLens.APPLICATION, 0.88f, 176f),
  IMAGE("Image / Graphic", ProjectLens.APPLICATION, 0.44f, 140f),
  HTTP_CLIENT("HTTP Request", ProjectLens.APPLICATION, 0.88f, 108f),
  FILE_STORE("File / Storage", ProjectLens.APPLICATION, 0.88f, 104f),
  TIMER("Timer", ProjectLens.GAME, 0.44f, 68f),
  TOUCH_PAD("Touch Controls", ProjectLens.GAME, 0.56f, 136f),
}

sealed class PropertyValue {
  data class TextVal(val value: String) : PropertyValue()

  data class NumberVal(val value: Double) : PropertyValue()

  data class BoolVal(val value: Boolean) : PropertyValue()

  data class ColorVal(val hexName: String) : PropertyValue()

  fun asString(): String =
    when (this) {
      is TextVal -> value
      is NumberVal ->
        if (!value.isFinite()) "0" else java.math.BigDecimal.valueOf(value).stripTrailingZeros().toPlainString()
      is BoolVal -> value.toString()
      is ColorVal -> hexName
    }

  fun asDouble(default: Double = 0.0): Double =
    when (this) {
      is NumberVal -> value
      is TextVal -> value.toDoubleOrNull() ?: default
      is BoolVal -> if (value) 1.0 else 0.0
      is ColorVal -> default
    }

  fun asBoolean(): Boolean =
    when (this) {
      is BoolVal -> value
      is NumberVal -> value != 0.0
      is TextVal -> value.equals("true", ignoreCase = true) || value == "1"
      is ColorVal -> false
    }
}

data class WorkshopObject(
  val id: String = newId("obj"),
  val name: String,
  val kind: ObjectKind,
  val x: Float = 0.06f,
  val y: Float = 0.08f,
  val widthFraction: Float = kind.defaultWidthFraction,
  val heightDp: Float = kind.defaultHeightDp,
  val properties: Map<String, PropertyValue> = defaultPropertiesFor(kind, name),
  val parentId: String? = null,
  val rotationDegrees: Float = 0f,
  val fillHeight: Boolean = false,
)

fun defaultPropertiesFor(kind: ObjectKind, name: String): Map<String, PropertyValue> =
  when (kind) {
    ObjectKind.BUTTON ->
      mapOf(
        "text" to PropertyValue.TextVal(name),
        "color" to PropertyValue.ColorVal("violet"),
      )
    ObjectKind.TEXT_INPUT, ObjectKind.MULTILINE_INPUT ->
      mapOf(
        "label" to PropertyValue.TextVal(name),
        "placeholder" to PropertyValue.TextVal("Enter $name..."),
        "value" to PropertyValue.TextVal(""),
        "color" to PropertyValue.ColorVal("slate"),
      )
    ObjectKind.LABEL ->
      mapOf(
        "text" to PropertyValue.TextVal(name),
        "formula" to PropertyValue.TextVal(""),
        "color" to PropertyValue.ColorVal("slate"),
      )
    ObjectKind.TOGGLE, ObjectKind.CHECKBOX ->
      mapOf(
        "label" to PropertyValue.TextVal(name),
        "value" to PropertyValue.BoolVal(false),
        "color" to PropertyValue.ColorVal("violet"),
      )
    ObjectKind.SLIDER ->
      mapOf(
        "label" to PropertyValue.TextVal(name),
        "value" to PropertyValue.NumberVal(5.0),
        "min" to PropertyValue.NumberVal(0.0),
        "max" to PropertyValue.NumberVal(100.0),
        "color" to PropertyValue.ColorVal("cyan"),
      )
    ObjectKind.RECORD_LIST ->
      mapOf(
        "title" to PropertyValue.TextVal(name),
        "tableId" to PropertyValue.TextVal(""),
        "color" to PropertyValue.ColorVal("cyan"),
      )
    ObjectKind.SPRITE ->
      mapOf(
        "shape" to PropertyValue.TextVal("orb"),
        "color" to PropertyValue.ColorVal("mint"),
        "vx" to PropertyValue.NumberVal(0.0),
        "vy" to PropertyValue.NumberVal(0.0),
        "draggable" to PropertyValue.BoolVal(true),
      )
    ObjectKind.SCOREBOARD ->
      mapOf(
        "label" to PropertyValue.TextVal("Score"),
        "value" to PropertyValue.NumberVal(0.0),
        "color" to PropertyValue.ColorVal("amber"),
      )
    ObjectKind.OBSTACLE ->
      mapOf(
        "shape" to PropertyValue.TextVal("block"),
        "color" to PropertyValue.ColorVal("coral"),
        "vx" to PropertyValue.NumberVal(0.0),
        "vy" to PropertyValue.NumberVal(0.0),
      )
    ObjectKind.HEADING ->
      mapOf(
        "text" to PropertyValue.TextVal(name),
        "color" to PropertyValue.ColorVal("violet"),
      )
    ObjectKind.PARAGRAPH ->
      mapOf(
        "text" to PropertyValue.TextVal("Tap to edit this living document section."),
        "color" to PropertyValue.ColorVal("slate"),
      )
    ObjectKind.CHOICE -> mapOf(
      "label" to PropertyValue.TextVal(name), "choices" to PropertyValue.TextVal("Option 1, Option 2, Option 3"),
      "value" to PropertyValue.TextVal("Option 1"), "color" to PropertyValue.ColorVal("violet"))
    ObjectKind.PROGRESS -> mapOf(
      "label" to PropertyValue.TextVal(name), "value" to PropertyValue.NumberVal(25.0),
      "max" to PropertyValue.NumberVal(100.0), "color" to PropertyValue.ColorVal("violet"))
    ObjectKind.PANEL -> mapOf("text" to PropertyValue.TextVal(name), "color" to PropertyValue.ColorVal("slate"))
    ObjectKind.AUTHORING_CANVAS -> mapOf("label" to PropertyValue.TextVal(name), "color" to PropertyValue.ColorVal("violet"), "editable" to PropertyValue.BoolVal(true))
    ObjectKind.DRAWING_SURFACE -> mapOf(
      "color" to PropertyValue.ColorVal("white"),
      "brushColor" to PropertyValue.TextVal("violet"),
      "strokeWidth" to PropertyValue.NumberVal(4.0),
      "brushTool" to PropertyValue.TextVal("pen"),
      "brushOpacity" to PropertyValue.NumberVal(1.0),
      "showToolbar" to PropertyValue.BoolVal(true),
    )
    ObjectKind.OBJECT_INSPECTOR -> mapOf("label" to PropertyValue.TextVal(name), "color" to PropertyValue.ColorVal("violet"))
    ObjectKind.DIVIDER -> mapOf("color" to PropertyValue.ColorVal("slate"))
    ObjectKind.MEDIA_PLAYER -> mapOf(
      "title" to PropertyValue.TextVal(name),
      "artist" to PropertyValue.TextVal(""),
      "url" to PropertyValue.TextVal(""),
      "playlist" to PropertyValue.TextVal("[]"),
      "trackIndex" to PropertyValue.NumberVal(0.0),
      "isPlaying" to PropertyValue.BoolVal(false),
      "positionMs" to PropertyValue.NumberVal(0.0),
      "durationMs" to PropertyValue.NumberVal(0.0),
      "volume" to PropertyValue.NumberVal(0.8),
      "loop" to PropertyValue.BoolVal(false),
      "color" to PropertyValue.ColorVal("violet"),
    )
    ObjectKind.IMAGE -> mapOf(
      "label" to PropertyValue.TextVal(name),
      "source" to PropertyValue.TextVal(""),
      "pixelArt" to PropertyValue.TextVal(""),
      "frameIndex" to PropertyValue.NumberVal(0.0),
      "animating" to PropertyValue.BoolVal(false),
      "fps" to PropertyValue.NumberVal(6.0),
      "loop" to PropertyValue.BoolVal(true),
      "opacity" to PropertyValue.NumberVal(1.0),
      "fit" to PropertyValue.TextVal("fit"),
      "color" to PropertyValue.ColorVal("cyan"),
    )
    ObjectKind.HTTP_CLIENT -> mapOf(
      "label" to PropertyValue.TextVal(name),
      "method" to PropertyValue.TextVal("GET"),
      "url" to PropertyValue.TextVal(""),
      "authType" to PropertyValue.TextVal("NONE"),
      "authValue" to PropertyValue.TextVal(""),
      "authHeaderName" to PropertyValue.TextVal("X-API-Key"),
      "headers" to PropertyValue.TextVal(""),
      "params" to PropertyValue.TextVal(""),
      "body" to PropertyValue.TextVal(""),
      "status" to PropertyValue.NumberVal(0.0),
      "response" to PropertyValue.TextVal(""),
      "error" to PropertyValue.TextVal(""),
      "isLoading" to PropertyValue.BoolVal(false),
      "color" to PropertyValue.ColorVal("cyan"),
    )
    ObjectKind.FILE_STORE -> mapOf(
      "label" to PropertyValue.TextVal(name),
      "mimeType" to PropertyValue.TextVal("*/*"),
      "defaultName" to PropertyValue.TextVal("export.txt"),
      "fileName" to PropertyValue.TextVal(""),
      "fileSize" to PropertyValue.NumberVal(0.0),
      "content" to PropertyValue.TextVal(""),
      "color" to PropertyValue.ColorVal("amber"),
    )
    ObjectKind.TIMER -> mapOf(
      "label" to PropertyValue.TextVal(name),
      "intervalMs" to PropertyValue.NumberVal(1000.0),
      "running" to PropertyValue.BoolVal(false),
      "repeat" to PropertyValue.BoolVal(true),
      "ticks" to PropertyValue.NumberVal(0.0),
      "value" to PropertyValue.NumberVal(0.0),
      "color" to PropertyValue.ColorVal("mint"),
    )
    ObjectKind.TOUCH_PAD -> mapOf(
      "label" to PropertyValue.TextVal(name),
      "dx" to PropertyValue.NumberVal(0.0),
      "dy" to PropertyValue.NumberVal(0.0),
      "direction" to PropertyValue.TextVal("idle"),
      "active" to PropertyValue.BoolVal(false),
      "actionLabel" to PropertyValue.TextVal("A"),
      "color" to PropertyValue.ColorVal("mint"),
    )
    ObjectKind.FORMULA_BLOCK ->
      mapOf(
        "label" to PropertyValue.TextVal(name),
        "formula" to PropertyValue.TextVal("=1 + 1"),
        "color" to PropertyValue.ColorVal("mint"),
      )
  }

enum class FieldType(val label: String) {
  TEXT("Text"),
  NUMBER("Number"),
  DATE("Date"),
  BOOLEAN("Yes / No"),
  REFERENCE("Link to Table"),
}

data class DataField(
  val id: String = newId("fld"),
  val name: String,
  val type: FieldType,
  val targetTableId: String? = null,
)

data class DataTypeSchema(
  val id: String = newId("tbl"),
  val name: String,
  val fields: List<DataField> = emptyList(),
)

data class DataRecord(
  val id: String = newId("rec"),
  val tableId: String,
  val values: Map<String, String> = emptyMap(),
  val createdAt: Long = System.currentTimeMillis(),
)

enum class RelationshipKind(val label: String) {
  TABLE_LINK("Table Link"),
  PROPERTY_BINDING("Property Binding"),
}

data class DataRelationship(
  val id: String = newId("rel"),
  val name: String,
  val kind: RelationshipKind,
  val sourceId: String,
  val sourceDetail: String,
  val targetId: String,
  val targetDetail: String,
)

enum class EventTrigger(val phrase: String) {
  ON_TAP("is tapped"),
  ON_VALUE_CHANGE("changes"),
  ON_SCREEN_LOAD("project starts"),
  ON_TICK("every frame (tick)"),
  ON_COLLISION("touches"),
  ON_TOUCH_START("touch begins"),
  ON_TOUCH_MOVE("touch moves"),
  ON_TOUCH_END("touch ends"),
  ON_TOUCH_CANCEL("touch cancelled"),
  ON_GESTURE_TAP("gesture tap (one or more fingers)"),
  ON_GESTURE_TRANSFORM("multi-finger transform"),
  ON_BEHAVIOR_CALL("reusable behavior is called"),
  ON_TIMER_TICK("timer ticks"),
  ON_CUSTOM_EVENT("custom event fires"),
  ON_HTTP_RESPONSE("HTTP response arrives"),
  ON_HTTP_ERROR("HTTP request fails"),
  ON_MEDIA_STATE("media playback changes"),
  ON_FILE_PICKED("file is selected"),
  ;
  val isTouchEvent: Boolean get() = this in setOf(ON_TOUCH_START, ON_TOUCH_MOVE, ON_TOUCH_END, ON_TOUCH_CANCEL, ON_GESTURE_TAP, ON_GESTURE_TRANSFORM)
}

enum class ConditionOp(val symbol: String, val label: String) {
  EQUALS("=", "equals"),
  NOT_EQUALS("!=", "does not equal"),
  GREATER_THAN(">", "is greater than"),
  LESS_THAN("<", "is less than"),
  CONTAINS("contains", "contains"),
  IS_NOT_EMPTY("not empty", "is not empty"),
  IS_TRUE("true", "is true"),
}

data class RuleCondition(
  val leftExpr: String,
  val op: ConditionOp,
  val rightExpr: String = "",
)

enum class ActionType(val label: String) {
  CREATE_RECORD("Create database record"),
  SET_PROPERTY("Set object property"),
  INCREMENT_PROPERTY("Add to property"),
  SET_VARIABLE("Set variable"),
  SHOW_MESSAGE("Display message"),
  MOVE_OBJECT("Move object"),
  CLEAR_INPUT("Clear input field"),
  PLAY_TONE("Play sound chime"),
  REPEAT("Repeat steps"),
  CREATE_OBJECT("Create object in canvas"),
  SELECT_OBJECT("Select object"),
  OPEN_INSPECTOR("Open property inspector"),
  SAVE_DEFINITION("Save authored objects"),
  UNDO_AUTHORING("Undo authoring edit"),
  DELETE_OBJECT("Delete authored object"),
  IF_ELSE("If / Else"),
  BEGIN_PATH("Begin path"),
  APPEND_POINT("Append point"),
  END_PATH("End path"),
  CLEAR_DRAWING("Clear surface"),
  UNDO_DRAWING("Undo last stroke"),
  REDO_DRAWING("Redo last stroke"),
  CANCEL_PATH("Cancel active stroke"),
  SET_SESSION_VALUE("Set session value"),
  SAVE_DRAWING("Save drawing"),
  CALL_BEHAVIOR("Call reusable behavior"),
  SET_LOCAL_VALUE("Set behavior-local value"),
  UPDATE_RECORD("Update record field"),
  DELETE_RECORD("Delete record"),
  FOR_EACH_RECORD("For each record"),
  // Media playback
  MEDIA_LOAD("Load media URL / track"),
  MEDIA_PLAY("Play media"),
  MEDIA_PAUSE("Pause media"),
  MEDIA_STOP("Stop media"),
  MEDIA_SEEK("Seek media position"),
  MEDIA_SET_VOLUME("Set media volume"),
  MEDIA_NEXT("Next playlist track"),
  MEDIA_PREV("Previous playlist track"),
  MEDIA_ADD_TRACK("Add track to playlist"),
  // HTTP / API & JSON
  HTTP_REQUEST("Send HTTP request"),
  PARSE_JSON("Extract value from JSON"),
  // Device storage & files
  PICK_FILE("Pick file from device"),
  EXPORT_FILE("Export text to file"),
  SAVE_KEY_VALUE("Save local key-value"),
  LOAD_KEY_VALUE("Load local key-value"),
  // Drawing layers & brushes
  ADD_LAYER("Add drawing layer"),
  SELECT_LAYER("Select drawing layer"),
  SET_LAYER_VISIBLE("Set layer visibility"),
  DELETE_LAYER("Delete drawing layer"),
  SET_BRUSH("Set brush tool & style"),
  // Game sprites & animation
  PLAY_ANIMATION("Play sprite animation"),
  STOP_ANIMATION("Stop sprite animation"),
  SET_VELOCITY("Set object velocity"),
  // Timers & custom events
  START_TIMER("Start timer"),
  STOP_TIMER("Stop timer"),
  RESET_TIMER("Reset timer"),
  EMIT_EVENT("Emit custom event"),
}

data class ActionStep(
  val id: String = newId("act"),
  val type: ActionType,
  val targetId: String = "",
  val propertyKey: String = "",
  val expression: String = "",
  val secondaryExpr: String = "",
  val fieldMappings: Map<String, String> = emptyMap(),
  val repeatCountExpr: String = "3",
  val nestedSteps: List<ActionStep> = emptyList(),
  val elseSteps: List<ActionStep> = emptyList(),
)

data class WorkshopRule(
  val id: String = newId("rul"),
  val trigger: EventTrigger,
  val sourceObjectId: String = "",
  val secondaryObjectId: String = "",
  val condition: RuleCondition? = null,
  val actions: List<ActionStep> = emptyList(),
  val enabled: Boolean = true,
  val behaviorName: String = "",
  val behaviorInputType: String = "Any",
)

data class WorkshopVariable(
  val id: String = newId("var"),
  val name: String,
  val initialValue: String,
  val valueType: String = "Any",
  val persistent: Boolean = false,
  val storedValue: String? = null,
)

data class WorkshopProject(
  val id: String = newId("prj"),
  val name: String,
  val lens: ProjectLens,
  val description: String = "",
  val objects: List<WorkshopObject> = emptyList(),
  val tables: List<DataTypeSchema> = emptyList(),
  val records: List<DataRecord> = emptyList(),
  val relationships: List<DataRelationship> = emptyList(),
  val rules: List<WorkshopRule> = emptyList(),
  val variables: List<WorkshopVariable> = emptyList(),
  val stageBackground: String = "obsidian",
  val fullScreen: Boolean = false,
  val stageDrawing: String = "",
  val updatedAt: Long = System.currentTimeMillis(),
)

data class ReusableComponent(
  val id: String = newId("cmp"),
  val name: String,
  val category: ProjectLens,
  val obj: WorkshopObject,
  val attachedRules: List<WorkshopRule> = emptyList(),
  val createdAt: Long = System.currentTimeMillis(),
)

fun newId(prefix: String): String = "${prefix}_${UUID.randomUUID().toString().take(8)}"
