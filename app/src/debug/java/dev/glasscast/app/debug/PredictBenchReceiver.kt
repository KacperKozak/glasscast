package dev.glasscast.app.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.util.Log
import dev.glasscast.app.GlassCastApp
import dev.glasscast.app.core.ai.AiVariants
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Times next-word prediction across models with the configured provider and key (the key never
 * leaves the app). Fixed sample texts only. Results go to logcat tag GlassCastBench.
 */
class PredictBenchReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as GlassCastApp
        val models = intent.getStringExtra("models")?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                for (model in models) {
                    for (text in SAMPLES) {
                        val t0 = SystemClock.elapsedRealtime()
                        val result = app.aiProvider.transform(
                            AiVariants.NEXT_PROMPT,
                            "Text before the cursor: «$text»\nEnds mid-word: ${if (text.last().isLetter()) "yes" else "no"}",
                            AiVariants.NEXT_OPTIONS.copy(modelOverride = model),
                        )
                        val ms = SystemClock.elapsedRealtime() - t0
                        val lines = result.getOrNull()?.lines()?.filter { it.isNotBlank() }.orEmpty()
                        Log.i(
                            TAG,
                            "$model | ${ms}ms | ${lines.size} lines | «$text» → ${lines.take(3).joinToString(" / ")}" +
                                (result.exceptionOrNull()?.let { " | ERROR ${it.message}" } ?: ""),
                        )
                    }
                }
                Log.i(TAG, "done")
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        const val TAG = "GlassCastBench"
        val SAMPLES = listOf(
            "Cześć, jak ",
            "Nie mogę dzisiaj przyjść, bo ",
            "Thanks for the update, I will ",
        )
    }
}
