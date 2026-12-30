# Keep RegPulse models & WorkManager / Glance classes
-keep class com.fdaranews.app.** { *; }
-keep class * extends androidx.work.CoroutineWorker { *; }
-keep class * extends androidx.glance.appwidget.GlanceAppWidget { *; }
-keep class * extends androidx.glance.appwidget.GlanceAppWidgetReceiver { *; }

# Crashlytics readable stack traces
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Firebase / Firestore / Play Services
-keepattributes Signature,InnerClasses,EnclosingMethod
-keep class com.google.firebase.** { *; }
-dontwarn com.google.firebase.**

# OkHttp & Okio
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Jsoup
-keeppackagenames org.jsoup.nodes
-dontwarn org.jsoup.**

# Biometric
-keep class androidx.biometric.** { *; }
