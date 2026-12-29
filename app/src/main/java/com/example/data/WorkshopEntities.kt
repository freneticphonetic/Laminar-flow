package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "projects")
data class ProjectEntity(
  @PrimaryKey val id: String,
  val name: String,
  val lensName: String,
  val jsonPayload: String,
  val updatedAt: Long,
)

@Entity(tableName = "reusable_components")
data class ReusableComponentEntity(
  @PrimaryKey val id: String,
  val name: String,
  val categoryName: String,
  val jsonPayload: String,
  val createdAt: Long,
)
