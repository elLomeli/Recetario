package com.example.recetario.baselineprofile

import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val TARGET_PACKAGE = "com.example.recetario"
private const val SAMPLE_PREFIX = "Receta de muestra"
private const val SAMPLE_COUNT = 16
private const val WAIT_MS = 5_000L
private const val SNACKBAR_WAIT_MS = 15_000L
private const val COOKBOOK = "Mi recetario"
private const val TURNS = 6
private const val SWIPE_STEPS = 20

@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {

    @get:Rule
    val rule = BaselineProfileRule()

    @Test
    fun startupAndCookbook() = rule.collect(packageName = TARGET_PACKAGE, includeInStartupProfile = true) {
        pressHome()
        device.setOrientationLandscape()
        startActivityAndWait()
        openCookbook()
        addSampleRecipesOnce()
        leafThroughTheBook()
    }

    private fun MacrobenchmarkScope.openCookbook() {
        device.wait(Until.findObject(By.text(COOKBOOK)), WAIT_MS).click()
        device.wait(Until.hasObject(By.text("Nueva receta")), WAIT_MS)
    }

    private fun MacrobenchmarkScope.addSampleRecipesOnce() {
        turnPage()
        if (device.wait(Until.hasObject(By.textStartsWith(SAMPLE_PREFIX)), WAIT_MS)) return
        repeat(SAMPLE_COUNT) { index ->
            device.wait(Until.findObject(By.text("Nueva receta")), WAIT_MS).click()
            device.wait(Until.findObject(By.clazz("android.widget.EditText")), WAIT_MS).text = "$SAMPLE_PREFIX ${index + 1}"
            device.findObject(By.text("Guardar")).click()
            device.wait(Until.hasObject(By.text("Receta guardada")), WAIT_MS)
            device.wait(Until.gone(By.text("Receta guardada")), SNACKBAR_WAIT_MS)
        }
    }

    private fun MacrobenchmarkScope.turnPage() {
        device.wait(Until.findObject(By.desc("Página siguiente")), WAIT_MS)?.click()
        device.waitForIdle()
    }

    private fun MacrobenchmarkScope.leafThroughTheBook() {
        device.wait(Until.findObject(By.text("Índice")), WAIT_MS)?.click()
        device.waitForIdle()
        repeat(TURNS) {
            device.swipe(device.displayWidth * 3 / 4, device.displayHeight / 2, device.displayWidth / 4, device.displayHeight / 2, SWIPE_STEPS)
            device.waitForIdle()
        }
        device.wait(Until.findObject(By.descStartsWith("Abrir $SAMPLE_PREFIX")), WAIT_MS)?.click()
        device.waitForIdle()
    }
}
