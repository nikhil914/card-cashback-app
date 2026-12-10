-keep class net.zetetic.database.** { *; }
-keepclassmembers class * { @kotlinx.serialization.Serializable *; }
-keepattributes *Annotation*, InnerClasses
-dontwarn org.slf4j.**
-assumenosideeffects class android.util.Log {
    public static *** v(...);
    public static *** d(...);
    public static *** i(...);
    public static *** w(...);
    public static *** e(...);
}
