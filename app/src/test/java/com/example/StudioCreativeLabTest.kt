package com.example

import com.example.data.CreativeProjectEntity
import com.example.data.CreativeProjectStatuses
import com.example.data.CreativeProjectTypes
import com.example.ui.studio.AiMagicTool
import com.example.ui.studio.DesignTemplate
import com.example.ui.studio.StudioCustomRecipe
import com.example.ui.studio.StudioSubScreen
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
    fun designStudioHasAll16TemplatesWithValidDimensions() {
        val templates = DesignTemplate.entries
        assertEquals(16, templates.size)
        val uniqueIds = templates.map { it.id }.toSet()
        assertEquals(16, uniqueIds.size)
        assertTrue(templates.all { it.outWidth >= 1080 && it.outHeight >= 1080 })
    }

    @Test
    fun studioSubScreensIncludeAllCoreCreativeLabDestinations() {
        val names = StudioSubScreen.entries.map { it.name }.toSet()
        assertTrue(names.contains("CREATIVE_LAB_HOME"))
        assertTrue(names.contains("AI_MAGIC"))
        assertTrue(names.contains("PHOTO_EDITOR"))
        assertTrue(names.contains("CREATE_DESIGN"))
        assertTrue(names.contains("BATCH_STUDIO"))
        assertTrue(names.contains("MY_CREATIONS"))
        assertTrue(names.contains("SMART_UTILITIES"))
        assertTrue(names.contains("PRIVATE_VAULT"))
        assertTrue(names.contains("RECYCLE_BIN"))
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
