# Release is minified and resource-shrunk. These rules keep the pieces that
# are reached by name (manifest, WorkManager, Health Connect IPC, Tink) or by
# generated serializers.

# --- App entry points the system looks up by class name ---

-keep class com.myselfmanager.app.HealthSyncApp { *; }
-keep class com.myselfmanager.app.MainActivity { *; }
-keep class com.myselfmanager.app.PermissionsRationaleActivity { *; }

# WorkManager instantiates this worker from the class name stored with the job.
# The library's own rule only keepnames subclasses that survive shrinking;
# keep the worker outright so the 6-hour and 06:00 jobs still resolve.
-keep class com.myselfmanager.app.sync.SyncWorker { *; }
-keep class com.myselfmanager.app.sync.HistoryBackfillWorker { *; }
-keep class com.myselfmanager.app.notify.ReminderReceiver { *; }
-keep class com.myselfmanager.app.notify.BootReceiver { *; }
-keep class com.myselfmanager.app.watch.PhoneWearService { *; }
-keep class androidx.work.WorkerParameters
-keepnames class * extends androidx.work.ListenableWorker
-keepclassmembers public class * extends androidx.work.ListenableWorker {
    public <init>(...);
}
-keepnames class * extends androidx.work.InputMerger
-keepclassmembers class * extends androidx.work.InputMerger { void <init>(); }

# --- kotlinx.serialization (health day JSON) ---

-keepattributes RuntimeVisibleAnnotations,AnnotationDefault,InnerClasses,Signature,EnclosingMethod

-if @kotlinx.serialization.Serializable class **
-keepclassmembers class <1> {
    static <1>$Companion Companion;
}

-if @kotlinx.serialization.Serializable class ** {
    static **$* *;
}
-keepclassmembers class <2>$<3> {
    kotlinx.serialization.KSerializer serializer(...);
}

-if @kotlinx.serialization.Serializable class ** {
    public static ** INSTANCE;
}
-keepclassmembers class <1> {
    public static <1> INSTANCE;
    kotlinx.serialization.KSerializer serializer(...);
}

-keep,includedescriptorclasses class com.myselfmanager.app.**$$serializer { *; }
-keepclassmembers class com.myselfmanager.app.export.** {
    *** Companion;
}
-dontnote kotlinx.serialization.**

# --- Health Connect ---
# Protobuf messages are filled in by reflection. Permission and route types
# travel inside Intents and are restored with getParcelable.

-keepclassmembers class * extends androidx.health.platform.client.proto.GeneratedMessageLite {
    <fields>;
}
-keepclassmembers class androidx.health.platform.client.error.ErrorCode { *; }
-keepnames class androidx.health.platform.client.permission.Permission
-keepnames class androidx.health.platform.client.exerciseroute.ExerciseRoute
-keep class androidx.health.platform.client.impl.sdkservice.** { *; }
-dontwarn androidx.health.**

# --- OkHttp / Okio ---
# The jar already ships META-INF/proguard/okhttp3.pro. Repeated here so a
# future OkHttp bump cannot drop the public-suffix keep.

-dontwarn javax.annotation.**
-dontwarn org.codehaus.mojo.animal_sniffer.*
-dontwarn okhttp3.internal.platform.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-keepnames class okhttp3.internal.publicsuffix.PublicSuffixDatabase
-dontwarn okio.**

# --- Ktor (the server's client, OkHttp engine) ---
# ktor-utils looks for an attached debugger through java.lang.management, and
# ktor-client-core logs through slf4j. Neither exists on Android; both paths are
# guarded at runtime, so only the missing-class warnings need silencing.

-dontwarn java.lang.management.ManagementFactory
-dontwarn java.lang.management.RuntimeMXBean
-dontwarn org.slf4j.**

# --- Compose Multiplatform resources ---
# Icons, the font, GIFs and the meal plan are read from assets/composeResources
# (one folder per Gradle module that has resources) by path, which R8 resource shrinking does not touch. The generated Res
# accessors are plain Kotlin and need no rule.

# --- EncryptedSharedPreferences / Tink ---
# security-crypto registers Tink key managers by reflection. Shrinking those
# classes makes the first settings save crash. Gson is not called by this app;
# the rules below cover it if a dependency deserializes with it.

-keep class androidx.security.crypto.** { *; }
-keep class com.google.crypto.tink.** { *; }
-dontwarn com.google.crypto.tink.**

# --- Gson ---
# This app does not depend on Gson. Health JSON uses kotlinx.serialization and
# Synology responses are parsed with kotlinx.serialization.json. A -keep rule
# for com.google.gson.* would fail R8 with "Missing class" because the types
# are not on the classpath. -dontwarn covers a transitive reference if one appears.

-dontwarn com.google.gson.**
