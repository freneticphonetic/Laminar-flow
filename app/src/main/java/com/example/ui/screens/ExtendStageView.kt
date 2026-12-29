package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.engine.ProjectSerializer
import com.example.engine.ReusableComponent
import com.example.engine.WorkshopProject
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.WorkshopBorder
import com.example.ui.theme.WorkshopCard
import com.example.ui.theme.WorkshopCardElevated
import com.example.ui.theme.WorkshopCoral
import com.example.ui.theme.WorkshopCyan
import com.example.ui.theme.WorkshopMint
import com.example.ui.theme.WorkshopTextSecondary
import com.example.ui.theme.WorkshopViolet

@Composable
fun ExtendStageView(
  project: WorkshopProject,
  reusableComponents: List<ReusableComponent>,
  onApplyRawJson: (String) -> Boolean,
  onDeleteReusable: (String) -> Unit,
  onExportApk: () -> Unit,
  onExportJson: () -> Unit,
) {
  var showRawJson by remember { mutableStateOf(false) }
  var editableJson by remember(project.id, project.updatedAt) {
    mutableStateOf(ProjectSerializer.toJson(project))
  }
  val blueprintText = remember(project) { ProjectSerializer.toReadableBlueprint(project) }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    // Export & Independent Distribution
    item {
      Surface(
        color = WorkshopCard,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, WorkshopBorder),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text("Export & Distribute Independently", style = MaterialTheme.typography.titleMedium, color = WorkshopMint)
          Text(
            "Package and sign an independently installable Android APK directly on this device, or save the editable project as JSON.",
            style = MaterialTheme.typography.bodySmall,
            color = WorkshopTextSecondary,
          )
          Button(onClick = onExportApk, modifier = Modifier.fillMaxWidth().testTag("export_apk_button")) {
            Icon(Icons.Outlined.Download, null)
            Spacer(Modifier.width(8.dp))
            Text("Build & Export Android APK")
          }
          OutlinedButton(onClick = onExportJson, modifier = Modifier.fillMaxWidth().testTag("export_json_button")) {
            Icon(Icons.Outlined.Download, null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(8.dp))
            Text("Save editable project (JSON)")
          }
          Text(
            "Builds offline using the bundled runner template and signs with your device keystore.",
            style = MaterialTheme.typography.bodySmall,
            color = WorkshopTextSecondary,
          )
        }
      }
    }

    // Blueprint / Source Inspector
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Outlined.Code, null, tint = WorkshopViolet, modifier = Modifier.size(20.dp))
          Spacer(Modifier.width(8.dp))
          Text("Inspect & Extend Logic", style = MaterialTheme.typography.titleMedium)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          FilterChip(
            selected = !showRawJson,
            onClick = { showRawJson = false },
            label = { Text("Blueprint") },
          )
          FilterChip(
            selected = showRawJson,
            onClick = { showRawJson = true },
            label = { Text("JSON Source") },
          )
        }
      }
    }

    item {
      if (!showRawJson) {
        Surface(
          color = WorkshopCardElevated,
          shape = RoundedCornerShape(14.dp),
          border = BorderStroke(1.dp, WorkshopBorder),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            text = blueprintText,
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
            color = WorkshopCyan,
            modifier = Modifier.padding(14.dp),
          )
        }
      } else {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = editableJson,
            onValueChange = { editableJson = it },
            textStyle = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
            modifier = Modifier.fillMaxWidth().height(280.dp),
          )
          Button(
            onClick = { onApplyRawJson(editableJson) },
            modifier = Modifier.fillMaxWidth().testTag("apply_json_button"),
          ) {
            Text("Apply Source Changes")
          }
        }
      }
    }

    item { HorizontalDivider(color = WorkshopBorder) }

    // Reusable Components Library
    item {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Outlined.Bookmark, null, tint = WorkshopViolet, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text("Reusable Components Library", style = MaterialTheme.typography.titleMedium)
      }
    }

    if (reusableComponents.isEmpty()) {
      item {
        Text(
          "Select any object in 01 Assemble and tap the bookmark icon to save it here for reuse across projects.",
          style = MaterialTheme.typography.bodySmall,
          color = WorkshopTextSecondary,
        )
      }
    } else {
      items(reusableComponents, key = { it.id }) { comp ->
        Surface(
          color = WorkshopCard,
          shape = RoundedCornerShape(12.dp),
          border = BorderStroke(1.dp, WorkshopBorder),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(comp.name, style = MaterialTheme.typography.titleMedium)
              Text(
                "${comp.obj.kind.displayName} · ${comp.attachedRules.size} rules",
                style = MaterialTheme.typography.labelSmall,
                color = WorkshopTextSecondary,
              )
            }
            IconButton(onClick = { onDeleteReusable(comp.id) }) {
              Icon(Icons.Outlined.DeleteOutline, "Remove component", tint = WorkshopCoral)
            }
          }
        }
      }
    }

    item { Spacer(Modifier.height(24.dp)) }
  }
}
