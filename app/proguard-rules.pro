# MUSS Android Proguard Rules
-keep class com.muss.app.core.model.** { *; }
-keepattributes *Annotation*, InnerClasses
-dontwarn kotlinx.serialization.**
