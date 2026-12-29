package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.engine.DataTypeSchema
import com.example.engine.FieldType
import com.example.engine.WorkshopProject
import com.example.ui.theme.WorkshopBorder
import com.example.ui.theme.WorkshopCard
import com.example.ui.theme.WorkshopCardElevated
import com.example.ui.theme.WorkshopCoral
import com.example.ui.theme.WorkshopCyan
import com.example.ui.theme.WorkshopMint
import com.example.ui.theme.WorkshopSurface
import com.example.ui.theme.WorkshopTextSecondary
import com.example.ui.theme.WorkshopViolet

@Composable
fun ConnectStageView(
  project: WorkshopProject,
  onAddTable: (String) -> Unit,
  onAddField: (String, String, FieldType, String?) -> Unit,
  onDeleteTable: (String) -> Unit,
  onAddRecord: (String, Map<String, String>) -> Unit,
  onDeleteRecord: (String) -> Unit,
  onAddBinding: (String, String, String, String) -> Unit,
  onDeleteRelationship: (String) -> Unit,
) {
  var showAddTableDialog by remember { mutableStateOf(false) }
  var addFieldForTable by remember { mutableStateOf<DataTypeSchema?>(null) }
  var addRecordForTable by remember { mutableStateOf<DataTypeSchema?>(null) }
  var showAddBindingDialog by remember { mutableStateOf(false) }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    // Section 1: Data Types & Relational Tables
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Outlined.TableChart, null, tint = WorkshopCyan, modifier = Modifier.size(20.dp))
          Spacer(Modifier.width(8.dp))
          Text("Data Types & Records", style = MaterialTheme.typography.titleMedium)
        }
        OutlinedButton(
          onClick = { showAddTableDialog = true },
          modifier = Modifier.testTag("add_table_button"),
        ) {
          Icon(Icons.Outlined.Add, null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text("New Type")
        }
      }
    }

    if (project.tables.isEmpty()) {
      item {
        Surface(
          color = WorkshopCard,
          shape = RoundedCornerShape(14.dp),
          border = BorderStroke(1.dp, WorkshopBorder),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            "No custom data types yet. Tap \"New Type\" to store structured information locally.",
            style = MaterialTheme.typography.bodySmall,
            color = WorkshopTextSecondary,
            modifier = Modifier.padding(16.dp),
          )
        }
      }
    } else {
      items(project.tables, key = { it.id }) { table ->
        val tableRecords = project.records.filter { it.tableId == table.id }
        Surface(
          color = WorkshopCard,
          shape = RoundedCornerShape(16.dp),
          border = BorderStroke(1.dp, WorkshopBorder),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column {
                Text(table.name, style = MaterialTheme.typography.titleMedium, color = WorkshopCyan)
                Text(
                  "${table.fields.size} fields · ${tableRecords.size} records",
                  style = MaterialTheme.typography.labelSmall,
                  color = WorkshopTextSecondary,
                )
              }
              Row {
                TextButton(onClick = { addFieldForTable = table }) { Text("+ Field") }
                TextButton(onClick = { addRecordForTable = table }) { Text("+ Row") }
                IconButton(onClick = { onDeleteTable(table.id) }) {
                  Icon(Icons.Outlined.DeleteOutline, "Delete table", tint = WorkshopCoral)
                }
              }
            }

            // Schema fields chips
            Row(
              modifier = Modifier.horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              table.fields.forEach { fld ->
                val targetName =
                  if (fld.type == FieldType.REFERENCE && fld.targetTableId != null) {
                    " -> " + (project.tables.firstOrNull { it.id == fld.targetTableId }?.name ?: "?")
                  } else ""
                Surface(
                  color = WorkshopCardElevated,
                  shape = RoundedCornerShape(8.dp),
                  border = BorderStroke(1.dp, WorkshopBorder),
                ) {
                  Text(
                    "${fld.name}: ${fld.type.label}$targetName",
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                  )
                }
              }
            }

            // Preview rows
            if (tableRecords.isNotEmpty()) {
              HorizontalDivider(color = WorkshopBorder)
              tableRecords.take(6).forEach { rec ->
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Text(
                    rec.values.entries.joinToString(" · ") { "${it.key}: ${it.value}" },
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f),
                  )
                  IconButton(onClick = { onDeleteRecord(rec.id) }, modifier = Modifier.size(32.dp)) {
                    Icon(
                      Icons.Outlined.DeleteOutline,
                      "Delete record",
                      tint = WorkshopTextSecondary,
                      modifier = Modifier.size(16.dp),
                    )
                  }
                }
              }
            }
          }
        }
      }
    }

    item { HorizontalDivider(color = WorkshopBorder) }

    // Section 2: Relationships & Property Bindings
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Outlined.Link, null, tint = WorkshopViolet, modifier = Modifier.size(20.dp))
          Spacer(Modifier.width(8.dp))
          Text("Relationships & Bindings", style = MaterialTheme.typography.titleMedium)
        }
        OutlinedButton(
          onClick = { showAddBindingDialog = true },
          enabled = project.objects.isNotEmpty(),
          modifier = Modifier.testTag("add_binding_button"),
        ) {
          Icon(Icons.Outlined.Add, null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text("Connect")
        }
      }
    }

    if (project.relationships.isEmpty()) {
      item {
        Surface(
          color = WorkshopCard,
          shape = RoundedCornerShape(14.dp),
          border = BorderStroke(1.dp, WorkshopBorder),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            "Connect objects to formulas or link data types together using \"Connect\" or a Link field.",
            style = MaterialTheme.typography.bodySmall,
            color = WorkshopTextSecondary,
            modifier = Modifier.padding(16.dp),
          )
        }
      }
    } else {
      items(project.relationships, key = { it.id }) { rel ->
        Surface(
          color = WorkshopCard,
          shape = RoundedCornerShape(14.dp),
          border = BorderStroke(1.dp, WorkshopBorder),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(rel.kind.label, style = MaterialTheme.typography.labelSmall, color = WorkshopMint)
              Text(
                "${rel.sourceDetail}  →  ${rel.targetDetail}",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
              )
            }
            IconButton(onClick = { onDeleteRelationship(rel.id) }) {
              Icon(Icons.Outlined.DeleteOutline, "Remove relationship", tint = WorkshopCoral)
            }
          }
        }
      }
    }

    item { Spacer(Modifier.height(24.dp)) }
  }

  if (showAddTableDialog) {
    var tableName by remember { mutableStateOf("") }
    AlertDialog(
      onDismissRequest = { showAddTableDialog = false },
      containerColor = WorkshopSurface,
      title = { Text("New Data Type") },
      text = {
        OutlinedTextField(
          value = tableName,
          onValueChange = { tableName = it },
          label = { Text("Type name (e.g. Tasks, Inventory)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
      },
      confirmButton = {
        Button(
          onClick = {
            onAddTable(tableName)
            showAddTableDialog = false
          }
        ) { Text("Create") }
      },
      dismissButton = { OutlinedButton(onClick = { showAddTableDialog = false }) { Text("Cancel") } },
    )
  }

  addFieldForTable?.let { tbl ->
    var fieldName by remember { mutableStateOf("") }
    var selectedType by remember { mutableStateOf(FieldType.TEXT) }
    var targetTableId by remember { mutableStateOf(project.tables.firstOrNull { it.id != tbl.id }?.id) }

    AlertDialog(
      onDismissRequest = { addFieldForTable = null },
      containerColor = WorkshopSurface,
      title = { Text("Add Field to ${tbl.name}") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          OutlinedTextField(
            value = fieldName,
            onValueChange = { fieldName = it },
            label = { Text("Field name") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          Text("Field Type", style = MaterialTheme.typography.labelSmall, color = WorkshopTextSecondary)
          Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            FieldType.entries.forEach { ft ->
              FilterChip(
                selected = selectedType == ft,
                onClick = { selectedType = ft },
                label = { Text(ft.label) },
              )
            }
          }
          if (selectedType == FieldType.REFERENCE) {
            val others = project.tables.filter { it.id != tbl.id }
            if (others.isEmpty()) {
              Text(
                "Create another Data Type first to link to it.",
                style = MaterialTheme.typography.bodySmall,
                color = WorkshopCoral,
              )
            } else {
              Text("Target Table", style = MaterialTheme.typography.labelSmall)
              Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                others.forEach { other ->
                  FilterChip(
                    selected = targetTableId == other.id,
                    onClick = { targetTableId = other.id },
                    label = { Text(other.name) },
                  )
                }
              }
            }
          }
        }
      },
      confirmButton = {
        Button(
          onClick = {
            onAddField(tbl.id, fieldName, selectedType, if (selectedType == FieldType.REFERENCE) targetTableId else null)
            addFieldForTable = null
          }
        ) { Text("Add Field") }
      },
      dismissButton = { OutlinedButton(onClick = { addFieldForTable = null }) { Text("Cancel") } },
    )
  }

  addRecordForTable?.let { tbl ->
    val fieldMap = remember(tbl.id) { mutableStateMapOf<String, String>() }
    AlertDialog(
      onDismissRequest = { addRecordForTable = null },
      containerColor = WorkshopSurface,
      title = { Text("New ${tbl.name} Row") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          tbl.fields.forEach { fld ->
            OutlinedTextField(
              value = fieldMap[fld.name] ?: "",
              onValueChange = { fieldMap[fld.name] = it },
              label = { Text("${fld.name} (${fld.type.label})") },
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
            )
          }
        }
      },
      confirmButton = {
        Button(
          onClick = {
            onAddRecord(tbl.id, tbl.fields.associate { it.name to (fieldMap[it.name] ?: "") })
            addRecordForTable = null
          }
        ) { Text("Save Row") }
      },
      dismissButton = { OutlinedButton(onClick = { addRecordForTable = null }) { Text("Cancel") } },
    )
  }

  if(showAddBindingDialog) BindingEditorDialog(project,onDismiss={showAddBindingDialog=false},onAddBinding=onAddBinding)
}

@Composable
fun BindingEditorDialog(project:WorkshopProject,initialTarget:String?=null,onDismiss:()->Unit,onAddBinding:(String,String,String,String)->Unit) {
    var selectedObjId by remember { mutableStateOf(initialTarget ?: project.objects.firstOrNull()?.id ?: "") }
    var targetProp by remember { mutableStateOf("formula") }
    var formulaExpr by remember {
      mutableStateOf(
        project.tables.firstOrNull()?.let { "=count(${it.name})" } ?: "=1 + 1"
      )
    }

    AlertDialog(
      onDismissRequest = { onDismiss() },
      containerColor = WorkshopSurface,
      title = { Text("Connect Property to Formula") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text("Target Object", style = MaterialTheme.typography.labelSmall, color = WorkshopTextSecondary)
          Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            project.objects.forEach { obj ->
              FilterChip(
                selected = selectedObjId == obj.id,
                onClick = { selectedObjId = obj.id },
                label = { Text(obj.name) },
              )
            }
          }
          Text("Target Property", style = MaterialTheme.typography.labelSmall, color = WorkshopTextSecondary)
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("formula", "text", "value").forEach { prop ->
              FilterChip(
                selected = targetProp == prop,
                onClick = { targetProp = prop },
                label = { Text(prop) },
              )
            }
          }
          VisualExpressionField(project,formulaExpr,{formulaExpr=it},"Binding expression")
          if (project.tables.isNotEmpty()) {
            val tbl = project.tables.first()
            Text(
              "Quick chips:",
              style = MaterialTheme.typography.labelSmall,
              color = WorkshopTextSecondary,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              Surface(
                color = WorkshopCardElevated,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.clickable { formulaExpr = "=count(${tbl.name})" },
              ) {
                Text(
                  "=count(${tbl.name})",
                  style = MaterialTheme.typography.labelSmall,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                )
              }
            }
          }
        }
      },
      confirmButton = {
        Button(
          onClick = {
            if (selectedObjId.isNotEmpty()) {
              onAddBinding(formulaExpr, selectedObjId, targetProp, formulaExpr)
            }
            onDismiss()
          }
        ) { Text("Connect") }
      },
      dismissButton = { OutlinedButton(onClick = { onDismiss() }) { Text("Cancel") } },
    )
  }
