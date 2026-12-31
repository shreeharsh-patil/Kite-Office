package com.kiteoffice.core.design

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CompletableDeferred

/** Reads text out with the phone's own voice. */
class ReadAloud(private val context: Context) {
    enum class End { FINISHED, STOPPED, NO_VOICE }

    var speaking by mutableStateOf(false)
        private set
    private var voice: TextToSpeech? = null
    private var ready: CompletableDeferred<Boolean>? = null
    private var now: CompletableDeferred<End>? = null

    /** Speaks and returns when the last word was said, or when [stop] was called. */
    suspend fun say(text: String): End {
        val lines = pieces(text)
        if (lines.isEmpty()) return End.FINISHED
        now?.complete(End.STOPPED)
        val mine = CompletableDeferred<End>(); now = mine
        speaking = true
        try {
            val opened = ready ?: CompletableDeferred<Boolean>().also { d -> ready = d; voice = TextToSpeech(context.applicationContext) { d.complete(it == TextToSpeech.SUCCESS) } }
            val tts = voice
            if (!opened.await() || tts == null) { voice?.shutdown(); voice = null; ready = null; return End.NO_VOICE }
            if (mine.isCompleted) return mine.await()
            // Prefer a voice that works on the phone itself, so that the text does not leave it.
            runCatching { if (tts.voice?.isNetworkConnectionRequired == true) tts.voices.firstOrNull { !it.isNetworkConnectionRequired && it.locale.language == tts.voice.locale.language }?.let { tts.voice = it } }
            tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(id: String?) = Unit
                override fun onDone(id: String?) { if (id == "${lines.lastIndex}") mine.complete(End.FINISHED) }
                @Deprecated("Deprecated in Java") override fun onError(id: String?) { mine.complete(End.NO_VOICE) }
            })
            lines.forEachIndexed { i, line -> tts.speak(line, if (i == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD, null, "$i") }
            return mine.await()
        } finally {
            if (now === mine) { speaking = false; now = null; if (!mine.isCompleted) voice?.stop() }
        }
    }

    fun stop() { now?.complete(End.STOPPED); voice?.stop(); speaking = false }
    fun close() { stop(); voice?.shutdown(); voice = null; ready = null }

    /** A voice takes a limited length at a time, so long text is cut after a sentence or at least between words. */
    private fun pieces(text: String): List<String> {
        val most = minOf(TextToSpeech.getMaxSpeechInputLength() - 1, 1500)
        val out = ArrayList<String>()
        for (part in text.split('\n')) {
            var left = part.trim()
            while (left.length > most) {
                val head = left.take(most)
                val cut = head.lastIndexOfAny(charArrayOf('.', '!', '?')).takeIf { it > most / 3 } ?: head.lastIndexOf(' ').takeIf { it > 0 } ?: (most - 1)
                out += left.take(cut + 1); left = left.drop(cut + 1).trim()
            }
            if (left.isNotEmpty()) out += left
        }
        return out
    }
}
