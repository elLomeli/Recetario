package com.example.recetario.baselineprofile

import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val TARGET_PACKAGE = "com.example.recetario"
private const val SAMPLE_PREFIX = "Receta de muestra"
private const val SAMPLE_COUNT = 16
private const val WAIT_MS = 5_000L
private const val SNACKBAR_WAIT_MS = 15_000L
private const val OPEN_ATTEMPTS = 3

@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {

    @get:Rule
    val rule = BaselineProfileRule()

    @Test
    fun startupAndRecipeList() = rule.collect(packageName = TARGET_PACKAGE, includeInStartupProfile = true) {
        pressHome()
        device.setOrientationLandscape()
        startActivityAndWait()
        addSampleRecipesOnce()
        scrollRecipeList()
    }

    private fun MacrobenchmarkScope.addSampleRecipesOnce() {
        device.wait(Until.hasObject(By.text("Nueva receta")), WAIT_MS)
        if (device.hasObject(By.textStartsWith(SAMPLE_PREFIX))) return
        repeat(SAMPLE_COUNT) { index ->
            openWriteForm()
            device.wait(Until.findObject(By.clazz("android.widget.EditText")), WAIT_MS).text = "$SAMPLE_PREFIX ${index + 1}"
            device.findObject(By.text("Guardar")).click()
            device.wait(Until.hasObject(By.text("Receta guardada")), WAIT_MS)
            device.wait(Until.gone(By.text("Receta guardada")), SNACKBAR_WAIT_MS)
        }
    }

    private fun MacrobenchmarkScope.openWriteForm() {
        repeat(OPEN_ATTEMPTS) {
            device.wait(Until.findObject(By.text("Nueva receta")), WAIT_MS)?.click()
            device.wait(Until.findObject(By.text("Escribir")), WAIT_MS)?.let { write ->
                write.click()
                return
            }
        }
        error("No se abrió el menú de Nueva receta")
    }

    private fun MacrobenchmarkScope.scrollRecipeList() {
        val list = device.wait(Until.findObject(By.scrollable(true).hasDescendant(By.textStartsWith(SAMPLE_PREFIX))), WAIT_MS)
        list.setGestureMargin(device.displayWidth / 10)
        list.fling(Direction.DOWN)
        device.waitForIdle()
        list.fling(Direction.UP)
        device.waitForIdle()
        device.findObject(By.textStartsWith(SAMPLE_PREFIX)).click()
        device.waitForIdle()
    }
}
