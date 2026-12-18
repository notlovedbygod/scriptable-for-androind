# --- quickjs-kt -------------------------------------------------------------
# Нативная часть (JNI) вызывает методы QuickJs и создаёт объекты библиотеки по имени,
# поэтому классы библиотеки нельзя переименовывать или удалять.
-keep class com.dokar.quickjs.** { *; }
-keepclasseswithmembernames class * {
    native <methods>;
}

# --- kotlinx.serialization --------------------------------------------------
-keepattributes *Annotation*, InnerClasses, Signature, EnclosingMethod
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers @kotlinx.serialization.Serializable class com.notlovedbygod.scriptable.** {
    *** Companion;
    *** INSTANCE;
    kotlinx.serialization.KSerializer serializer(...);
}
-keepclasseswithmembers class com.notlovedbygod.scriptable.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.notlovedbygod.scriptable.**$$serializer { *; }

# --- OkHttp -----------------------------------------------------------------
-dontwarn okhttp3.internal.platform.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# --- Glance -----------------------------------------------------------------
# Колбэки кнопок виджета (actionRunCallback) Glance создаёт по имени класса.
-keep class * implements androidx.glance.appwidget.action.ActionCallback { <init>(); }
