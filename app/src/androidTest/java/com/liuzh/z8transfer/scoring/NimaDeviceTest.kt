package com.liuzh.z8transfer.scoring

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.os.Debug
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.AndroidJUnit4
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Runs against the minified Beta, its actual packaged model, and the real Android JNI library. */
@RunWith(AndroidJUnit4::class)
class NimaDeviceTest {
    @Test fun packagedModelMatchesGoldenValuesAndReportsDeviceTimings() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val app = instrumentation.targetContext
        val fixture = instrumentation.context.assets.open("scoring/nima_fixture.png").use { BitmapFactory.decodeStream(it) }
        val golden = JSONObject(instrumentation.context.assets.open("scoring/nima_golden.json").bufferedReader().use { it.readText() })
        val cases = golden.getJSONArray("cases")
        val executor = Executors.newSingleThreadExecutor()
        try {
            executor.submit {
                NimaEngine(app).use { engine ->
                    val color = Bitmap.createBitmap(224, 224, Bitmap.Config.ARGB_8888)
                    try {
                        for (i in 0 until cases.length()) {
                            val expected = cases.getJSONObject(i)
                            val bitmap = when (expected.getString("name")) {
                                "fixture" -> fixture
                                "black" -> color.apply { eraseColor(android.graphics.Color.BLACK) }
                                "white" -> color.apply { eraseColor(android.graphics.Color.WHITE) }
                                else -> color.apply { eraseColor(android.graphics.Color.rgb(128, 128, 128)) }
                            }
                            val score = engine.evaluate(ScoreImage(bitmap, ScoreSource.PREVIEW))
                            assertEquals(expected.getDouble("score"), score.aesthetic.toDouble(), .02)
                            assertTrue(score.aesthetic in 1f..10f)
                            if (expected.getString("name") == "white") assertEquals(1f, score.brightFraction, .001f)
                            if (expected.getString("name") == "black") assertEquals(1f, score.darkFraction, .001f)
                        }
                        repeat(3) { engine.evaluate(ScoreImage(fixture, ScoreSource.PREVIEW)) }
                        val samples = ArrayList<Float>(20)
                        val preparations = ArrayList<Float>(20)
                        val nativeBefore = Debug.getNativeHeapAllocatedSize()
                        repeat(20) {
                            val score = engine.evaluate(ScoreImage(fixture, ScoreSource.PREVIEW))
                            samples.add(score.inferenceMs); preparations.add(score.preparationMs)
                        }
                        val timings = InferenceTimings()
                        samples.forEach(timings::add)
                        val (median, p95) = timings.percentiles()
                        val report = JSONObject().apply {
                            put("device", "${Build.MANUFACTURER} ${Build.MODEL}")
                            put("api", Build.VERSION.SDK_INT)
                            put("abi", Build.SUPPORTED_ABIS.first())
                            put("samples", samples.size)
                            put("inference_ms", JSONArray(samples))
                            put("preparation_ms", JSONArray(preparations))
                            put("p50_ms", median); put("p95_ms", p95)
                            put("native_heap_before", nativeBefore)
                            put("native_heap_after", Debug.getNativeHeapAllocatedSize())
                            put("environment_note", "Measured on this Android target; emulator results do not represent physical-phone latency")
                        }
                        File(app.filesDir, "scoring-benchmark.json").writeText(report.toString(2))
                        println("Z8_SCORE_BENCHMARK: $report")
                    } finally { color.recycle() }
                }
            }.get(120, TimeUnit.SECONDS)
        } finally { fixture.recycle(); executor.shutdownNow() }
    }
}
