-keepattributes *Annotation*
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Gỡ sạch Log.v / Log.d ở bản Release để giảm CPU & rác bộ nhớ
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
}
