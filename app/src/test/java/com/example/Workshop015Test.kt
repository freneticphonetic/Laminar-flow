package com.example

import com.example.engine.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[36])
class Workshop015Test {
  private val stage=DrawingOperations.STAGE
  private fun step(t:ActionType)=ActionStep(type=t,targetId=stage)
  private fun handler(t:EventTrigger,vararg steps:ActionStep, condition:RuleCondition?=null)=
    WorkshopRule(trigger=t,sourceObjectId=stage,actions=steps.toList(),condition=condition,behaviorName="Brush")
  @Test fun multiFingerCommandsRestoreHistoryAndDoNotInk() {
    val p=WorkshopProject(name="Gesture fixture",lens=ProjectLens.APPLICATION,rules=listOf(
      handler(EventTrigger.ON_TOUCH_START,step(ActionType.BEGIN_PATH)),
      handler(EventTrigger.ON_TOUCH_END,step(ActionType.END_PATH)),
      handler(EventTrigger.ON_GESTURE_TAP,step(ActionType.UNDO_DRAWING),condition=RuleCondition("touchCount",ConditionOp.EQUALS,"2")),
      handler(EventTrigger.ON_GESTURE_TAP,step(ActionType.REDO_DRAWING),condition=RuleCondition("touchCount",ConditionOp.EQUALS,"3"))))
    val loaded=ProjectSerializer.fromJson(ProjectSerializer.toJson(p))
    assertEquals(p.rules,loaded.rules)
    var s=WorkshopRuntime.startProject(loaded)
    fun event(t:EventTrigger,n:Int=1) { s=WorkshopRuntime.onTouch(s,loaded.rules,stage,t,TouchPayload(.2f,.3f,pointerCount=n)) }
    event(EventTrigger.ON_TOUCH_START);event(EventTrigger.ON_TOUCH_END)
    val first=s.drawings.getValue(stage).strokes.single()
    event(EventTrigger.ON_TOUCH_START);event(EventTrigger.ON_TOUCH_CANCEL,2);event(EventTrigger.ON_GESTURE_TAP,2)
    assertTrue(s.drawings.getValue(stage).strokes.isEmpty())
    event(EventTrigger.ON_TOUCH_START);event(EventTrigger.ON_TOUCH_CANCEL,3);event(EventTrigger.ON_GESTURE_TAP,3)
    assertEquals(listOf(first),s.drawings.getValue(stage).strokes)
    event(EventTrigger.ON_TOUCH_START);event(EventTrigger.ON_TOUCH_CANCEL,2);event(EventTrigger.ON_GESTURE_TAP,2)
    event(EventTrigger.ON_TOUCH_START);event(EventTrigger.ON_TOUCH_END)
    assertTrue(s.drawings.getValue(stage).redoStrokes.isEmpty())
  }
  @Test fun sessionScopeAndGeometrySurviveSerialization() {
    val o=WorkshopObject(name="Panel",kind=ObjectKind.PANEL,rotationDegrees=35f,fillHeight=true,widthFraction=1f)
    val p=WorkshopProject(name="Test",lens=ProjectLens.APPLICATION,objects=listOf(o),rules=listOf(
      handler(EventTrigger.ON_TOUCH_START,ActionStep(type=ActionType.SET_SESSION_VALUE,targetId="initialX",expression="touchX")),
      handler(EventTrigger.ON_TOUCH_END,ActionStep(type=ActionType.SET_VARIABLE,targetId="result",expression="initialX"))))
    val q=ProjectSerializer.fromJson(ProjectSerializer.toJson(p))
    assertEquals(o,q.objects.single());assertEquals(p.rules,q.rules)
    var s=WorkshopRuntime.startProject(q)
    s=WorkshopRuntime.onTouch(s,q.rules,stage,EventTrigger.ON_TOUCH_START,.25f,.5f)
    s=WorkshopRuntime.onTouch(s,q.rules,stage,EventTrigger.ON_TOUCH_END,.75f,.5f)
    assertEquals("0.25",s.variables["result"])
    s=WorkshopRuntime.onTouch(s,q.rules,stage,EventTrigger.ON_TOUCH_START,.5f,.5f)
    s=WorkshopRuntime.onTouch(s,q.rules,stage,EventTrigger.ON_TOUCH_END,.75f,.5f)
    assertEquals("0.5",s.variables["result"])
  }
  @Test fun tapClassifierUsesMaxDistanceAndPeakConcurrency() {
    val jitter=GestureTracker(0)
    jitter.observe(1,10f,10f,true,0);jitter.observe(1,11f,11f,false,100)
    assertTrue(jitter.isTap(8f))
    val drag=GestureTracker(0)
    drag.observe(1,10f,10f,true,0);drag.observe(1,-10f,10f,true,50);drag.observe(1,10f,10f,false,100)
    assertFalse(drag.isTap(8f))
    val multi=GestureTracker(0)
    multi.observe(1,10f,10f,true,0);multi.observe(2,30f,10f,true,20);multi.concurrent(2)
    multi.observe(1,11f,10f,false,90);multi.observe(2,30f,11f,false,100)
    assertTrue(multi.isTap(8f));assertEquals(2,multi.peakCount)
    multi.observe(3,50f,10f,true,110);multi.observe(3,50f,10f,false,140)
    assertFalse(multi.isTap(8f))
  }
  @Test fun historicalFixturesRoundTripWithoutRuleOrPropertyChanges() {
    for(name in listOf("mypaint.workshop.json","mypaint.workshop (1).json","mypaint.workshop (2).json")){
      val raw=javaClass.getResourceAsStream("/workshop-fixtures/$name")!!.bufferedReader().use{it.readText()}
      val p=ProjectSerializer.fromJson(raw)
      val q=ProjectSerializer.fromJson(ProjectSerializer.toJson(p))
      assertEquals(p,q)
    }
  }
}
