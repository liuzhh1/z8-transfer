# The instrumentation runner shares this dependency with the tested application.
# Keep its Java API available when the tested Beta is optimized and minified.
-keep,allowoptimization class androidx.tracing.Trace { *; }

# Preserve the small scoring API used by the native model test in the minified
# Beta. CPU kernels and the rest of the application remain optimized normally.
-keep,allowoptimization class com.liuzh.z8transfer.scoring.NimaEngine { public *; }
-keep,allowoptimization class com.liuzh.z8transfer.scoring.ScoreImage { public *; }
-keep,allowoptimization class com.liuzh.z8transfer.scoring.ScoreSource { public *; }
-keep,allowoptimization class com.liuzh.z8transfer.scoring.PhotoScore { public *; }
-keep,allowoptimization class com.liuzh.z8transfer.scoring.InferenceTimings { public *; }
