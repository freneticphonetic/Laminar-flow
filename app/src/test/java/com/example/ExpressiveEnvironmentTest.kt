package com.example

import com.example.engine.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[36])
class ExpressiveEnvironmentTest {
  private fun step(type:ActionType,target:String)=ActionStep(type=type,targetId=target,expression="touchX",secondaryExpr="touchY")
  private fun rule(event:EventTrigger,id:String,vararg a:ActionStep)=WorkshopRule(trigger=event,sourceObjectId=id,actions=a.toList())

  @Test fun screenAndSurfaceHaveSamePrimitiveVocabulary() {
    val surface=WorkshopObject(id="surface",name="Surface",kind=ObjectKind.DRAWING_SURFACE)
    val base=StarterTemplates.createBlank("Test",ProjectLens.APPLICATION)
    assertTrue(base.objects.isEmpty());assertTrue(base.fullScreen)
    for(id in listOf(DrawingOperations.STAGE,surface.id)) {
      val p=base.copy(objects=if(id==surface.id) listOf(surface) else emptyList(),rules=listOf(
        rule(EventTrigger.ON_TOUCH_START,id,step(ActionType.BEGIN_PATH,id)),
        rule(EventTrigger.ON_TOUCH_MOVE,id,step(ActionType.APPEND_POINT,id)),
        rule(EventTrigger.ON_TOUCH_END,id,step(ActionType.APPEND_POINT,id),step(ActionType.END_PATH,id),step(ActionType.SAVE_DRAWING,id))))
      val restored=ProjectSerializer.fromJson(ProjectSerializer.toJson(p))
      assertEquals(p.rules,restored.rules);assertEquals(p.fullScreen,restored.fullScreen)
      var s=WorkshopRuntime.startProject(restored)
      s=WorkshopRuntime.onTouch(s,p.rules,id,EventTrigger.ON_TOUCH_START,.25f,.5f)
      s=WorkshopRuntime.onTouch(s,p.rules,id,EventTrigger.ON_TOUCH_MOVE,.5f,.75f)
      s=WorkshopRuntime.onTouch(s,p.rules,id,EventTrigger.ON_TOUCH_END,.75f,1f)
      assertEquals(listOf(DrawingPoint(.25,.5),DrawingPoint(.5,.75),DrawingPoint(.75,1.0)),s.drawings[id]!!.strokes.single().points)
      assertFalse(s.drawings[id]!!.active);assertTrue(s.touch.isEmpty())
      assertEquals(1L,s.drawingRevision)
      val reopened=RuntimeState.fromProject(ProjectSerializer.fromJson(ProjectSerializer.toJson(DrawingOperations.merge(p,s.savedDrawings))))
      assertEquals(s.drawings[id],reopened.drawings[id])
      // Clearing live data is not a save until an explicit save action executes.
      val cleared=WorkshopRuntime.dispatchEvent(s,listOf(rule(EventTrigger.ON_TAP,"clear",step(ActionType.CLEAR_DRAWING,id))),EventTrigger.ON_TAP,"clear")
      assertTrue(cleared.drawings[id]!!.strokes.isEmpty())
      assertEquals(s.savedDrawings,cleared.savedDrawings)
    }
  }
  @Test fun nestedBranchAndRepeatExecuteOnlySelectedAlternative() {
    val inner=ActionStep(type=ActionType.IF_ELSE,propertyKey=ConditionOp.EQUALS.name,expression="choice",secondaryExpr="1",
      nestedSteps=listOf(ActionStep(type=ActionType.SET_VARIABLE,targetId="result",expression="7")),
      elseSteps=listOf(ActionStep(type=ActionType.SET_VARIABLE,targetId="result",expression="9")))
    val p=WorkshopProject(name="Test",lens=ProjectLens.APPLICATION,variables=listOf(WorkshopVariable(name="choice",initialValue="0")),rules=listOf(
      rule(EventTrigger.ON_SCREEN_LOAD,"",inner)))
    val restored=ProjectSerializer.fromJson(ProjectSerializer.toJson(p))
    assertEquals(p.rules,restored.rules)
    assertEquals("9",WorkshopRuntime.startProject(restored).variables["result"])
    val yes=restored.copy(variables=listOf(WorkshopVariable(name="choice",initialValue="1")))
    assertEquals("7",WorkshopRuntime.startProject(yes).variables["result"])
    val repeated=ActionStep(type=ActionType.REPEAT,repeatCountExpr="3",nestedSteps=listOf(ActionStep(type=ActionType.SET_VARIABLE,targetId="choice",expression="choice+1")))
    val r=yes.copy(rules=listOf(rule(EventTrigger.ON_SCREEN_LOAD,"",repeated)))
    assertEquals("4",WorkshopRuntime.startProject(r).variables["choice"])
  }
  @Test fun boundedDrawingUndoAndInvalidTouch() {
    val d=DrawingDocument().begin(DrawingPoint(0.0,0.0),"black",2.0).append(DrawingPoint(1.0,1.0)).end()
    assertEquals(d,DrawingDocument.decode(d.encode()))
    assertTrue(d.undo().strokes.isEmpty())
    val s=RuntimeState.fromProject(StarterTemplates.createBlank("Test",ProjectLens.APPLICATION))
    assertEquals(s,WorkshopRuntime.onTouch(s,emptyList(),DrawingOperations.STAGE,EventTrigger.ON_TOUCH_MOVE,Float.NaN,0f))
    var bounded=DrawingDocument()
    repeat(300){bounded=bounded.begin(DrawingPoint(0.0,0.0),"black",1.0).end()}
    assertEquals(256,bounded.strokes.size)
  }
}
