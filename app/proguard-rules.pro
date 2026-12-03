# Plume uses no reflection-based libraries, so the default rules are enough.

# Release builds drop all log calls, so nothing about the user's work can reach the system log.
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
    public static int w(...);
    public static int e(...);
}
