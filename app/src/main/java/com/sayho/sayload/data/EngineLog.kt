package com.sayho.sayload.data

import android.content.Context
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Small persistent log so a failure on the phone can be read from the app itself. */
object EngineLog {
    private val lines = ArrayDeque<String>()
    private var file: File? = null

    @Synchronized
    fun init(context: Context) {
        if (file != null) return
        val f = File(context.filesDir, "engine.log")
        file = f
        runCatching {
            if (f.exists() && f.length() > 400_000) f.delete()
            if (f.exists()) f.readLines().takeLast(200).forEach { lines.addLast(it) }
        }
    }

    @Synchronized
    fun add(tag: String, message: String) {
        val stamp = SimpleDateFormat("MM-dd HH:mm:ss", Locale.US).format(Date())
        val line = "$stamp [$tag] " + message.replace("\n", " | ").take(1500)
        lines.addLast(line)
        while (lines.size > 300) lines.removeFirst()
        runCatching { file?.appendText(line + "\n") }
        Log.i("SayLoad", line)
    }

    @Synchronized
    fun text(): String = lines.joinToString("\n")

    @Synchronized
    fun clear() {
        lines.clear()
        runCatching { file?.writeText("") }
    }

    fun stack(t: Throwable): String {
        val frames = t.stackTrace.take(6).joinToString(" < ") { it.className.substringAfterLast('.') + "." + it.methodName + ":" + it.lineNumber }
        val cause = t.cause?.let { " cause=" + it.javaClass.simpleName + ": " + (it.message ?: "") } ?: ""
        return t.javaClass.simpleName + ": " + (t.message ?: "") + cause + " @ " + frames
    }
}
