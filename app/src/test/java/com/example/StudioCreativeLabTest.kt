package com.example

import com.example.data.CreativeProjectEntity
import com.example.data.CreativeProjectStatuses
import com.example.data.CreativeProjectTypes
import com.example.ui.studio.AiMagicTool
import com.example.ui.studio.StudioCustomRecipe
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StudioCreativeLabTest {

    @Test
    fun aiMagicCatalogHasAll15ToolsWithUniqueIds() {
        val tools = AiMagicTool.entries
        assertEquals(15, tools.size)
        val uniqueIds = tools.map { it.id }.toSet()
        assertEquals(15, uniqueIds.size)
    }

    @Test
    fun creativeProjectDefaultsAndRecipeRoundTripAreValid() {
        val project = CreativeProjectEntity(
            title = "Portrait Enhance",
            type = CreativeProjectTypes.AI,
            sourcePhotoPath = "/storage/emulated/0/DCIM/photo.jpg",
            toolName = "AI Photo Enhance"
        )
        assertEquals(CreativeProjectStatuses.SAVED, project.status)

        val recipe = StudioCustomRecipe(
            id = "test_preset_1",
            name = "Aurora Dusk",
            exposure = 0.2f,
            contrast = 1.15f,
            saturation = 1.1f,
            temperature = 12f
        )
        val restored = StudioCustomRecipe.deserialize(recipe.serialize())
        assertNotNull(restored)
        assertEquals("Aurora Dusk", restored!!.name)
        assertEquals(0.2f, restored.exposure, 0.001f)
        assertEquals(1.15f, restored.contrast, 0.001f)
    }
}
