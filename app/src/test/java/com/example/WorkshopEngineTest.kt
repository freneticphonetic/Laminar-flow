package com.example

import com.example.engine.ActionStep
import com.example.engine.ActionType
import com.example.engine.EventTrigger
import com.example.engine.ExpressionEvaluator
import com.example.engine.ProjectSerializer
import com.example.engine.PropertyValue
import com.example.engine.StarterTemplates
import com.example.engine.WorkshopRule
import com.example.engine.WorkshopRuntime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WorkshopEngineTest {

  @Test
  fun `canonical quick logger rule creates record and shows message`() {
    val project = StarterTemplates.createApplicationStarter()
    var state = WorkshopRuntime.startProject(project)
    val initialCount = state.records.size

    // Type into "Name field"
    state =
      WorkshopRuntime.onObjectValueChanged(
        state = state,
        rules = project.rules,
        objectId = "obj_name_field",
        newValue = PropertyValue.TextVal("Workshop Note"),
      )

    // Tap "Save button"
    state = WorkshopRuntime.onObjectTapped(state, project.rules, "obj_save_btn")

    assertEquals(initialCount + 1, state.records.size)
    assertEquals("Workshop Note", state.records.first().values["Name"])
    assertTrue(state.records.first().values["Date"]?.isNotBlank() == true)
    assertEquals("Record saved", state.messages.last().text)
  }

  @Test
  fun `expression evaluator computes table sums and object formulas`() {
    val docProject = StarterTemplates.createDocumentStarter()
    val state = WorkshopRuntime.startProject(docProject)
    val ctx = state.toEvalContext()

    assertEquals("300", ExpressionEvaluator.evaluateString("=Days.value * Daily Cap.value", ctx))
    assertEquals("235", ExpressionEvaluator.evaluateString("=sum(Expenses.Amount)", ctx))
    assertEquals("2", ExpressionEvaluator.evaluateString("=count(Expenses)", ctx))
  }

  @Test
  fun `game runtime detects collision and increments score`() {
    val game = StarterTemplates.createGameStarter()
    var state = WorkshopRuntime.startProject(game)

    // Move Player directly onto Star's position to trigger ON_COLLISION
    val star = state.objects.first { it.id == "obj_star" }
    state = WorkshopRuntime.onObjectDragged(state, "obj_player", star.x, star.y)
    state = WorkshopRuntime.stepFrame(state, game.rules, dtSeconds = 0.016f, stageHeightDp = 480f)

    val scoreObj = state.objects.first { it.id == "obj_game_score" }
    assertEquals(10.0, scoreObj.properties["value"]?.asDouble() ?: 0.0, 0.01)
  }

  @Test
  fun `repeat loop executes nested steps deterministically`() {
    val project = StarterTemplates.createGameStarter()
    val loopRule =
      WorkshopRule(
        trigger = EventTrigger.ON_TAP,
        sourceObjectId = "obj_game_score",
        actions =
          listOf(
            ActionStep(
              type = ActionType.REPEAT,
              repeatCountExpr = "4",
              nestedSteps =
                listOf(
                  ActionStep(
                    type = ActionType.INCREMENT_PROPERTY,
                    targetId = "obj_game_score",
                    propertyKey = "value",
                    expression = "5",
                  )
                ),
            )
          ),
      )
    var state = WorkshopRuntime.startProject(project)
    state = WorkshopRuntime.onObjectTapped(state, listOf(loopRule), "obj_game_score")
    val score = state.objects.first { it.id == "obj_game_score" }.properties["value"]?.asDouble()
    assertEquals(20.0, score ?: 0.0, 0.01)
  }

  @Test
  fun `project json round trip and standalone html export succeed`() {
    val original = StarterTemplates.createDatabaseStarter()
    val json = ProjectSerializer.toJson(original)
    val decoded = ProjectSerializer.fromJson(json)

    assertEquals(original.name, decoded.name)
    assertEquals(original.tables.size, decoded.tables.size)
    assertEquals(original.relationships.size, decoded.relationships.size)
    assertEquals(original.rules.size, decoded.rules.size)

    val html = ProjectSerializer.toStandaloneHtml(original)
    assertTrue(html.contains("<!DOCTYPE html>"))
    assertTrue(html.contains(original.name))
  }

  @Test
  fun `nested loops stop at execution budget`() {
    val project = StarterTemplates.createGameStarter()
    var action = ActionStep(type = ActionType.INCREMENT_PROPERTY, targetId = "obj_game_score", propertyKey = "value", expression = "1")
    repeat(5) { action = ActionStep(type = ActionType.REPEAT, repeatCountExpr = "50", nestedSteps = listOf(action)) }
    val rule = WorkshopRule(trigger = EventTrigger.ON_TAP, sourceObjectId = "obj_game_score", actions = listOf(action))
    val result = WorkshopRuntime.onObjectTapped(WorkshopRuntime.startProject(project), listOf(rule), "obj_game_score")
    assertTrue(result.messages.any { it.text == "Execution limit reached" })
    assertTrue(result.objects.first { it.id == "obj_game_score" }.properties["value"]!!.asDouble() <= 1000)
  }

  @Test
  fun `drag deltas accumulate on current runtime state`() {
    val project = StarterTemplates.createGameStarter()
    val base = WorkshopRuntime.startProject(project)
    val first = WorkshopRuntime.onObjectDraggedBy(base, "obj_player", 0.03f, 0f)
    val second = WorkshopRuntime.onObjectDraggedBy(first, "obj_player", 0.03f, 0f)
    assertEquals(0.06f, second.objects.first { it.id == "obj_player" }.x - base.objects.first { it.id == "obj_player" }.x, 0.0001f)
  }
}
