# Class Agent R8 / ProGuard keep rules

# Keep ViewModels instantiated via reflection / ViewModelProvider.Factory
-keep class * extends androidx.lifecycle.ViewModel {
    <init>(...);
}

# Keep WorkManager Workers & Room WorkDatabase_Impl instantiated reflectively
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep class * extends androidx.room.RoomDatabase {
    <init>();
}
-keep class androidx.work.impl.WorkDatabase_Impl { *; }
-keep class androidx.work.impl.background.systemalarm.** { *; }
-keep class androidx.work.impl.background.systemjob.** { *; }
-keep class com.classagent.app.agent.runtime.AgentClockWorker { *; }

# Keep domain models & agent models serialized/inspected across persistence and tool registry
-keep class com.classagent.app.domain.model.** { *; }
-keep class com.classagent.app.agent.** { *; }

# Keep PrismalAGSL shaders and liquid-glass rendering runtime intact
-keep class com.styropyr0.prismal.** { *; }

# Keep sherpa-onnx offline ASR JNI bindings intact (used by offline flavor)
-keep class com.k2fsa.sherpa.onnx.** { *; }
-dontwarn com.k2fsa.sherpa.onnx.**

# Preserve Compose Runtime metadata & Kotlin coroutine exceptions
-keepattributes Signature,InnerClasses,EnclosingMethod,AnnotationDefault,*Annotation*
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-dontwarn org.slf4j.**
-dontwarn com.google.errorprone.annotations.**
