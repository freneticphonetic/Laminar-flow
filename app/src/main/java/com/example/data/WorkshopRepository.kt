package com.example.data

import android.content.Context
import androidx.room.withTransaction
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import com.example.engine.ProjectSerializer
import com.example.engine.ReusableComponent
import com.example.engine.StarterTemplates
import com.example.engine.ToneSynthesizer
import com.example.engine.WorkshopProject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.workshopPrefs by preferencesDataStore(name = "workshop_settings")

data class WorkshopSettings(
  val gridSnap: Boolean = true,
  val soundEffects: Boolean = true,
  val showLearningHints: Boolean = false,
)

class WorkshopRepository(private val context: Context, private val db: WorkshopDatabase) {
  private val dao = db.workshopDao()

  private val seededKey = booleanPreferencesKey("initial_examples_created")
  private val gridSnapKey = booleanPreferencesKey("grid_snap")
  private val soundEffectsKey = booleanPreferencesKey("sound_effects")
  private val showHintsKey = booleanPreferencesKey("show_learning_hints")

  val projectsFlow: Flow<List<WorkshopProject>> =
    dao.observeProjects().map { list ->
      list.mapNotNull { entity ->
        runCatching { ProjectSerializer.fromJson(entity.jsonPayload) }.getOrNull()
      }
    }

  val componentsFlow: Flow<List<ReusableComponent>> =
    dao.observeComponents().map { list ->
      list.mapNotNull { entity ->
        runCatching { ProjectSerializer.componentFromJson(entity.jsonPayload) }.getOrNull()
      }
    }

  val settingsFlow: Flow<WorkshopSettings> =
    context.workshopPrefs.data.map { prefs ->
      val sound = prefs[soundEffectsKey] ?: true
      ToneSynthesizer.enabled = sound
      WorkshopSettings(
        gridSnap = prefs[gridSnapKey] ?: true,
        soundEffects = sound,
        showLearningHints = prefs[showHintsKey] ?: false,
      )
    }

  suspend fun ensureSeeded() {
    context.workshopPrefs.edit { prefs ->
      if (prefs[seededKey] != true) {
        if (dao.countProjects() == 0) saveProject(StarterTemplates.createApplicationStarter())
        prefs[seededKey] = true
      }
    }
  }

  suspend fun saveProject(project: WorkshopProject) {
    val stamped = project.copy(updatedAt = System.currentTimeMillis())
    val entity =
      ProjectEntity(
        id = stamped.id,
        name = stamped.name,
        lensName = stamped.lens.name,
        jsonPayload = ProjectSerializer.toJson(stamped),
        updatedAt = stamped.updatedAt,
      )
    dao.upsertProject(entity)
  }

  suspend fun updateProject(projectId: String, transform: (WorkshopProject) -> WorkshopProject) {
    db.withTransaction {
      val stored = dao.getProjectById(projectId) ?: return@withTransaction
      saveProject(transform(ProjectSerializer.fromJson(stored.jsonPayload)))
    }
  }

  suspend fun deleteProject(projectId: String) {
    dao.deleteProjectById(projectId)
  }

  suspend fun saveReusableComponent(component: ReusableComponent) {
    val entity =
      ReusableComponentEntity(
        id = component.id,
        name = component.name,
        categoryName = component.category.name,
        jsonPayload = ProjectSerializer.componentToJson(component),
        createdAt = component.createdAt,
      )
    dao.upsertComponent(entity)
  }

  suspend fun deleteReusableComponent(componentId: String) {
    dao.deleteComponentById(componentId)
  }

  suspend fun updateSettings(transform: (WorkshopSettings) -> WorkshopSettings) {
    context.workshopPrefs.edit { prefs ->
      val current =
        WorkshopSettings(
          gridSnap = prefs[gridSnapKey] ?: true,
          soundEffects = prefs[soundEffectsKey] ?: true,
          showLearningHints = prefs[showHintsKey] ?: false,
        )
      val next = transform(current)
      prefs[gridSnapKey] = next.gridSnap
      prefs[soundEffectsKey] = next.soundEffects
      prefs[showHintsKey] = next.showLearningHints
      ToneSynthesizer.enabled = next.soundEffects
    }
  }
}
