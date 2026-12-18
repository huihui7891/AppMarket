# Keep original names and source locations for easier crash diagnosis.
# R8 still shrinks and optimizes; stack traces may include optimized frames.
-dontobfuscate
-keepattributes SourceFile,LineNumberTable

-dontwarn org.slf4j.helpers.SubstituteLogger

-keep class com.app.market.data.install.backend.root.RootBridgeMain {
    public static void main(java.lang.String[]);
}

-keep class com.app.market.data.clash.MihomoNative { *; }

-keep class com.app.market.install.InstallResultReceiver { *; }
-keep class com.app.market.install.InstallForegroundService { *; }
-keep class com.app.market.install.InstallNotificationActionReceiver { *; }
