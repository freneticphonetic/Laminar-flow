package com.example

import com.example.engine.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RecursiveAuthoringTest {
  private fun fixture() = ProjectSerializer.fromJson(File("../examples/RecursiveWorkshop.workshop.json").readText())
  private fun tap(state:RuntimeState,p:WorkshopProject,id:String)=WorkshopRuntime.onObjectTapped(state,p.rules,id)

  @Test fun ordinaryRulesCreateSelectInspectModifySaveAndReopen() {
    val p=fixture()
    var state=tap(WorkshopRuntime.startProject(p),p,"add_button")
    val id=state.authoring.lastCreatedId!!
    assertEquals(id,state.authoring.selectedId)
    assertEquals(id,state.authoring.inspectId)
    val child=state.objects.first{it.id==id}
    assertEquals(ObjectKind.BUTTON,child.kind)
    assertEquals("canvas",child.parentId)
    state=AuthoringOperations.applyInspector(state,child.copy(name="My button",properties=child.properties+("text" to PropertyValue.TextVal("Hello!"))))
    assertNull(state.authoring.inspectId)
    state=WorkshopRuntime.onObjectDraggedBy(state,id,.12f,.05f)
    assertTrue(state.objects.first{it.id==id}.x>child.x)
    state=tap(state,p,"save")
    val snapshot=state.authoring.savedChildren!!
    assertEquals(1,state.authoring.saveRevision)
    val committed=AuthoringOperations.mergeChildren(p,snapshot).copy(records=state.records)
    val reopened=WorkshopRuntime.startProject(ProjectSerializer.fromJson(ProjectSerializer.toJson(committed)))
    assertEquals("Hello!",reopened.objects.first{it.id==id}.properties["text"]!!.asString())
    assertEquals("My button",reopened.objects.first{it.id==id}.name)
    assertEquals(p.objects.filter{it.parentId==null},committed.objects.filter{it.parentId==null})
    // Subsequent unsaved edits cannot alter the last committed snapshot.
    val unsaved=tap(state,p,"add_label")
    assertEquals(2,AuthoringOperations.children(unsaved.objects).size)
    assertEquals(1,unsaved.authoring.savedChildren!!.size)
  }
  @Test fun undoDeletionAndProtection() {
    val p=fixture()
    var state=tap(WorkshopRuntime.startProject(p),p,"add_label")
    val id=state.authoring.selectedId!!
    state=AuthoringOperations.applyInspector(state,state.objects.first{it.id==id}.copy(name="Renamed"))
    state=tap(state,p,"undo")
    assertEquals("Label",state.objects.first{it.id==id}.name)
    state=tap(state,p,"delete")
    assertTrue(AuthoringOperations.children(state.objects).isEmpty())
    state=tap(state,p,"undo")
    assertEquals(1,AuthoringOperations.children(state.objects).size)
    val protected=WorkshopRuntime.dispatchEvent(state,listOf(WorkshopRule(trigger=EventTrigger.ON_TAP,sourceObjectId="save",
      actions=listOf(ActionStep(type=ActionType.DELETE_OBJECT,targetId="save"),ActionStep(type=ActionType.CREATE_OBJECT,targetId="save",propertyKey="BUTTON")))),EventTrigger.ON_TAP,"save")
    assertEquals(state.objects,protected.objects)
    assertTrue(protected.messages.any{it.text.contains("canvas",true)})
  }
  @Test fun hierarchyRoundTripAndLegacyCompatibility() {
    val p=fixture()
    val child=AuthoringOperations.create(p.objects,ObjectKind.CHECKBOX,"canvas")
    val edited=p.copy(objects=p.objects+child)
    val recovered=ProjectSerializer.fromJson(ProjectSerializer.toJson(edited))
    assertEquals("canvas",recovered.objects.first{it.id==child.id}.parentId)
    assertEquals(1,AuthoringOperations.children(recovered.objects).size)
    val legacy=StarterTemplates.createApplicationStarter()
    assertEquals(legacy.objects,ProjectSerializer.fromJson(ProjectSerializer.toJson(legacy)).objects)
    assertThrows(IllegalArgumentException::class.java){ProjectSerializer.fromJson(ProjectSerializer.toJson(edited.copy(objects=edited.objects.filter{it.id!="canvas"})))}
  }
}
