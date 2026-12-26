# Preserve the small scoring API used by the native model test in the minified
# Beta. CPU kernels and the rest of the application remain optimized normally.
-keep,allowoptimization class com.liuzh.z8transfer.scoring.NimaEngine { public *; }
-keep,allowoptimization class com.liuzh.z8transfer.scoring.ScoreImage { public *; }
-keep,allowoptimization class com.liuzh.z8transfer.scoring.ScoreSource { public *; }
-keep,allowoptimization class com.liuzh.z8transfer.scoring.PhotoScore { public *; }
