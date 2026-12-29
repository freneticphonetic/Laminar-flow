package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Article
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.source.SourceProject
import com.example.data.WorkshopSettings
import com.example.engine.ProjectLens
import com.example.engine.WorkshopProject
import com.example.ui.theme.WorkshopBg
import com.example.ui.theme.WorkshopBorder
import com.example.ui.theme.WorkshopCard
import com.example.ui.theme.WorkshopCardElevated
import com.example.ui.theme.WorkshopSurface
import com.example.ui.theme.WorkshopTextMuted
import com.example.ui.theme.WorkshopTextSecondary
import com.example.ui.theme.WorkshopViolet
import com.example.ui.theme.accentColorForLens

@Composable
fun WorkshopHomeScreen(
  projects: List<WorkshopProject>,
  sourceProjects: List<SourceProject> = emptyList(),
  onOpenSource: (SourceProject) -> Unit = {},
  settings: WorkshopSettings,
  onOpenProject: (String, Boolean) -> Unit,
  onCreateProject: (String, ProjectLens, Boolean) -> Unit,
  onDuplicateProject: (WorkshopProject) -> Unit,
  onDeleteProject: (String) -> Unit,
  onImportJson: () -> Unit,
  onToggleGridSnap: () -> Unit,
  onToggleSound: () -> Unit,
  onToggleHints: () -> Unit,
) {
  var createLensDialog by remember { mutableStateOf<ProjectLens?>(null) }
  var showSettingsDialog by remember { mutableStateOf(false) }

  Scaffold(containerColor = WorkshopBg) { innerPadding ->
    Box(
      modifier = Modifier.fillMaxSize().padding(innerPadding),
      contentAlignment = Alignment.TopCenter,
    ) {
      LazyColumn(
        modifier = Modifier.fillMaxSize().widthIn(max = 640.dp),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        // Header matching conceptual Workshop screen
        item {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              WorkshopMark(modifier = Modifier.size(28.dp))
              Spacer(Modifier.width(12.dp))
              Text(
                text = "Workshop",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
              )

            }
            IconButton(
              onClick = { showSettingsDialog = true },
              modifier = Modifier.testTag("settings_button"),
            ) {
              Icon(
                imageVector = Icons.Outlined.Settings,
                contentDescription = "Workshop settings and guide",
                tint = WorkshopTextSecondary,
              )
            }
          }
        }

        item {
          Text(
            text = "What would you like to create?",
            style = MaterialTheme.typography.bodyLarge,
            color = WorkshopTextSecondary,
          )
        }

        // 2x2 Creation Matrix
        item {
          Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              CreationLensTile(
                lens = ProjectLens.APPLICATION,
                icon = Icons.Outlined.Smartphone,
                modifier = Modifier.weight(1f).testTag("create_application_tile"),
                onClick = { createLensDialog = ProjectLens.APPLICATION },
              )
              CreationLensTile(
                lens = ProjectLens.DATABASE,
                icon = Icons.Outlined.Storage,
                modifier = Modifier.weight(1f).testTag("create_database_tile"),
                onClick = { createLensDialog = ProjectLens.DATABASE },
              )
            }
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              CreationLensTile(
                lens = ProjectLens.GAME,
                icon = Icons.Outlined.SportsEsports,
                modifier = Modifier.weight(1f).testTag("create_game_tile"),
                onClick = { createLensDialog = ProjectLens.GAME },
              )
              CreationLensTile(
                lens = ProjectLens.DOCUMENT,
                icon = Icons.Outlined.Article,
                modifier = Modifier.weight(1f).testTag("create_document_tile"),
                onClick = { createLensDialog = ProjectLens.DOCUMENT },
              )
            }
          }
        }

        item {
          HorizontalDivider(color = WorkshopBorder, thickness = 1.dp)
        }

        // My projects header
        item {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(
                imageVector = Icons.Outlined.FolderOpen,
                contentDescription = null,
                tint = WorkshopTextSecondary,
                modifier = Modifier.size(20.dp),
              )
              Spacer(Modifier.width(10.dp))
              Text(
                text = "My projects",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
              )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
              IconButton(
                onClick = onImportJson,
                modifier = Modifier.testTag("import_project_button"),
              ) {
                Icon(
                  imageVector = Icons.Outlined.FileOpen,
                  contentDescription = "Import project file",
                  tint = WorkshopTextSecondary,
                )
              }
              IconButton(
                onClick = { createLensDialog = ProjectLens.APPLICATION },
                modifier = Modifier.testTag("new_project_plus_button"),
              ) {
                Icon(
                  imageVector = Icons.Outlined.Add,
                  contentDescription = "Create new project",
                  tint = WorkshopViolet,
                )
              }
            }
          }
        }

        if (projects.isEmpty() && sourceProjects.isEmpty()) {
          item {
            Surface(
              color = WorkshopCard,
              shape = RoundedCornerShape(16.dp),
              border = BorderStroke(1.dp, WorkshopBorder),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
              ) {
                Text(
                  text = "No projects yet",
                  style = MaterialTheme.typography.titleMedium,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                  text = "Choose any creation lens above to assemble your first tool, database, game, or document.",
                  style = MaterialTheme.typography.bodyMedium,
                  color = WorkshopTextSecondary,
                )
              }
            }
          }
        } else {
          items(projects, key = { it.id }) { project ->
            ProjectRowCard(
              project = project,
              onEdit = { onOpenProject(project.id, false) },
              onRun = { onOpenProject(project.id, true) },
              onDuplicate = { onDuplicateProject(project) },
              onDelete = { onDeleteProject(project.id) },
            )
          }
        }
        items(sourceProjects, key = { "source_" + it.id }) { project ->
          Surface(Modifier.fillMaxWidth().clickable { onOpenSource(project) }, shape = RoundedCornerShape(16.dp), color = WorkshopCard, border = BorderStroke(1.dp,WorkshopBorder)) {
            Row(Modifier.padding(16.dp),verticalAlignment = Alignment.CenterVertically) {
              Icon(Icons.Outlined.FileOpen, null, tint = WorkshopViolet); Spacer(Modifier.width(12.dp))
              Column(Modifier.weight(1f)) { Text(project.name, style = MaterialTheme.typography.titleMedium); Text("Android source repository", style=MaterialTheme.typography.labelSmall,color=WorkshopTextSecondary) }
              Text("Open",color=WorkshopViolet)
            }
          }
        }



      }
    }
  }

  createLensDialog?.let { lens ->
    CreateProjectDialog(
      lens = lens,
      onDismiss = { createLensDialog = null },
      onConfirm = { name, useStarter ->
        createLensDialog = null
        onCreateProject(name, lens, useStarter)
      },
    )
  }

  if (showSettingsDialog) {
    WorkshopSettingsDialog(
      settings = settings,
      onDismiss = { showSettingsDialog = false },
      onToggleGridSnap = onToggleGridSnap,
      onToggleSound = onToggleSound,
      onToggleHints = onToggleHints,
    )
  }
}

@Composable
fun WorkshopMark(modifier: Modifier = Modifier) {
  Canvas(modifier = modifier) {
    val w = size.width
    val h = size.height
    val tile = w * 0.38f
    val gap = w * 0.10f
    val radius = CornerRadius(w * 0.09f, w * 0.09f)
    // Top-left
    drawRoundRect(
      color = WorkshopViolet,
      topLeft = Offset(0f, h * 0.14f),
      size = Size(tile, tile),
      cornerRadius = radius,
    )
    // Bottom-left
    drawRoundRect(
      color = WorkshopViolet.copy(alpha = 0.78f),
      topLeft = Offset(0f, h * 0.14f + tile + gap),
      size = Size(tile, tile),
      cornerRadius = radius,
    )
    // Bottom-right
    drawRoundRect(
      color = WorkshopViolet,
      topLeft = Offset(tile + gap, h * 0.14f + tile + gap),
      size = Size(tile, tile),
      cornerRadius = radius,
    )
    // Top-right tilted creative block
    val cx = tile + gap + tile * 0.56f
    val cy = h * 0.14f + tile * 0.35f
    rotate(degrees = 18f, pivot = Offset(cx, cy)) {
      drawRoundRect(
        color = Color(0xFFE3CCFF),
        topLeft = Offset(cx - tile * 0.45f, cy - tile * 0.45f),
        size = Size(tile * 0.9f, tile * 0.9f),
        cornerRadius = radius,
      )
    }
  }
}

@Composable
private fun CreationLensTile(
  lens: ProjectLens,
  icon: ImageVector,
  modifier: Modifier = Modifier,
  onClick: () -> Unit,
) {
  Surface(
    modifier = modifier.heightIn(min = 154.dp).clip(RoundedCornerShape(18.dp)).clickable(onClick = onClick),
    color = WorkshopCard,
    shape = RoundedCornerShape(18.dp),
    border = BorderStroke(1.dp, WorkshopBorder),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Icon(icon, contentDescription = null, tint = WorkshopViolet, modifier = Modifier.size(30.dp))
      Text(lens.label, style = MaterialTheme.typography.titleLarge)
      Text(lens.subtitle, style = MaterialTheme.typography.bodyMedium, color = WorkshopTextSecondary)
    }
  }
}

@Composable
private fun ProjectRowCard(
  project: WorkshopProject,
  onEdit: () -> Unit,
  onRun: () -> Unit,
  onDuplicate: () -> Unit,
  onDelete: () -> Unit,
) {
  val accent = WorkshopViolet
  val lensIcon =
    when (project.lens) {
      ProjectLens.APPLICATION -> Icons.Outlined.Smartphone
      ProjectLens.DATABASE -> Icons.Outlined.Storage
      ProjectLens.GAME -> Icons.Outlined.SportsEsports
      ProjectLens.DOCUMENT -> Icons.Outlined.Article
    }
  var menuExpanded by remember { mutableStateOf(false) }

  Surface(
    modifier =
      Modifier.fillMaxWidth()
        .clip(RoundedCornerShape(16.dp))
        .clickable(onClick = onEdit)
        .testTag("project_card_${project.id}"),
    color = WorkshopCard,
    shape = RoundedCornerShape(16.dp),
    border = BorderStroke(1.dp, WorkshopBorder),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(
        modifier =
          Modifier.size(42.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(accent.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = lensIcon,
          contentDescription = project.lens.label,
          tint = accent,
          modifier = Modifier.size(22.dp),
        )
      }
      Spacer(Modifier.width(12.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = project.name,
          style = MaterialTheme.typography.titleMedium,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(2.dp))
        Text(
          text =
            project.lens.label,
          style = MaterialTheme.typography.labelSmall,
          color = WorkshopTextSecondary,
        )
      }
      Surface(
        modifier =
          Modifier.clip(CircleShape)
            .clickable(onClick = onRun)
            .testTag("run_project_${project.id}"),
        color = accent.copy(alpha = 0.18f),
        shape = CircleShape,
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            imageVector = Icons.Outlined.PlayArrow,
            contentDescription = "Run ${project.name}",
            tint = accent,
            modifier = Modifier.size(16.dp),
          )
          Spacer(Modifier.width(3.dp))
          Text(
            text = "Run",
            style = MaterialTheme.typography.labelLarge,
            color = accent,
          )
        }
      }
      Box {
        IconButton(onClick = { menuExpanded = true }) {
          Text(
            text = "⋮",
            style = MaterialTheme.typography.titleMedium,
            color = WorkshopTextSecondary,
          )
        }
        DropdownMenu(
          expanded = menuExpanded,
          onDismissRequest = { menuExpanded = false },
        ) {
          DropdownMenuItem(
            text = { Text("Duplicate") },
            leadingIcon = { Icon(Icons.Outlined.ContentCopy, null) },
            onClick = {
              menuExpanded = false
              onDuplicate()
            },
          )
          DropdownMenuItem(
            text = { Text("Delete") },
            leadingIcon = { Icon(Icons.Outlined.DeleteOutline, null) },
            onClick = {
              menuExpanded = false
              onDelete()
            },
          )
        }
      }
    }
  }
}

@Composable
private fun CreateProjectDialog(
  lens: ProjectLens,
  onDismiss: () -> Unit,
  onConfirm: (String, Boolean) -> Unit,
) {
  var name by remember { mutableStateOf("My ${lens.label.dropLast(1)}") }
  var useStarter by remember { mutableStateOf(false) }

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = WorkshopSurface,
    title = { Text("Create ${lens.label.dropLast(1)}") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
          text =
            "All Workshop creations share the same Objects, Properties, Events, Actions & Relationships.",
          style = MaterialTheme.typography.bodySmall,
          color = WorkshopTextSecondary,
        )
        OutlinedTextField(
          value = name,
          onValueChange = { name = it },
          label = { Text("Project name") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("new_project_name_input"),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Surface(
            modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable { useStarter = true },
            color = if (useStarter) WorkshopViolet.copy(alpha = 0.2f) else WorkshopCard,
            border = BorderStroke(1.dp, if (useStarter) WorkshopViolet else WorkshopBorder),
            shape = RoundedCornerShape(12.dp),
          ) {
            Column(modifier = Modifier.padding(10.dp)) {
              Text("Starter", fontWeight = FontWeight.SemiBold)
              Text(
                "Working example",
                style = MaterialTheme.typography.bodySmall,
                color = WorkshopTextSecondary,
              )
            }
          }
          Surface(
            modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable { useStarter = false },
            color = if (!useStarter) WorkshopViolet.copy(alpha = 0.2f) else WorkshopCard,
            border = BorderStroke(1.dp, if (!useStarter) WorkshopViolet else WorkshopBorder),
            shape = RoundedCornerShape(12.dp),
          ) {
            Column(modifier = Modifier.padding(10.dp)) {
              Text("Blank", fontWeight = FontWeight.SemiBold)
              Text(
                "Start from scratch",
                style = MaterialTheme.typography.bodySmall,
                color = WorkshopTextSecondary,
              )
            }
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = { onConfirm(name, useStarter) },
        colors = ButtonDefaults.buttonColors(containerColor = WorkshopViolet),
        modifier = Modifier.testTag("confirm_create_project_button"),
      ) {
        Text("Create")
      }
    },
    dismissButton = {
      OutlinedButton(onClick = onDismiss) { Text("Cancel") }
    },
  )
}

@Composable
private fun WorkshopSettingsDialog(
  settings: WorkshopSettings,
  onDismiss: () -> Unit,
  onToggleGridSnap: () -> Unit,
  onToggleSound: () -> Unit,
  onToggleHints: () -> Unit,
) {
  var about by remember { mutableStateOf(false) }
  if(about) { WorkshopAboutDialog(onDismiss={about=false}); return }
  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = WorkshopSurface,
    title = { Text("Settings") },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text("Snap to canvas grid", style = MaterialTheme.typography.titleMedium)
            Text(
              "Align dragged objects cleanly",
              style = MaterialTheme.typography.bodySmall,
              color = WorkshopTextSecondary,
            )
          }
          Switch(checked = settings.gridSnap, onCheckedChange = { onToggleGridSnap() })
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text("Synthesized chimes", style = MaterialTheme.typography.titleMedium)
            Text(
              "Play offline PCM tones on actions",
              style = MaterialTheme.typography.bodySmall,
              color = WorkshopTextSecondary,
            )
          }
          Switch(checked = settings.soundEffects, onCheckedChange = { onToggleSound() })
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text("Stage learning hints", style = MaterialTheme.typography.titleMedium)
            Text(
              "Show 01–04 guidance banners",
              style = MaterialTheme.typography.bodySmall,
              color = WorkshopTextSecondary,
            )
          }
          Switch(checked = settings.showLearningHints, onCheckedChange = { onToggleHints() })
        }

        HorizontalDivider(color=WorkshopBorder)
        TextButton(onClick={about=true}) { Text("About Workshop") }
      }
    },
    confirmButton = {
      TextButton(onClick = onDismiss) { Text("Done") }
    },
  )
}
