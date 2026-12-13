# Keep JNI native methods and PNG decoder callback invoked from librexpal_ghostty.so
-keep class com.rexpal.terminal.GhosttyBridge {
    native <methods>;
    public static int[] decodePng(byte[]);
}
-keep class com.rexpal.terminal.GhosttyBridge$* { *; }
