package com.example.engine

/** Shared immutable authoring primitives, used by Workshop and project-authored development tools. */
object AuthoringOperations {
  const val LAST_CREATED = "@lastCreated"
  const val SELECTED = "@selected"
  private const val MAX_CHILDREN = 128
  private const val HISTORY_LIMIT = 30

  fun isCanvasChild(objects: List<WorkshopObject>, obj: WorkshopObject): Boolean =
    obj.parentId != null && objects.any { it.id == obj.parentId && it.parentId == null && it.kind == ObjectKind.AUTHORING_CANVAS }

  fun canNest(kind: ObjectKind) = kind != ObjectKind.AUTHORING_CANVAS && kind != ObjectKind.OBJECT_INSPECTOR

  fun create(objects: List<WorkshopObject>, kind: ObjectKind, parentId: String? = null, name: String = ""): WorkshopObject {
    if (parentId != null) {
      require(canNest(kind)) { "This object must be placed on the main stage" }
      require(objects.any { it.id == parentId && it.kind == ObjectKind.AUTHORING_CANVAS && it.parentId == null }) { "Select an editable canvas" }
      require(objects.count { it.parentId == parentId } < MAX_CHILDREN) { "Canvas object limit reached" }
    }
    val siblings = objects.filter { it.parentId == parentId }
    val usedNames = objects.map { it.name }.toSet()
    val base = name.trim().ifBlank { kind.displayName }.take(100)
    var unique = base
    var n = 2
    while (unique in usedNames) unique = "$base ${n++}"
    return WorkshopObject(name = unique, kind = kind, parentId = parentId,
      x = 0.06f, y = (0.06f + (siblings.size % 6) * 0.12f).coerceIn(0.04f, 0.72f))
  }

  fun move(obj: WorkshopObject, dx: Float, dy: Float, snap: Boolean = false): WorkshopObject {
    if (!dx.isFinite() || !dy.isFinite()) return obj
    val x = obj.x + dx; val y = obj.y + dy
    val fx = if (snap) kotlin.math.round(x * 25f) / 25f else x
    val fy = if (snap) kotlin.math.round(y * 25f) / 25f else y
    return obj.copy(x = fx.coerceIn(0f,(1f-obj.widthFraction).coerceAtLeast(0f)), y = fy.coerceIn(0f,0.86f))
  }

  fun update(objects: List<WorkshopObject>, obj: WorkshopObject): List<WorkshopObject> =
    objects.map { if (it.id == obj.id) {
      if(!obj.x.isFinite() || !obj.y.isFinite() || !obj.widthFraction.isFinite() || !obj.heightDp.isFinite() || !obj.rotationDegrees.isFinite()) it
      else obj.copy(parentId=it.parentId,kind=it.kind,widthFraction=obj.widthFraction.coerceIn(.01f,1f),heightDp=obj.heightDp.coerceIn(1f,4000f),
        x=obj.x.coerceIn(0f,(1f-obj.widthFraction.coerceIn(.01f,1f)).coerceAtLeast(0f)),y=obj.y.coerceIn(0f,1f))
    } else it }

  fun delete(objects: List<WorkshopObject>, id: String): List<WorkshopObject> =
    objects.filterNot { it.id == id || it.parentId == id }

  fun children(objects: List<WorkshopObject>) = objects.filter { isCanvasChild(objects,it) }

  // The saved snapshot contains only the editable-canvas children, never transient controls.
  fun mergeChildren(project: WorkshopProject, children: List<WorkshopObject>): WorkshopProject {
    val roots = project.objects.filter { it.parentId == null }
    val rootIds = roots.map { it.id }.toSet()
    val allowedParents = roots.filter { it.kind == ObjectKind.AUTHORING_CANVAS }.map { it.id }.toSet()
    val accepted = children.filter { it.parentId in allowedParents && it.id !in rootIds && canNest(it.kind) }.distinctBy { it.id }
    val removed = project.objects.map { it.id }.toSet() - (roots + accepted).map { it.id }.toSet()
    fun prune(steps: List<ActionStep>): List<ActionStep> = steps.filterNot { it.targetId in removed }.map { it.copy(nestedSteps = prune(it.nestedSteps),elseSteps=prune(it.elseSteps)) }
    return project.copy(objects = roots + accepted,
      rules = project.rules.filterNot { it.sourceObjectId in removed || it.secondaryObjectId in removed }.map { it.copy(actions=prune(it.actions)) },
      relationships = project.relationships.filterNot { it.sourceId in removed || it.targetId in removed })
  }

  fun resolve(state: RuntimeState, target: String): String? = when(target) {
    "@behaviorTarget" -> state.callFrame["behaviorTarget"]
    SELECTED -> state.authoring.selectedId
    LAST_CREATED -> state.authoring.lastCreatedId
    else -> target
  }

  fun mutate(state: RuntimeState, next: List<WorkshopObject>): RuntimeState {
    if (next == state.objects) return state
    val history = (state.authoring.history + listOf(children(state.objects))).takeLast(HISTORY_LIMIT)
    val available = next.map { it.id }.toSet()
    return state.copy(objects=next, authoring=state.authoring.copy(history=history,
      selectedId=state.authoring.selectedId?.takeIf{it in available},
      inspectId=state.authoring.inspectId?.takeIf{it in available},
      lastCreatedId=state.authoring.lastCreatedId?.takeIf{it in available}))
  }

  fun select(state: RuntimeState, target: String): RuntimeState {
    val id=resolve(state,target)
    return if(state.objects.any { it.id==id && isCanvasChild(state.objects,it) }) state.copy(authoring=state.authoring.copy(selectedId=id)) else state
  }

  fun inspect(state: RuntimeState, target: String): RuntimeState {
    val selected=select(state,target)
    val id=resolve(state,target)
    return if(selected.authoring.selectedId==id && id!=null) selected.copy(authoring=selected.authoring.copy(inspectId=id)) else state
  }

  fun applyInspector(state: RuntimeState, obj: WorkshopObject): RuntimeState {
    if (!state.objects.any { it.id==obj.id && isCanvasChild(state.objects,it) }) return state
    val updated=mutate(state,update(state.objects,obj))
    return updated.copy(authoring=updated.authoring.copy(inspectId=null))
  }

  fun undo(state: RuntimeState): RuntimeState {
    val previous=state.authoring.history.lastOrNull() ?: return state
    val roots=state.objects.filter { it.parentId==null }
    val ids=previous.map { it.id }.toSet()
    return state.copy(objects=roots+previous,authoring=state.authoring.copy(history=state.authoring.history.dropLast(1),
      selectedId=state.authoring.selectedId?.takeIf{it in ids},inspectId=null,lastCreatedId=state.authoring.lastCreatedId?.takeIf{it in ids}))
  }
}
data class AuthoringState(
  val selectedId: String? = null,
  val lastCreatedId: String? = null,
  val inspectId: String? = null,
  val history: List<List<WorkshopObject>> = emptyList(),
  val savedChildren: List<WorkshopObject>? = null,
  val saveRevision: Int = 0,
)
