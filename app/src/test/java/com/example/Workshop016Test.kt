package com.example

import com.example.engine.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[36])
class Workshop016Test {
  private fun base()=WorkshopProject(name="016",lens=ProjectLens.APPLICATION)
  private fun roundTrip(p:WorkshopProject)=ProjectSerializer.fromJson(ProjectSerializer.toJson(p))
  @Test fun reusableBehaviorIsOneDefinitionWithIndependentTargets() {
    val a=WorkshopObject(id="a",name="First",kind=ObjectKind.LABEL)
    val b=WorkshopObject(id="b",name="Second",kind=ObjectKind.LABEL)
    val behavior=WorkshopRule(id="behavior",trigger=EventTrigger.ON_BEHAVIOR_CALL,behaviorName="Set label",actions=listOf(ActionStep(type=ActionType.SET_PROPERTY,targetId="@behaviorTarget",propertyKey="text",expression="behaviorInput")))
    fun call(target:String,input:String)=ActionStep(type=ActionType.CALL_BEHAVIOR,targetId="behavior",expression=input,secondaryExpr=target)
    val p=base().copy(objects=listOf(a,b),rules=listOf(behavior,WorkshopRule(trigger=EventTrigger.ON_SCREEN_LOAD,actions=listOf(call("a","\"Alpha\""),call("b","\"Beta\"")))))
    val restored=roundTrip(p);assertEquals(p,restored);assertTrue(ProjectSerializer.toJson(p).contains("\"formatVersion\": 5"))
    val state=WorkshopRuntime.startProject(restored)
    assertEquals("Alpha",state.objects[0].properties["text"]?.asString())
    assertEquals("Beta",state.objects[1].properties["text"]?.asString())
    assertTrue(state.callFrame.isEmpty())
    assertFalse(state.variables.containsKey("behaviorInput"))
  }
  @Test fun recursiveBehaviorTerminatesAndReportsBudget() {
    val behavior=WorkshopRule(id="cycle",trigger=EventTrigger.ON_BEHAVIOR_CALL,actions=listOf(ActionStep(type=ActionType.CALL_BEHAVIOR,targetId="cycle")))
    val p=base().copy(rules=listOf(behavior,WorkshopRule(trigger=EventTrigger.ON_SCREEN_LOAD,actions=listOf(ActionStep(type=ActionType.CALL_BEHAVIOR,targetId="cycle")))))
    val s=WorkshopRuntime.startProject(roundTrip(p))
    assertTrue(s.traces.any{it.summary.contains("budget exceeded")})
    assertTrue(s.callFrame.isEmpty())
  }
  @Test fun structuredExpressionsAndBranches() {
    val ctx=RuntimeState.fromProject(base()).toEvalContext()
    assertEquals("true",ExpressionEvaluator.evaluateString("and(gt(5, 3), not(eq(2, 3)))",ctx))
    assertEquals("5",ExpressionEvaluator.evaluateString("distance(0,0,3,4)",ctx))
    assertEquals("14",ExpressionEvaluator.evaluateString("(2 + 5) * 2",ctx))
    assertTrue(ExpressionEvaluator.evaluateCondition(RuleCondition("lt(2,3)",ConditionOp.IS_TRUE),ctx))
  }
  @Test fun recordSelectionUpdateDeleteAndIteration() {
    val field=DataField(id="qty",name="Quantity",type=FieldType.NUMBER)
    val table=DataTypeSchema(id="stock",name="Stock",fields=listOf(field))
    val list=WorkshopObject(id="rows",name="Rows",kind=ObjectKind.RECORD_LIST,properties=defaultPropertiesFor(ObjectKind.RECORD_LIST,"Rows")+("tableId" to PropertyValue.TextVal(table.id)))
    val r1=DataRecord(id="r1",tableId=table.id,values=mapOf("Quantity" to "2"))
    val r2=DataRecord(id="r2",tableId=table.id,values=mapOf("Quantity" to "4"))
    val select=WorkshopRule(trigger=EventTrigger.ON_VALUE_CHANGE,sourceObjectId=list.id,actions=listOf(ActionStep(type=ActionType.UPDATE_RECORD,targetId=table.id,propertyKey=field.name,expression="rows.value",secondaryExpr="7")))
    val increment=WorkshopRule(trigger=EventTrigger.ON_TAP,sourceObjectId="all",actions=listOf(ActionStep(type=ActionType.FOR_EACH_RECORD,targetId=table.id,nestedSteps=listOf(ActionStep(type=ActionType.UPDATE_RECORD,targetId=table.id,propertyKey=field.name,expression="recordId",secondaryExpr="recordfield(recordId, \"Quantity\") + 1")))))
    val delete=WorkshopRule(trigger=EventTrigger.ON_TAP,sourceObjectId="delete",actions=listOf(ActionStep(type=ActionType.DELETE_RECORD,targetId=table.id,expression="rows.value")))
    val p=roundTrip(base().copy(objects=listOf(list),tables=listOf(table),records=listOf(r1,r2),rules=listOf(select,increment,delete)))
    var s=WorkshopRuntime.startProject(p)
    s=WorkshopRuntime.onObjectValueChanged(s,p.rules,list.id,PropertyValue.TextVal("r2"))
    assertEquals("7",s.records[1].values[field.name])
    s=WorkshopRuntime.onObjectTapped(s,p.rules,"all")
    assertEquals(listOf("3","8"),s.records.map{it.values[field.name]})
    assertEquals("8",ExpressionEvaluator.evaluateString("recordfield(rows.value, \"Quantity\")",s.toEvalContext()))
    s=WorkshopRuntime.onObjectTapped(s,p.rules,"delete")
    assertEquals(listOf("r1"),s.records.map{it.id})
  }
  @Test fun typedPersistentVariablesPreserveDefaultsAndRejectInvalidValues() {
    val v=WorkshopVariable(name="count",initialValue="1",valueType="Number",persistent=true)
    val temp=WorkshopVariable(name="temp",initialValue="0")
    val rule=WorkshopRule(trigger=EventTrigger.ON_TAP,sourceObjectId="button",actions=listOf(ActionStep(type=ActionType.SET_VARIABLE,targetId="count",expression="count + 1"),ActionStep(type=ActionType.SET_VARIABLE,targetId="temp",expression="5"),ActionStep(type=ActionType.SET_VARIABLE,targetId="count",expression="\"bad\"")))
    val p=base().copy(variables=listOf(v,temp),rules=listOf(rule))
    val s=WorkshopRuntime.onObjectTapped(WorkshopRuntime.startProject(p),p.rules,"button")
    assertEquals("2",s.variables["count"]);assertTrue(VariablePersistence.changed(p,s))
    val restored=roundTrip(VariablePersistence.merge(p,s))
    assertEquals("1",restored.variables[0].initialValue)
    assertEquals("2",restored.variables[0].storedValue)
    val again=WorkshopRuntime.startProject(restored)
    assertEquals("2",again.variables["count"]);assertEquals("0",again.variables["temp"])
  }
  @Test fun capabilityRegistryAndDiagnostics() {
    assertEquals(ActionType.entries.toSet(),CapabilityRegistry.actions.map{it.id}.toSet())
    assertNotNull(CapabilityRegistry.diagnostic(ActionStep(type=ActionType.CALL_BEHAVIOR,targetId="missing"),base()))
    assertNull(CapabilityRegistry.diagnostic(ActionStep(type=ActionType.BEGIN_PATH,targetId=DrawingOperations.STAGE),base()))
  }
  @Test fun shippedInventoryDemonstratesReusableBehaviorAndFormula() {
    val file=java.io.File("../examples/Inventory-0.1.6.workshop.json")
    val p=ProjectSerializer.fromJson(file.readText())
    var s=WorkshopRuntime.startProject(p)
    s=WorkshopRuntime.onObjectValueChanged(s,p.rules,"inv_list",PropertyValue.TextVal("pencils"))
    s=WorkshopRuntime.onObjectTapped(s,p.rules,"increase")
    assertEquals("9",s.records.first{it.id=="pencils"}.values["Quantity"])
    s=WorkshopRuntime.onObjectTapped(s,p.rules,"decrease")
    assertEquals("8",s.records.first{it.id=="pencils"}.values["Quantity"])
    assertEquals("Pencils · Quantity: 8",ExpressionEvaluator.evaluateString(p.objects.first{it.id=="quantity_label"}.properties.getValue("formula").asString(),s.toEvalContext()))
  }
  @Test fun typedCallsAndLocalsDoNotLeak() {
    val inner=WorkshopRule(id="inner",trigger=EventTrigger.ON_BEHAVIOR_CALL,behaviorInputType="Number",actions=listOf(ActionStep(type=ActionType.SET_LOCAL_VALUE,targetId="local",expression="behaviorInput + 1"),ActionStep(type=ActionType.SET_VARIABLE,targetId="result",expression="local")))
    val p=base().copy(rules=listOf(inner,WorkshopRule(trigger=EventTrigger.ON_SCREEN_LOAD,actions=listOf(ActionStep(type=ActionType.CALL_BEHAVIOR,targetId="inner",expression="8"),ActionStep(type=ActionType.CALL_BEHAVIOR,targetId="inner",expression="\"bad\"")))))
    val s=WorkshopRuntime.startProject(roundTrip(p))
    assertEquals("9",s.variables["result"])
    assertTrue(s.traces.any{it.summary.contains("Invalid Number behavior input")})
    assertTrue(s.callFrame.isEmpty())
    assertFalse(s.variables.containsKey("local"))
  }
}
