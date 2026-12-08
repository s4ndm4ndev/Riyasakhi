package com.rhythmcoders.baselineprofile

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import androidx.test.uiautomator.UiDevice
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Records the code a rider's first minute uses: launch, (first run) pick a language and add a bike,
 * open Home, quick odometer entry, the bike screen and Documents. The result is bundled with the app so
 * Android pre-compiles exactly that code and the app starts faster.
 *
 * Run with an emulator or phone connected: ./gradlew :app:generateReleaseBaselineProfile
 */
@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {
    @get:Rule
    val rule = BaselineProfileRule()

    @Test
    fun generate() = rule.collect(packageName = TARGET_PACKAGE, includeInStartupProfile = true) {
        pressHome()
        startActivityAndWait()
        val ui = UiAutomatorHelper(device)

        // First launch only: language picker, then the four add-bike steps.
        ui.clickIfPresent("English")
        if (ui.waitFor("Add a bike", 3_000)) {
            ui.clickDescription("Add a bike") // the round button in the bottom bar
            ui.typeInto("Nickname", "Dio")
            ui.click("Next")
            ui.click("Scooter")
            ui.click("My model isn't listed")
            ui.typeInto("Odometer now (km)", "12000")
            device.pressBack() // hide the keyboard
            ui.click("Save bike")
            ui.clickIfPresent("Not now") // notification explanation, if shown
        }

        // Home (or straight into the only bike) and the odometer quick entry.
        ui.waitFor("Documents", 5_000)
        ui.clickDescription("Odometer")
        ui.typeInto("Odometer reading", "12100")
        ui.click("Save")
        ui.waitFor("Documents", 5_000)

        // A few more of the screens people open first.
        ui.clickIfPresent("Documents")
        ui.waitFor("Add a document", 3_000)
        device.pressBack()
        device.waitForIdle()
    }

    companion object {
        const val TARGET_PACKAGE = "com.rhythmcoders.riyasakhi"
    }
}

/** Tiny helpers so the journey reads like the steps a rider takes. */
private class UiAutomatorHelper(private val device: UiDevice) {
    fun waitFor(text: String, timeoutMs: Long = 4_000): Boolean =
        device.wait(Until.hasObject(By.text(text)), timeoutMs)

    fun click(text: String) {
        device.wait(Until.findObject(By.text(text)), 5_000)?.click()
        device.waitForIdle()
    }

    fun clickDescription(text: String) {
        device.wait(Until.findObject(By.desc(text)), 5_000)?.click()
        device.waitForIdle()
    }

    fun clickIfPresent(text: String) {
        device.findObject(By.text(text))?.click()
        device.waitForIdle()
    }

    /** Taps the field whose label is [label] and types [value]. */
    fun typeInto(label: String, value: String) {
        val field = device.wait(Until.findObject(By.text(label)), 5_000) ?: return
        field.click()
        device.waitForIdle()
        device.executeShellCommand("input text $value")
        device.waitForIdle()
    }
}
