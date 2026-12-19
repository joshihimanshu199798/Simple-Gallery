package com.example.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Persistent record for Studio 2.0 Creative Lab projects, drafts, AI creations,
 * collages, designs, and exported images. Stored in Room v6 via non-destructive MIGRATION_5_6.
 */
@Entity(
    tableName = "creative_projects",
    indices = [
        Index(value = ["updatedAt"]),
        Index(value = ["type"]),
        Index(value = ["status"])
    ]
)
data class CreativeProjectEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    /** EDIT, AI, DESIGN, COLLAGE, BATCH, EXPORT */
    val type: String,
    val sourcePhotoPath: String,
    val outputPhotoPath: String = "",
    val recipeJson: String = "",
    /** DRAFT, SAVED, EXPORTED */
    val status: String = "SAVED",
    val toolName: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

object CreativeProjectTypes {
    const val EDIT = "EDIT"
    const val AI = "AI"
    const val DESIGN = "DESIGN"
    const val COLLAGE = "COLLAGE"
    const val BATCH = "BATCH"
    const val EXPORT = "EXPORT"
}

object CreativeProjectStatuses {
    const val DRAFT = "DRAFT"
    const val SAVED = "SAVED"
    const val EXPORTED = "EXPORTED"
}
