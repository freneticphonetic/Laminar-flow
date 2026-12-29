package com.example

import com.example.engine.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Workshop020CapabilitiesTest {

  private fun baseProject() = WorkshopProject(name = "Capabilities 0.2.0", lens = ProjectLens.APPLICATION)
  private fun roundTrip(p: WorkshopProject) = ProjectSerializer.fromJson(ProjectSerializer.toJson(p))

  @Test fun jsonPathHelperQueriesArraysNestedAndCounts() {
    val json = """{"user":{"name":"Ada","scores":[10,20,30]},"active":true}"""
    assertEquals("Ada", JsonPathHelper.query(json, "user.name"))
    assertEquals("Ada", JsonPathHelper.query(json, "$.user.name"))
    assertEquals("20", JsonPathHelper.query(json, "user.scores[1]"))
    assertEquals("3", JsonPathHelper.query(json, "user.scores.length"))
    assertEquals("true", JsonPathHelper.query(json, "active"))
    assertEquals("", JsonPathHelper.query(json, "user.missing.path"))
    assertEquals(3, JsonPathHelper.count("""[1,2,3]"""))

    val paths = JsonPathHelper.discoverPaths(json)
    assertTrue(paths.contains("user.name"))
    assertTrue(paths.contains("user.scores[0]"))

    val kv = JsonPathHelper.parseKeyValues("Authorization: Bearer abc\nAccept: application/json\nignored_line")
    assertEquals("Bearer abc", kv["Authorization"])
    assertEquals("application/json", kv["Accept"])
    assertEquals(2, kv.size)
  }

  @Test fun expressionEvaluatorSupportsAllNewV6Functions() {
    val ctx = RuntimeState.fromProject(baseProject()).toEvalContext()
    assertEquals("3", ExpressionEvaluator.evaluateString("floor(3.9)", ctx))
    assertEquals("4", ExpressionEvaluator.evaluateString("ceil(3.1)", ctx))
    assertEquals("10", ExpressionEvaluator.evaluateString("clamp(15, 0, 10)", ctx))
    assertEquals("0", ExpressionEvaluator.evaluateString("clamp(-5, 0, 10)", ctx))
    assertEquals("1", ExpressionEvaluator.evaluateString("sin(90)", ctx))
    assertEquals("1", ExpressionEvaluator.evaluateString("cos(0)", ctx))
    assertEquals("hello world", ExpressionEvaluator.evaluateString("concat(\"hello\", \" \", \"world\")", ctx))
    assertEquals("5", ExpressionEvaluator.evaluateString("len(\"hello\")", ctx))
    assertEquals("ABC", ExpressionEvaluator.evaluateString("upper(\"abc\")", ctx))
    assertEquals("abc", ExpressionEvaluator.evaluateString("lower(\"ABC\")", ctx))
    assertEquals("hi", ExpressionEvaluator.evaluateString("trim(\"  hi  \")", ctx))
    assertEquals("true", ExpressionEvaluator.evaluateString("contains(\"workshop\", \"shop\")", ctx))
    assertEquals("yes", ExpressionEvaluator.evaluateString("ifExpr(gt(5, 2), \"yes\", \"no\")", ctx))
    assertEquals("no", ExpressionEvaluator.evaluateString("if(lt(5, 2), \"yes\", \"no\")", ctx))
    assertEquals("Ada", ExpressionEvaluator.evaluateString("""jsonPath("{\"name\":\"Ada\"}", "name")""", ctx))
    assertEquals("1:05", ExpressionEvaluator.evaluateString("formatTime(65000)", ctx))
  }

  @Test fun drawingDocumentLayersBrushToolsAndLegacyCompat() {
    var doc = DrawingDocument()
    doc = doc.begin(DrawingPoint(0.1, 0.1), "#FF0000", 4.0, tool = "pen", opacity = 1.0)
    doc = doc.append(DrawingPoint(0.2, 0.2)).end()
    val legacyJson = doc.encode()
    assertTrue("Single default layer with pen@1.0 should remain compact legacy JSON array", legacyJson.startsWith("["))
    val decodedLegacy = DrawingDocument.decode(legacyJson)
    assertEquals(1, decodedLegacy.visibleStrokes().size)

    // Add second layer with eraser and shape tool
    doc = doc.addLayer("Ink")
    val inkId = doc.currentLayerId()
    assertEquals(2, doc.effectiveLayers().size)
    doc = doc.begin(DrawingPoint(0.3, 0.3), "#00FF00", 8.0, tool = "rect", opacity = 0.5)
    doc = doc.append(DrawingPoint(0.6, 0.6)).end()
    val v2Json = doc.encode()
    assertTrue("Layered drawing should emit v2 envelope", v2Json.contains("\"v\":2"))
    val restored = DrawingDocument.decode(v2Json)
    assertEquals(2, restored.effectiveLayers().size)
    assertEquals(2, restored.visibleStrokes().size)
    assertEquals("rect", restored.visibleStrokes().last().tool)

    // Visibility toggle hides layer strokes
    val hidden = restored.setLayerVisibility(inkId, false)
    assertEquals(1, hidden.visibleStrokes().size)

    // Undo / redo & delete layer
    val afterUndo = restored.undo()
    assertEquals(1, afterUndo.visibleStrokes().size)
    val afterRedo = afterUndo.redo()
    assertEquals(2, afterRedo.visibleStrokes().size)
    val afterDelete = afterRedo.deleteLayer(inkId)
    assertEquals(1, afterDelete.effectiveLayers().size)
  }

  @Test fun pixelSpriteEditingAndRuntimeAnimationStepping() {
    val star = PixelSprite.sampleStar()
    assertEquals(8, star.width)
    assertEquals(8, star.height)
    var sprite = star.withPixel(0, 0, 0, "#FF00AA")
    assertEquals("#FF00AA", sprite.frameAt(0)[0])
    sprite = sprite.addFrame(duplicateFrom = 0)
    assertEquals(2, sprite.frames.size)
    val encoded = sprite.encode()
    val decoded = PixelSprite.decode(encoded)
    assertNotNull(decoded)
    assertEquals(2, decoded!!.frames.size)
    assertEquals("#FF00AA", decoded.frameAt(0)[0])

    val hero = WorkshopObject(
      id = "hero",
      name = "Hero",
      kind = ObjectKind.SPRITE,
      properties = defaultPropertiesFor(ObjectKind.SPRITE, "Hero") +
        ("pixelArt" to PropertyValue.TextVal(encoded)) +
        ("animating" to PropertyValue.BoolVal(true)) +
        ("fps" to PropertyValue.NumberVal(10.0)) +
        ("frameIndex" to PropertyValue.NumberVal(0.0)),
    )
    val p = baseProject().copy(objects = listOf(hero))
    var s = WorkshopRuntime.startProject(p)
    s = WorkshopRuntime.stepFrame(s, p.rules, 0.15f, 480f)
    assertEquals(1.0, s.objects.first().properties["frameIndex"]?.asDouble(0.0) ?: -1.0, 0.01)
  }

  @Test fun mediaPlayerPlaylistAndTransportEffects() {
    val player = WorkshopObject(
      id = "player",
      name = "Player",
      kind = ObjectKind.MEDIA_PLAYER,
      properties = defaultPropertiesFor(ObjectKind.MEDIA_PLAYER, "Player"),
    )
    val rules = listOf(
      WorkshopRule(
        trigger = EventTrigger.ON_TAP,
        sourceObjectId = "btnAdd",
        actions = listOf(
          ActionStep(type = ActionType.MEDIA_ADD_TRACK, targetId = "player", expression = "\"https://example.com/a.mp3\"", secondaryExpr = "\"Song A\""),
          ActionStep(type = ActionType.MEDIA_ADD_TRACK, targetId = "player", expression = "\"https://example.com/b.mp3\"", secondaryExpr = "\"Song B\""),
          ActionStep(type = ActionType.MEDIA_PLAY, targetId = "player"),
          ActionStep(type = ActionType.MEDIA_NEXT, targetId = "player"),
          ActionStep(type = ActionType.MEDIA_SET_VOLUME, targetId = "player", expression = "0.5"),
          ActionStep(type = ActionType.MEDIA_SEEK, targetId = "player", expression = "15000"),
        ),
      ),
      WorkshopRule(
        trigger = EventTrigger.ON_MEDIA_STATE,
        sourceObjectId = "player",
        actions = listOf(ActionStep(type = ActionType.SET_VARIABLE, targetId = "nowPlaying", expression = "player.title")),
      ),
    )
    val p = baseProject().copy(
      objects = listOf(player),
      variables = listOf(WorkshopVariable(name = "nowPlaying", initialValue = "")),
      rules = rules,
    )
    var s = WorkshopRuntime.startProject(p)
    s = WorkshopRuntime.onObjectTapped(s, p.rules, "btnAdd")
    val mediaObj = s.objects.first { it.id == "player" }
    val tracks = MediaPlaylistCodec.decode(mediaObj.properties["playlist"]?.asString().orEmpty())
    assertEquals(2, tracks.size)
    assertEquals("Song B", mediaObj.properties["title"]?.asString())
    assertEquals(0.5, mediaObj.properties["volume"]?.asDouble(0.0) ?: 0.0, 0.01)
    assertEquals(15000.0, mediaObj.properties["positionMs"]?.asDouble(0.0) ?: 0.0, 0.01)
    assertTrue(s.pendingEffects.any { it is RuntimeEffect.MediaCommand && it.command == "play" })
    assertTrue(s.pendingEffects.any { it is RuntimeEffect.MediaCommand && it.command == "next" })

    s = WorkshopRuntime.onMediaStateChanged(s, p.rules, "player", isPlaying = true, title = "Song B")
    assertEquals("Song B", s.variables["nowPlaying"])
  }

  @Test fun httpRequestSpecAuthResponseAndJsonBinding() {
    val bearerSpec = HttpRequestSpec(
      url = "https://api.example.com/items",
      authType = HttpAuthType.BEARER,
      authValue = "tok123",
      params = mapOf("q" to "hello world"),
    )
    assertTrue(bearerSpec.resolvedUrl().contains("q=hello+world"))
    assertEquals("Bearer tok123", bearerSpec.resolvedHeaders()["Authorization"])

    val apiKeySpec = HttpRequestSpec(
      url = "https://api.example.com/data",
      authType = HttpAuthType.API_KEY,
      authHeaderName = "X-Custom",
      authValue = "key99",
    )
    assertEquals("key99", apiKeySpec.resolvedHeaders()["X-Custom"])

    val basicSpec = HttpRequestSpec(
      url = "https://api.example.com/priv",
      authType = HttpAuthType.BASIC,
      authValue = "user:pass",
    )
    assertTrue(basicSpec.resolvedHeaders()["Authorization"]!!.startsWith("Basic "))

    val client = WorkshopObject(
      id = "http",
      name = "API",
      kind = ObjectKind.HTTP_CLIENT,
      properties = defaultPropertiesFor(ObjectKind.HTTP_CLIENT, "API") +
        ("url" to PropertyValue.TextVal("https://api.example.com/profile")),
    )
    val rules = listOf(
      WorkshopRule(
        trigger = EventTrigger.ON_TAP,
        sourceObjectId = "fetch",
        actions = listOf(ActionStep(type = ActionType.HTTP_REQUEST, targetId = "http", fieldMappings = mapOf("responseVar" to "raw"))),
      ),
      WorkshopRule(
        trigger = EventTrigger.ON_HTTP_RESPONSE,
        sourceObjectId = "http",
        actions = listOf(ActionStep(type = ActionType.PARSE_JSON, targetId = "userName", expression = "http.response", secondaryExpr = "user.name")),
      ),
      WorkshopRule(
        trigger = EventTrigger.ON_HTTP_ERROR,
        sourceObjectId = "http",
        actions = listOf(ActionStep(type = ActionType.SET_VARIABLE, targetId = "errFlag", expression = "\"fail\"")),
      ),
    )
    val p = baseProject().copy(
      objects = listOf(client),
      variables = listOf(
        WorkshopVariable(name = "raw", initialValue = ""),
        WorkshopVariable(name = "userName", initialValue = ""),
        WorkshopVariable(name = "errFlag", initialValue = ""),
      ),
      rules = rules,
    )
    var s = WorkshopRuntime.startProject(p)
    s = WorkshopRuntime.onObjectTapped(s, p.rules, "fetch")
    assertTrue(s.pendingEffects.any { it is RuntimeEffect.HttpRequest })

    s = WorkshopRuntime.onHttpResult(s, p.rules, "http", HttpResult(200, """{"user":{"name":"Grace"}}"""), responseVar = "raw")
    assertEquals("Grace", s.variables["userName"])
    assertEquals("", s.variables["errFlag"])

    s = WorkshopRuntime.onHttpResult(s, p.rules, "http", HttpResult(500, "", error = "Server error"))
    assertEquals("fail", s.variables["errFlag"])
  }

  @Test fun fileStorePickExportAndPersistentKeyValueStore() {
    val store = WorkshopObject(id = "files", name = "Files", kind = ObjectKind.FILE_STORE)
    val rules = listOf(
      WorkshopRule(
        trigger = EventTrigger.ON_TAP,
        sourceObjectId = "pickBtn",
        actions = listOf(ActionStep(type = ActionType.PICK_FILE, targetId = "files", expression = "\"text/plain\"")),
      ),
      WorkshopRule(
        trigger = EventTrigger.ON_TAP,
        sourceObjectId = "expBtn",
        actions = listOf(ActionStep(type = ActionType.EXPORT_FILE, targetId = "files", expression = "\"hello\"", secondaryExpr = "\"out.txt\"")),
      ),
      WorkshopRule(
        trigger = EventTrigger.ON_FILE_PICKED,
        sourceObjectId = "files",
        actions = listOf(
          ActionStep(type = ActionType.SAVE_KEY_VALUE, targetId = "lastFile", expression = "fileName"),
          ActionStep(type = ActionType.LOAD_KEY_VALUE, targetId = "lastFile", expression = "loadedName", secondaryExpr = "\"\""),
        ),
      ),
    )
    val p = baseProject().copy(
      objects = listOf(store),
      variables = listOf(WorkshopVariable(name = "loadedName", initialValue = "")),
      rules = rules,
    )
    var s = WorkshopRuntime.startProject(p)
    s = WorkshopRuntime.onObjectTapped(s, p.rules, "pickBtn")
    assertTrue(s.pendingEffects.any { it is RuntimeEffect.PickFile && it.mimeType == "text/plain" })

    s = WorkshopRuntime.onObjectTapped(s, p.rules, "expBtn")
    assertTrue(s.pendingEffects.any { it is RuntimeEffect.ExportFile && it.fileName == "out.txt" && it.content == "hello" })

    s = WorkshopRuntime.onFilePicked(s, p.rules, "files", "notes.txt", 42L, "hello world")
    assertEquals("notes.txt", s.kvStore["lastFile"])
    assertEquals("notes.txt", s.variables["loadedName"])
    assertTrue(s.pendingEffects.any { it is RuntimeEffect.SaveKv && it.key == "lastFile" && it.value == "notes.txt" })
  }

  @Test fun timerTickCustomEventAndTouchPad() {
    val timer = WorkshopObject(
      id = "t1",
      name = "Ticker",
      kind = ObjectKind.TIMER,
      properties = defaultPropertiesFor(ObjectKind.TIMER, "Ticker") +
        ("intervalMs" to PropertyValue.NumberVal(200.0)) +
        ("repeat" to PropertyValue.BoolVal(true)) +
        ("running" to PropertyValue.BoolVal(false)),
    )
    val pad = WorkshopObject(id = "pad", name = "Pad", kind = ObjectKind.TOUCH_PAD)
    val rules = listOf(
      WorkshopRule(
        trigger = EventTrigger.ON_TAP,
        sourceObjectId = "start",
        actions = listOf(ActionStep(type = ActionType.START_TIMER, targetId = "t1")),
      ),
      WorkshopRule(
        trigger = EventTrigger.ON_TIMER_TICK,
        sourceObjectId = "t1",
        actions = listOf(ActionStep(type = ActionType.EMIT_EVENT, expression = "\"pulse\"", secondaryExpr = "\"ping\"")),
      ),
      WorkshopRule(
        trigger = EventTrigger.ON_CUSTOM_EVENT,
        behaviorName = "pulse",
        actions = listOf(
          ActionStep(type = ActionType.SET_VARIABLE, targetId = "ticks", expression = "ticks + 1"),
          ActionStep(type = ActionType.SET_VARIABLE, targetId = "lastPayload", expression = "eventPayload"),
        ),
      ),
      WorkshopRule(
        trigger = EventTrigger.ON_VALUE_CHANGE,
        sourceObjectId = "pad",
        actions = listOf(ActionStep(type = ActionType.SET_VARIABLE, targetId = "dir", expression = "pad.direction")),
      ),
    )
    val p = baseProject().copy(
      objects = listOf(timer, pad),
      variables = listOf(
        WorkshopVariable(name = "ticks", initialValue = "0"),
        WorkshopVariable(name = "lastPayload", initialValue = ""),
        WorkshopVariable(name = "dir", initialValue = "center"),
      ),
      rules = rules,
    )
    var s = WorkshopRuntime.startProject(p)
    s = WorkshopRuntime.onObjectTapped(s, p.rules, "start")
    s = WorkshopRuntime.stepFrame(s, p.rules, 0.25f, 480f)
    assertEquals("1", s.variables["ticks"])
    assertEquals("ping", s.variables["lastPayload"])

    s = WorkshopRuntime.onTouchPadChange(s, p.rules, "pad", 1.0, 0.0, "right", true)
    assertEquals("right", s.variables["dir"])
    assertEquals(1.0, s.objects.first { it.id == "pad" }.properties["dx"]?.asDouble(0.0) ?: 0.0, 0.01)
  }

  @Test fun serializerEmitsV6OnlyWhenNeededAndPreservesV5() {
    val v1Project = baseProject().copy(
      objects = listOf(WorkshopObject(id = "lbl", name = "Title", kind = ObjectKind.LABEL)),
    )
    assertTrue(ProjectSerializer.toJson(v1Project).contains("\"formatVersion\": 1"))

    val v5Project = baseProject().copy(
      objects = listOf(WorkshopObject(id = "lbl", name = "Title", kind = ObjectKind.LABEL)),
      variables = listOf(WorkshopVariable(name = "savedScore", initialValue = "0", persistent = true)),
    )
    assertTrue(ProjectSerializer.toJson(v5Project).contains("\"formatVersion\": 5"))

    val v6Project = baseProject().copy(
      objects = listOf(
        WorkshopObject(id = "mp", name = "Audio", kind = ObjectKind.MEDIA_PLAYER),
        WorkshopObject(id = "tm", name = "Clock", kind = ObjectKind.TIMER),
        WorkshopObject(id = "tp", name = "D-Pad", kind = ObjectKind.TOUCH_PAD),
        WorkshopObject(id = "hc", name = "API", kind = ObjectKind.HTTP_CLIENT),
        WorkshopObject(id = "fs", name = "Store", kind = ObjectKind.FILE_STORE),
        WorkshopObject(id = "im", name = "Art", kind = ObjectKind.IMAGE),
      ),
      rules = listOf(
        WorkshopRule(
          trigger = EventTrigger.ON_CUSTOM_EVENT,
          sourceObjectId = "ready",
          actions = listOf(ActionStep(type = ActionType.EMIT_EVENT, targetId = "done", expression = "\"ok\"")),
        )
      ),
    )
    val json = ProjectSerializer.toJson(v6Project)
    assertTrue(json.contains("\"formatVersion\": 6"))
    val restored = ProjectSerializer.fromJson(json)
    assertEquals(v6Project, restored)
  }

  @Test fun capabilityRegistryCoversAllActionTypes() {
    assertEquals(ActionType.entries.toSet(), CapabilityRegistry.actions.map { it.id }.toSet())
  }

  @Test fun expressionEvaluatorSupportsKvEscapedQuotesAndObjectGeometry() {
    val sprite = WorkshopObject(
      id = "box",
      name = "Box",
      kind = ObjectKind.SPRITE,
      widthFraction = 0.25f,
      heightDp = 80f,
      rotationDegrees = 45f,
    )
    val base = RuntimeState.fromProject(baseProject().copy(objects = listOf(sprite)))
      .copy(kvStore = mapOf("theme" to "midnight"))
    val ctx = base.toEvalContext()

    assertEquals("midnight", ExpressionEvaluator.evaluateString("""kv("theme", "light")""", ctx))
    assertEquals("light", ExpressionEvaluator.evaluateString("""kvget("missing", "light")""", ctx))
    assertEquals("Ada \"Lovelace\"", ExpressionEvaluator.evaluateString(""""Ada \"Lovelace\""""", ctx))
    assertEquals(0.25, ExpressionEvaluator.evaluateNumber("box.width", ctx), 0.001)
    assertEquals(80.0, ExpressionEvaluator.evaluateNumber("box.height", ctx), 0.001)
    assertEquals(45.0, ExpressionEvaluator.evaluateNumber("box.rotation", ctx), 0.001)
  }

  @Test fun applyDrawingQuickActionHandlesToolUndoRedoAndClear() {
    val canvas = WorkshopObject(
      id = "pad",
      name = "Pad",
      kind = ObjectKind.DRAWING_SURFACE,
      properties = defaultPropertiesFor(ObjectKind.DRAWING_SURFACE, "Pad"),
    )
    val p = baseProject().copy(objects = listOf(canvas))
    var s = WorkshopRuntime.startProject(p)

    // Tool switch updates brushTool
    s = WorkshopRuntime.applyDrawingQuickAction(s, "pad", "tool", "circle")
    assertEquals("circle", s.objects.first { it.id == "pad" }.properties["brushTool"]?.asString())

    // Undo / redo / clear on empty doc are safe no-ops
    s = WorkshopRuntime.applyDrawingQuickAction(s, "pad", "undo", "")
    s = WorkshopRuntime.applyDrawingQuickAction(s, "pad", "redo", "")
    s = WorkshopRuntime.applyDrawingQuickAction(s, "pad", "clear", "")
    assertTrue(s.drawings["pad"]?.visibleStrokes().orEmpty().isEmpty())

    // Seed a stroke and verify undo -> redo -> clear
    val withStroke = DrawingDocument().begin(DrawingPoint(0.1, 0.1), "violet", 4.0).append(DrawingPoint(0.4, 0.4)).end()
    s = s.copy(drawings = s.drawings + ("pad" to withStroke))
    s = WorkshopRuntime.applyDrawingQuickAction(s, "pad", "undo", "")
    assertEquals(0, s.drawings["pad"]?.visibleStrokes()?.size)
    s = WorkshopRuntime.applyDrawingQuickAction(s, "pad", "redo", "")
    assertEquals(1, s.drawings["pad"]?.visibleStrokes()?.size)
    s = WorkshopRuntime.applyDrawingQuickAction(s, "pad", "clear", "")
    assertEquals(0, s.drawings["pad"]?.visibleStrokes()?.size)
  }

  @Test fun stepFrameAdvancesRotationSpeed() {
    val spinner = WorkshopObject(
      id = "spin",
      name = "Spinner",
      kind = ObjectKind.SPRITE,
      rotationDegrees = 10f,
      properties = defaultPropertiesFor(ObjectKind.SPRITE, "Spinner") +
        ("rotationSpeed" to PropertyValue.NumberVal(180.0)),
    )
    val p = baseProject().copy(objects = listOf(spinner))
    var s = WorkshopRuntime.startProject(p)
    s = WorkshopRuntime.stepFrame(s, p.rules, 0.5f, 480f)
    assertEquals(100f, s.objects.first { it.id == "spin" }.rotationDegrees, 0.01f)
  }
}
