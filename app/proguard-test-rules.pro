# Error Prone's compile-time-only IncompatibleModifiers annotation references
# the Java compiler model, which Android does not provide. This applies only
# to the instrumentation APK; application shrinker checks stay unchanged.
-dontwarn javax.lang.model.element.Modifier
