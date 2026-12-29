package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface WorkshopDao {
  @Query("SELECT * FROM projects ORDER BY updatedAt DESC")
  fun observeProjects(): Flow<List<ProjectEntity>>

  @Query("SELECT COUNT(*) FROM projects")
  suspend fun countProjects(): Int

  @Query("SELECT * FROM projects WHERE id = :id LIMIT 1")
  suspend fun getProjectById(id: String): ProjectEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertProject(entity: ProjectEntity)

  @Query("DELETE FROM projects WHERE id = :id")
  suspend fun deleteProjectById(id: String)

  @Query("SELECT * FROM reusable_components ORDER BY createdAt DESC")
  fun observeComponents(): Flow<List<ReusableComponentEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertComponent(entity: ReusableComponentEntity)

  @Query("DELETE FROM reusable_components WHERE id = :id")
  suspend fun deleteComponentById(id: String)
}
