# TabPad R8 optimization & keep rules (Samsung Galaxy Tab S4 release build)

# Keep all JNI native signatures matching C++ Java_com_tabpad_midi_NativeMidiBridge_*
-keep class com.tabpad.midi.NativeMidiBridge { *; }

# Keep AndroidManifest entry Activity and transport services cleanly
-keep public class com.tabpad.midi.MainActivity { *; }
-keep class * extends android.view.View {
    public <init>(android.content.Context);
    public <init>(android.content.Context, android.util.AttributeSet);
    public <init>(android.content.Context, android.util.AttributeSet, int);
}

# Preserve core models and enum constant names used by JSON preset/layout serialization
-keep class com.tabpad.core.** { *; }
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Strip debug Log.v/d calls in R8 release
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
}
