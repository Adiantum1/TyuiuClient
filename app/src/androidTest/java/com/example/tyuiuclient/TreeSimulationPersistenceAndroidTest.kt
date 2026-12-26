package com.example.tyuiuclient

import android.content.Context
import android.content.ContextWrapper
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.UUID
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TreeSimulationPersistenceAndroidTest {
    @get:Rule val rule = createComposeRule()

    @Test fun atomicStoreRejectsLateWriteAndRestoresController() {
        rule.setContent { MaterialTheme { androidx.compose.material3.Text("Tree world test") } }
        val real = InstrumentationRegistry.getInstrumentation().targetContext
        val dir = File(real.cacheDir, "tree-test-${UUID.randomUUID()}").apply { mkdirs() }
        val isolated = object : ContextWrapper(real) {
            override fun getFilesDir(): File = dir
            override fun getApplicationContext(): Context = this
        }
        try {
            val controller = TreeSimulationController(isolated)
            rule.runOnIdle {
                controller.ensureLoaded()
                repeat(100) { controller.step() }
                assertTrue(controller.saveNow())
                val previous = TreeCheckpointStore.capture(controller.world!!.snapshot())
                val restored = TreeSimulationController(isolated)
                restored.ensureLoaded()
                assertArrayEquals(controller.export(), restored.export())
                assertTrue(restored.reset())
                assertEquals(0L, restored.tick)
                // A background checkpoint queued before reset cannot resurrect the old world.
                assertTrue(TreeCheckpointStore.save(isolated, previous))
                assertArrayEquals(restored.export(), TreeWorldCodec.encode(TreeCheckpointStore.load(isolated)!!))
            }
        } finally { dir.deleteRecursively() }
    }

    @Test fun restartOnlyRunsAfterExplicitConfirmation() {
        var resets = 0
        rule.setContent { MaterialTheme { TreeGenomeControls(onExport = { byteArrayOf() }, onReset = { resets++; true }) } }
        rule.onNodeWithText("Скачать геном").assertExists()
        rule.onNodeWithText("Перезапустить симуляцию").performClick()
        rule.onNodeWithText("Отмена").performClick()
        rule.runOnIdle { assertEquals(0, resets) }
        rule.onNodeWithText("Перезапустить симуляцию").performClick()
        rule.onNodeWithText("Перезапустить", substring = false).performClick()
        rule.runOnIdle { assertEquals(1, resets) }
    }
}