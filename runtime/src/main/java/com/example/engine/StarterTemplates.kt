package com.example.engine

/**
 * Curated starter projects and blank project constructors demonstrating how Applications,
 * Databases, Games, and Documents are all expressions of the exact same unified model.
 */
object StarterTemplates {

  fun initialSeedProjects(): List<WorkshopProject> =
    listOf(
      createApplicationStarter(),
      createDatabaseStarter(),
      createGameStarter(),
      createDocumentStarter(),
    )

  fun createBlank(name: String, lens: ProjectLens) = WorkshopProject(
    name=name, lens=lens, description="Blank ${lens.label.lowercase()} workspace",
    fullScreen=true,
  )

  /**
   * 1. APPLICATION STARTER: "Quick Log"
   * Directly implements the canonical visual programming flow:
   *   When Save button is tapped -> Create a database record (Name = Name field, Date = Current date)
   *   -> Display "Record saved"
   */
  fun createApplicationStarter(customName: String = "Quick Log"): WorkshopProject {
    val tblId = "tbl_entries"
    val titleId = "obj_app_title"
    val nameInputId = "obj_name_field"
    val noteInputId = "obj_note_field"
    val saveBtnId = "obj_save_btn"
    val countLblId = "obj_count_lbl"
    val listId = "obj_entries_list"

    return WorkshopProject(
      name = customName,
      lens = ProjectLens.APPLICATION,
      description = "Capture records locally with instant validation and live summary.",
      tables =
        listOf(
          DataTypeSchema(
            id = tblId,
            name = "Entries",
            fields =
              listOf(
                DataField(id = "f_name", name = "Name", type = FieldType.TEXT),
                DataField(id = "f_note", name = "Note", type = FieldType.TEXT),
                DataField(id = "f_date", name = "Date", type = FieldType.DATE),
              ),
          )
        ),
      records =
        listOf(
          DataRecord(
            tableId = tblId,
            values = mapOf("Name" to "Morning Sketch", "Note" to "Wireframe idea", "Date" to "2026-12-10"),
          ),
          DataRecord(
            tableId = tblId,
            values = mapOf("Name" to "Field Notes", "Note" to "Offline test", "Date" to "2026-12-11"),
          ),
        ),
      objects =
        listOf(
          WorkshopObject(
            id = titleId,
            name = "Header",
            kind = ObjectKind.HEADING,
            x = 0.06f,
            y = 0.03f,
            widthFraction = 0.88f,
            heightDp = 44f,
            properties =
              mapOf(
                "text" to PropertyValue.TextVal("Quick Field Logger"),
                "color" to PropertyValue.ColorVal("violet"),
              ),
          ),
          WorkshopObject(
            id = nameInputId,
            name = "Name field",
            kind = ObjectKind.TEXT_INPUT,
            x = 0.06f,
            y = 0.13f,
            widthFraction = 0.88f,
            heightDp = 62f,
            properties =
              mapOf(
                "label" to PropertyValue.TextVal("Name"),
                "placeholder" to PropertyValue.TextVal("What happened?"),
                "value" to PropertyValue.TextVal(""),
                "color" to PropertyValue.ColorVal("slate"),
              ),
          ),
          WorkshopObject(
            id = noteInputId,
            name = "Note field",
            kind = ObjectKind.TEXT_INPUT,
            x = 0.06f,
            y = 0.27f,
            widthFraction = 0.88f,
            heightDp = 62f,
            properties =
              mapOf(
                "label" to PropertyValue.TextVal("Note"),
                "placeholder" to PropertyValue.TextVal("Optional detail..."),
                "value" to PropertyValue.TextVal(""),
                "color" to PropertyValue.ColorVal("slate"),
              ),
          ),
          WorkshopObject(
            id = saveBtnId,
            name = "Save button",
            kind = ObjectKind.BUTTON,
            x = 0.06f,
            y = 0.42f,
            widthFraction = 0.44f,
            heightDp = 48f,
            properties =
              mapOf(
                "text" to PropertyValue.TextVal("Save"),
                "color" to PropertyValue.ColorVal("violet"),
              ),
          ),
          WorkshopObject(
            id = countLblId,
            name = "Entry Counter",
            kind = ObjectKind.FORMULA_BLOCK,
            x = 0.53f,
            y = 0.41f,
            widthFraction = 0.41f,
            heightDp = 52f,
            properties =
              mapOf(
                "label" to PropertyValue.TextVal("Total"),
                "formula" to PropertyValue.TextVal("=count(Entries)"),
                "color" to PropertyValue.ColorVal("cyan"),
              ),
          ),
          WorkshopObject(
            id = listId,
            name = "Saved Records",
            kind = ObjectKind.RECORD_LIST,
            x = 0.06f,
            y = 0.54f,
            widthFraction = 0.88f,
            heightDp = 200f,
            properties =
              mapOf(
                "title" to PropertyValue.TextVal("Entries"),
                "tableId" to PropertyValue.TextVal(tblId),
                "color" to PropertyValue.ColorVal("cyan"),
              ),
          ),
        ),
      relationships =
        listOf(
          DataRelationship(
            name = "Counter reads Entries",
            kind = RelationshipKind.PROPERTY_BINDING,
            sourceId = tblId,
            sourceDetail = "Entries (count)",
            targetId = countLblId,
            targetDetail = "Entry Counter.formula",
          ),
          DataRelationship(
            name = "List displays Entries",
            kind = RelationshipKind.PROPERTY_BINDING,
            sourceId = tblId,
            sourceDetail = "Entries table",
            targetId = listId,
            targetDetail = "Saved Records.tableId",
          ),
        ),
      rules =
        listOf(
          WorkshopRule(
            trigger = EventTrigger.ON_TAP,
            sourceObjectId = saveBtnId,
            condition =
              RuleCondition(
                leftExpr = "Name field.value",
                op = ConditionOp.IS_NOT_EMPTY,
              ),
            actions =
              listOf(
                ActionStep(
                  type = ActionType.CREATE_RECORD,
                  targetId = tblId,
                  fieldMappings =
                    mapOf(
                      "Name" to "Name field.value",
                      "Note" to "Note field.value",
                      "Date" to "Current date",
                    ),
                ),
                ActionStep(type = ActionType.CLEAR_INPUT, targetId = nameInputId),
                ActionStep(type = ActionType.CLEAR_INPUT, targetId = noteInputId),
                ActionStep(
                  type = ActionType.PLAY_TONE,
                  expression = "659.25",
                  secondaryExpr = "120",
                ),
                ActionStep(
                  type = ActionType.SHOW_MESSAGE,
                  expression = "\"Record saved\"",
                ),
              ),
          )
        ),
    )
  }

  /**
   * 2. DATABASE STARTER: "Studio Inventory"
   * Relational database with linked Categories & Assets tables + interactive quick-add interface.
   */
  fun createDatabaseStarter(customName: String = "Studio Inventory"): WorkshopProject {
    val catTblId = "tbl_categories"
    val assetTblId = "tbl_assets"
    val itemInputId = "obj_asset_name"
    val qtySliderId = "obj_asset_qty"
    val addBtnId = "obj_add_asset"
    val totalFormulaId = "obj_total_units"
    val listId = "obj_assets_list"

    return WorkshopProject(
      name = customName,
      lens = ProjectLens.DATABASE,
      description = "Relational tables linking Assets to Categories with live rollups.",
      tables =
        listOf(
          DataTypeSchema(
            id = catTblId,
            name = "Categories",
            fields =
              listOf(
                DataField(name = "Title", type = FieldType.TEXT),
                DataField(name = "Zone", type = FieldType.TEXT),
              ),
          ),
          DataTypeSchema(
            id = assetTblId,
            name = "Assets",
            fields =
              listOf(
                DataField(name = "Item", type = FieldType.TEXT),
                DataField(name = "Qty", type = FieldType.NUMBER),
                DataField(
                  name = "Category",
                  type = FieldType.REFERENCE,
                  targetTableId = catTblId,
                ),
              ),
          ),
        ),
      records =
        listOf(
          DataRecord(
            id = "rec_cat_1",
            tableId = catTblId,
            values = mapOf("Title" to "Audio Gear", "Zone" to "Shelf A"),
          ),
          DataRecord(
            id = "rec_cat_2",
            tableId = catTblId,
            values = mapOf("Title" to "Optics", "Zone" to "Cabinet B"),
          ),
          DataRecord(
            tableId = assetTblId,
            values = mapOf("Item" to "Field Recorder", "Qty" to "2", "Category" to "Audio Gear"),
          ),
          DataRecord(
            tableId = assetTblId,
            values = mapOf("Item" to "50mm Prime Lens", "Qty" to "3", "Category" to "Optics"),
          ),
        ),
      relationships =
        listOf(
          DataRelationship(
            name = "Assets -> Categories",
            kind = RelationshipKind.TABLE_LINK,
            sourceId = assetTblId,
            sourceDetail = "Assets.Category",
            targetId = catTblId,
            targetDetail = "Categories",
          ),
          DataRelationship(
            name = "Total Units Rollup",
            kind = RelationshipKind.PROPERTY_BINDING,
            sourceId = assetTblId,
            sourceDetail = "Assets.Qty (sum)",
            targetId = totalFormulaId,
            targetDetail = "Total Units.formula",
          ),
        ),
      objects =
        listOf(
          WorkshopObject(
            id = itemInputId,
            name = "Item field",
            kind = ObjectKind.TEXT_INPUT,
            x = 0.06f,
            y = 0.04f,
            widthFraction = 0.88f,
            heightDp = 62f,
            properties =
              mapOf(
                "label" to PropertyValue.TextVal("Asset Name"),
                "placeholder" to PropertyValue.TextVal("e.g. Tripod Mount"),
                "value" to PropertyValue.TextVal(""),
                "color" to PropertyValue.ColorVal("slate"),
              ),
          ),
          WorkshopObject(
            id = qtySliderId,
            name = "Quantity",
            kind = ObjectKind.SLIDER,
            x = 0.06f,
            y = 0.18f,
            widthFraction = 0.88f,
            heightDp = 68f,
            properties =
              mapOf(
                "label" to PropertyValue.TextVal("Quantity"),
                "value" to PropertyValue.NumberVal(1.0),
                "min" to PropertyValue.NumberVal(1.0),
                "max" to PropertyValue.NumberVal(20.0),
                "color" to PropertyValue.ColorVal("cyan"),
              ),
          ),
          WorkshopObject(
            id = addBtnId,
            name = "Add Asset",
            kind = ObjectKind.BUTTON,
            x = 0.06f,
            y = 0.34f,
            widthFraction = 0.44f,
            heightDp = 48f,
            properties =
              mapOf(
                "text" to PropertyValue.TextVal("Add Asset"),
                "color" to PropertyValue.ColorVal("cyan"),
              ),
          ),
          WorkshopObject(
            id = totalFormulaId,
            name = "Total Units",
            kind = ObjectKind.FORMULA_BLOCK,
            x = 0.53f,
            y = 0.33f,
            widthFraction = 0.41f,
            heightDp = 52f,
            properties =
              mapOf(
                "label" to PropertyValue.TextVal("Total Qty"),
                "formula" to PropertyValue.TextVal("=sum(Assets.Qty)"),
                "color" to PropertyValue.ColorVal("mint"),
              ),
          ),
          WorkshopObject(
            id = listId,
            name = "Assets Table",
            kind = ObjectKind.RECORD_LIST,
            x = 0.06f,
            y = 0.47f,
            widthFraction = 0.88f,
            heightDp = 220f,
            properties =
              mapOf(
                "title" to PropertyValue.TextVal("Assets"),
                "tableId" to PropertyValue.TextVal(assetTblId),
                "color" to PropertyValue.ColorVal("cyan"),
              ),
          ),
        ),
      rules =
        listOf(
          WorkshopRule(
            trigger = EventTrigger.ON_TAP,
            sourceObjectId = addBtnId,
            condition = RuleCondition("Item field.value", ConditionOp.IS_NOT_EMPTY),
            actions =
              listOf(
                ActionStep(
                  type = ActionType.CREATE_RECORD,
                  targetId = assetTblId,
                  fieldMappings =
                    mapOf(
                      "Item" to "Item field.value",
                      "Qty" to "Quantity.value",
                      "Category" to "\"Audio Gear\"",
                    ),
                ),
                ActionStep(type = ActionType.CLEAR_INPUT, targetId = itemInputId),
                ActionStep(type = ActionType.SHOW_MESSAGE, expression = "\"Asset added\""),
              ),
          )
        ),
    )
  }

  /**
   * 3. GAME STARTER: "Orb Collector"
   * 2D world with draggable Player orb, moving Star collectible, bouncing Hazard block,
   * live Scoreboard, collision rules, and offline synthesized chimes.
   */
  fun createGameStarter(customName: String = "Orb Collector"): WorkshopProject {
    val scoreId = "obj_game_score"
    val playerId = "obj_player"
    val starId = "obj_star"
    val hazardId = "obj_hazard"
    val resetBtnId = "obj_reset_btn"
    val scoresTblId = "tbl_highscores"

    return WorkshopProject(
      name = customName,
      lens = ProjectLens.GAME,
      description = "Drag the Player orb to collect bouncing Stars and avoid the Hazard.",
      tables =
        listOf(
          DataTypeSchema(
            id = scoresTblId,
            name = "Runs",
            fields =
              listOf(
                DataField(name = "Score", type = FieldType.NUMBER),
                DataField(name = "Date", type = FieldType.DATE),
              ),
          )
        ),
      objects =
        listOf(
          WorkshopObject(
            id = scoreId,
            name = "Score",
            kind = ObjectKind.SCOREBOARD,
            x = 0.05f,
            y = 0.03f,
            widthFraction = 0.42f,
            heightDp = 48f,
            properties =
              mapOf(
                "label" to PropertyValue.TextVal("Score"),
                "value" to PropertyValue.NumberVal(0.0),
                "color" to PropertyValue.ColorVal("amber"),
              ),
          ),
          WorkshopObject(
            id = resetBtnId,
            name = "Save Run",
            kind = ObjectKind.BUTTON,
            x = 0.53f,
            y = 0.03f,
            widthFraction = 0.42f,
            heightDp = 48f,
            properties =
              mapOf(
                "text" to PropertyValue.TextVal("Log Score"),
                "color" to PropertyValue.ColorVal("violet"),
              ),
          ),
          WorkshopObject(
            id = playerId,
            name = "Player",
            kind = ObjectKind.SPRITE,
            x = 0.42f,
            y = 0.65f,
            widthFraction = 0.16f,
            heightDp = 56f,
            properties =
              mapOf(
                "shape" to PropertyValue.TextVal("orb"),
                "color" to PropertyValue.ColorVal("mint"),
                "vx" to PropertyValue.NumberVal(0.0),
                "vy" to PropertyValue.NumberVal(0.0),
                "draggable" to PropertyValue.BoolVal(true),
              ),
          ),
          WorkshopObject(
            id = starId,
            name = "Star",
            kind = ObjectKind.SPRITE,
            x = 0.18f,
            y = 0.24f,
            widthFraction = 0.15f,
            heightDp = 52f,
            properties =
              mapOf(
                "shape" to PropertyValue.TextVal("star"),
                "color" to PropertyValue.ColorVal("amber"),
                "vx" to PropertyValue.NumberVal(0.26),
                "vy" to PropertyValue.NumberVal(0.18),
                "draggable" to PropertyValue.BoolVal(false),
              ),
          ),
          WorkshopObject(
            id = hazardId,
            name = "Hazard",
            kind = ObjectKind.OBSTACLE,
            x = 0.66f,
            y = 0.36f,
            widthFraction = 0.22f,
            heightDp = 44f,
            properties =
              mapOf(
                "shape" to PropertyValue.TextVal("block"),
                "color" to PropertyValue.ColorVal("coral"),
                "vx" to PropertyValue.NumberVal(-0.22),
                "vy" to PropertyValue.NumberVal(0.16),
              ),
          ),
        ),
      rules =
        listOf(
          WorkshopRule(
            trigger = EventTrigger.ON_COLLISION,
            sourceObjectId = playerId,
            secondaryObjectId = starId,
            actions =
              listOf(
                ActionStep(
                  type = ActionType.INCREMENT_PROPERTY,
                  targetId = scoreId,
                  propertyKey = "value",
                  expression = "10",
                ),
                ActionStep(
                  type = ActionType.MOVE_OBJECT,
                  targetId = starId,
                  expression = "random(-0.5, 0.5)",
                  secondaryExpr = "random(-0.35, 0.35)",
                ),
                ActionStep(
                  type = ActionType.PLAY_TONE,
                  expression = "783.99",
                  secondaryExpr = "110",
                ),
                ActionStep(type = ActionType.SHOW_MESSAGE, expression = "\"+10 Star!\""),
              ),
          ),
          WorkshopRule(
            trigger = EventTrigger.ON_COLLISION,
            sourceObjectId = playerId,
            secondaryObjectId = hazardId,
            actions =
              listOf(
                ActionStep(
                  type = ActionType.SET_PROPERTY,
                  targetId = scoreId,
                  propertyKey = "value",
                  expression = "0",
                ),
                ActionStep(
                  type = ActionType.PLAY_TONE,
                  expression = "220",
                  secondaryExpr = "220",
                ),
                ActionStep(type = ActionType.SHOW_MESSAGE, expression = "\"Hit Hazard! Score reset\""),
              ),
          ),
          WorkshopRule(
            trigger = EventTrigger.ON_TAP,
            sourceObjectId = resetBtnId,
            actions =
              listOf(
                ActionStep(
                  type = ActionType.CREATE_RECORD,
                  targetId = scoresTblId,
                  fieldMappings =
                    mapOf("Score" to "Score.value", "Date" to "Current date"),
                ),
                ActionStep(type = ActionType.SHOW_MESSAGE, expression = "\"Run logged\""),
              ),
          ),
        ),
    )
  }

  /**
   * 4. DOCUMENT STARTER: "Field Trip Brief"
   * Living interactive publication combining prose, sliders, live formula blocks, and expense table.
   */
  fun createDocumentStarter(customName: String = "Field Trip Brief"): WorkshopProject {
    val expTblId = "tbl_expenses"
    val headingId = "obj_doc_heading"
    val introId = "obj_doc_intro"
    val daysSliderId = "obj_days_slider"
    val dailySliderId = "obj_daily_slider"
    val planFormulaId = "obj_planned_formula"
    val spentFormulaId = "obj_spent_formula"

    return WorkshopProject(
      name = customName,
      lens = ProjectLens.DOCUMENT,
      description = "Living brief with interactive assumptions and live budget formulas.",
      tables =
        listOf(
          DataTypeSchema(
            id = expTblId,
            name = "Expenses",
            fields =
              listOf(
                DataField(name = "Item", type = FieldType.TEXT),
                DataField(name = "Amount", type = FieldType.NUMBER),
              ),
          )
        ),
      records =
        listOf(
          DataRecord(tableId = expTblId, values = mapOf("Item" to "Rail Pass", "Amount" to "140")),
          DataRecord(tableId = expTblId, values = mapOf("Item" to "Camp Gear", "Amount" to "95")),
        ),
      relationships =
        listOf(
          DataRelationship(
            name = "Planned Budget Formula",
            kind = RelationshipKind.PROPERTY_BINDING,
            sourceId = daysSliderId,
            sourceDetail = "Days * Daily Cap",
            targetId = planFormulaId,
            targetDetail = "Planned Total.formula",
          ),
          DataRelationship(
            name = "Actual Spend Rollup",
            kind = RelationshipKind.PROPERTY_BINDING,
            sourceId = expTblId,
            sourceDetail = "Expenses.Amount (sum)",
            targetId = spentFormulaId,
            targetDetail = "Logged Spend.formula",
          ),
        ),
      objects =
        listOf(
          WorkshopObject(
            id = headingId,
            name = "Brief Title",
            kind = ObjectKind.HEADING,
            x = 0.06f,
            y = 0.03f,
            widthFraction = 0.88f,
            heightDp = 44f,
            properties =
              mapOf(
                "text" to PropertyValue.TextVal("Autumn Field Expedition"),
                "color" to PropertyValue.ColorVal("violet"),
              ),
          ),
          WorkshopObject(
            id = introId,
            name = "Overview",
            kind = ObjectKind.PARAGRAPH,
            x = 0.06f,
            y = 0.12f,
            widthFraction = 0.88f,
            heightDp = 92f,
            properties =
              mapOf(
                "text" to
                  PropertyValue.TextVal(
                    "Adjust the trip duration and daily allowance below. Every calculation updates live from both your sliders and logged expense records."
                  ),
                "color" to PropertyValue.ColorVal("slate"),
              ),
          ),
          WorkshopObject(
            id = daysSliderId,
            name = "Days",
            kind = ObjectKind.SLIDER,
            x = 0.06f,
            y = 0.30f,
            widthFraction = 0.88f,
            heightDp = 68f,
            properties =
              mapOf(
                "label" to PropertyValue.TextVal("Trip Days"),
                "value" to PropertyValue.NumberVal(4.0),
                "min" to PropertyValue.NumberVal(1.0),
                "max" to PropertyValue.NumberVal(14.0),
                "color" to PropertyValue.ColorVal("violet"),
              ),
          ),
          WorkshopObject(
            id = dailySliderId,
            name = "Daily Cap",
            kind = ObjectKind.SLIDER,
            x = 0.06f,
            y = 0.44f,
            widthFraction = 0.88f,
            heightDp = 68f,
            properties =
              mapOf(
                "label" to PropertyValue.TextVal("Daily Allowance ($)"),
                "value" to PropertyValue.NumberVal(75.0),
                "min" to PropertyValue.NumberVal(20.0),
                "max" to PropertyValue.NumberVal(250.0),
                "color" to PropertyValue.ColorVal("cyan"),
              ),
          ),
          WorkshopObject(
            id = planFormulaId,
            name = "Planned Total",
            kind = ObjectKind.FORMULA_BLOCK,
            x = 0.06f,
            y = 0.60f,
            widthFraction = 0.42f,
            heightDp = 66f,
            properties =
              mapOf(
                "label" to PropertyValue.TextVal("Planned ($)"),
                "formula" to PropertyValue.TextVal("=Days.value * Daily Cap.value"),
                "color" to PropertyValue.ColorVal("mint"),
              ),
          ),
          WorkshopObject(
            id = spentFormulaId,
            name = "Logged Spend",
            kind = ObjectKind.FORMULA_BLOCK,
            x = 0.52f,
            y = 0.60f,
            widthFraction = 0.42f,
            heightDp = 66f,
            properties =
              mapOf(
                "label" to PropertyValue.TextVal("Logged ($)"),
                "formula" to PropertyValue.TextVal("=sum(Expenses.Amount)"),
                "color" to PropertyValue.ColorVal("amber"),
              ),
          ),
          WorkshopObject(
            id = "obj_doc_expenses_list",
            name = "Expenses List",
            kind = ObjectKind.RECORD_LIST,
            x = 0.06f,
            y = 0.75f,
            widthFraction = 0.88f,
            heightDp = 140f,
            properties =
              mapOf(
                "title" to PropertyValue.TextVal("Expenses"),
                "tableId" to PropertyValue.TextVal(expTblId),
                "color" to PropertyValue.ColorVal("cyan"),
              ),
          ),
        ),
    )
  }
}
