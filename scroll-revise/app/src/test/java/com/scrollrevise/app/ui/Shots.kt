package com.scrollrevise.app.ui

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import org.junit.rules.TestRule
import java.io.File

/** Draws the whole screen into a PNG in app/build/shots/ (Robolectric's native graphics), to look at. */
fun AndroidComposeTestRule<out TestRule, out ComponentActivity>.shot(name: String) {
    waitForIdle()
    val v = activity.window.decorView
    val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
    v.draw(android.graphics.Canvas(bmp))
    File("build/shots").mkdirs()
    File("build/shots/$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
}
