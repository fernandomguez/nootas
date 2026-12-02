package com.fernandomguez.nootas.data.local

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Ubicación de las grabaciones: solo almacenamiento interno privado (`filesDir/recordings`). */
object RecordingStorage {

    private const val DIR_NAME = "recordings"

    fun newRecordingFile(context: Context): File {
        val dir = File(context.filesDir, DIR_NAME).apply { if (!exists()) mkdirs() }
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        return File(dir, "rec_$timestamp.m4a")
    }
}
