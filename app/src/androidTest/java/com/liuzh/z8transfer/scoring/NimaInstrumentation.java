package com.liuzh.z8transfer.scoring;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.os.Debug;
import android.os.SystemClock;
import android.util.Log;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import org.json.JSONArray;
import org.json.JSONObject;

/** Tests the optimized Beta, its packaged model and real JNI, without shared test libraries. */
public final class NimaInstrumentation extends Instrumentation {
    @Override public void onCreate(Bundle arguments) { super.onCreate(arguments); start(); }

    @Override public void onStart() {
        Bundle status = new Bundle();
        status.putString("class", getClass().getName());
        status.putString("test", "packagedModelMatchesGoldenValuesAndReportsDeviceTimings");
        status.putInt("numtests", 1); status.putInt("current", 1);
        sendStatus(1, status);
        long started = SystemClock.elapsedRealtime();
        Bundle result = new Bundle();
        try {
            validateModel();
            status.putString("stream", "."); sendStatus(0, status);
            result.putString("stream", "\nTime: " + (SystemClock.elapsedRealtime() - started) / 1000.0 + "\n\nOK (1 test)\n");
            finish(Activity.RESULT_OK, result);
        } catch (Throwable error) {
            String stack = Log.getStackTraceString(error);
            Log.e("Z8ScoreBench", "Native model validation failed", error);
            status.putString("stack", stack); status.putString("stream", stack);
            sendStatus(-2, status);
            result.putString("stream", "\nFAILURES!!!\n" + stack);
            finish(Activity.RESULT_CANCELED, result);
        }
    }

    private void validateModel() throws Exception {
        Context app = getTargetContext();
        Bitmap fixture;
        try (InputStream input = getContext().getAssets().open("scoring/nima_fixture.png")) {
            fixture = BitmapFactory.decodeStream(input);
        }
        if (fixture == null) throw new AssertionError("Fixture decoding failed");
        JSONObject golden;
        try (InputStream input = getContext().getAssets().open("scoring/nima_golden.json")) {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096]; int count;
            while ((count = input.read(buffer)) != -1) bytes.write(buffer, 0, count);
            golden = new JSONObject(bytes.toString(StandardCharsets.UTF_8.name()));
        }
        Bitmap color = Bitmap.createBitmap(224, 224, Bitmap.Config.ARGB_8888);
        try (NimaEngine engine = new NimaEngine(app)) {
            JSONArray cases = golden.getJSONArray("cases");
            for (int index = 0; index < cases.length(); index++) {
                JSONObject expected = cases.getJSONObject(index);
                String name = expected.getString("name");
                Bitmap bitmap = fixture;
                if (!"fixture".equals(name)) {
                    color.eraseColor("black".equals(name) ? Color.BLACK : "white".equals(name) ? Color.WHITE : Color.rgb(128, 128, 128));
                    bitmap = color;
                }
                PhotoScore score = engine.evaluate(new ScoreImage(bitmap, ScoreSource.PREVIEW));
                near(expected.getDouble("score"), score.getAesthetic(), .02, name);
                if (score.getAesthetic() < 1 || score.getAesthetic() > 10) throw new AssertionError("Invalid rating");
                if ("black".equals(name)) near(1, score.getDarkFraction(), .001, "black fraction");
                if ("white".equals(name)) near(1, score.getBrightFraction(), .001, "white fraction");
            }
            ScoreImage input = new ScoreImage(fixture, ScoreSource.PREVIEW);
            for (int index = 0; index < 3; index++) engine.evaluate(input);
            JSONArray inference = new JSONArray(), preparation = new JSONArray();
            float[] sorted = new float[20];
            long nativeBefore = Debug.getNativeHeapAllocatedSize();
            for (int index = 0; index < sorted.length; index++) {
                PhotoScore score = engine.evaluate(input);
                sorted[index] = score.getInferenceMs();
                inference.put((double) score.getInferenceMs());
                preparation.put((double) score.getPreparationMs());
            }
            Arrays.sort(sorted);
            JSONObject report = new JSONObject();
            report.put("device", Build.MANUFACTURER + " " + Build.MODEL);
            report.put("api", Build.VERSION.SDK_INT); report.put("abi", Build.SUPPORTED_ABIS[0]);
            report.put("samples", sorted.length); report.put("inference_ms", inference); report.put("preparation_ms", preparation);
            report.put("p50_ms", sorted[9]); report.put("p95_ms", sorted[18]);
            report.put("native_heap_before", nativeBefore); report.put("native_heap_after", Debug.getNativeHeapAllocatedSize());
            report.put("environment_note", "Android target timing; emulator results do not represent physical-phone latency");
            try (FileOutputStream output = new FileOutputStream(new File(app.getFilesDir(), "scoring-benchmark.json"))) {
                output.write(report.toString(2).getBytes(StandardCharsets.UTF_8));
            }
            Log.i("Z8ScoreBench", "Z8_SCORE_BENCHMARK: " + report);
        } finally { color.recycle(); fixture.recycle(); }
    }

    private static void near(double expected, double actual, double tolerance, String label) {
        if (!Double.isFinite(actual) || Math.abs(expected - actual) > tolerance)
            throw new AssertionError(label + ": expected " + expected + ", actual " + actual);
    }
}
