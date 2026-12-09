# Keep kotlinx.serialization & Room/Tink models intact under R8
-keepattributes *Annotation*, InnerClasses
-keepclassmembers class com.loveconnect.** {
    @kotlinx.serialization.Serializable <fields>;
}
-keep class com.google.crypto.tink.** { *; }
-dontwarn org.bouncycastle.**
