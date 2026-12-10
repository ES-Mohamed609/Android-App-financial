package com.esmohamed609.personalfinance.feature.activity

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import java.io.File

/** Draws a simple till receipt to a PNG and returns its `file:` URI, for screenshots. */
internal fun writeSampleReceipt(directory: File): String {
    val bitmap = Bitmap.createBitmap(600, 800, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawColor(Color.rgb(250, 248, 240))
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(40, 40, 40); textSize = 34f }
    canvas.drawText("CARREFOUR MAADI", 150f, 80f, paint)
    paint.textSize = 26f
    listOf("Milk 2L" to "64.50", "Bread" to "18.00", "Eggs x30" to "165.00", "Rice 5kg" to "120.00", "Tomatoes" to "53.25")
        .forEachIndexed { index, (name, price) ->
            val y = 180f + index * 60f
            canvas.drawText(name, 60f, y, paint)
            canvas.drawText(price, 440f, y, paint)
        }
    canvas.drawLine(60f, 520f, 540f, 520f, paint)
    paint.textSize = 32f
    canvas.drawText("TOTAL  EGP 420.75", 160f, 590f, paint)
    val file = File(directory, "receipt.png")
    file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    return Uri.fromFile(file).toString()
}
