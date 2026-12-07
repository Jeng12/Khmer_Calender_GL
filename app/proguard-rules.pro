# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.
#
# For more details, see
#   http://developer.android.com/guide/developing/tools/proguard.html

# If your project uses WebView with JS, uncomment the following
# and specify the fully qualified class name to the JavaScript interface
# class:
#-keepclassmembers class fqcn.of.javascript.interface.for.webview {
#   public *;
#}

# Uncomment this to preserve the line number information for
# debugging stack traces.
#-keepattributes SourceFile,LineNumberTable

# If you keep the line number information, uncomment this to
# hide the original source file name.
#-renamesourcefileattribute SourceFile

# Home-screen widgets: Glance creates the timer widget's button handlers
# (actionRunCallback<TimerStartAction>() etc.) by reflection, through their
# no-argument constructors. Glance's own rule keeps the classes but not the
# constructors, and R8 removed them, so in the Play build the timer's play,
# stop and minute buttons did nothing.
-keep class * implements androidx.glance.appwidget.action.ActionCallback {
    <init>();
}

# Glance tells widgets apart by the class name of each GlanceAppWidget, and
# saves those names on the phone. R8 merged the calendar, agenda and timer
# widgets into one class, so Glance could not tell them apart, and it renamed
# them differently in every build, so the names an earlier version saved no
# longer matched after an update. Keep each widget class whole, under its
# own name.
-keep class * extends androidx.glance.appwidget.GlanceAppWidget

# R8's full mode drops a class's no-argument constructor when a keep rule names
# only the class. Two libraries the app uses have such rules for classes they
# create by reflection, so both broke in the Play build only:
#
# - WorkManager creates the input merger of every job through its constructor.
#   Without it every job failed before starting. Glance draws the home-screen
#   widgets in such jobs, so they never left their loading spinner.
# - ML Kit creates its registrars (listed in the manifest) through theirs.
#   Without them ML Kit could not start, so reading a roster photo failed.
#
# app/build.gradle.kts checks after every release build that these survived.
-keep class * extends androidx.work.InputMerger {
    <init>();
}
-keep class * implements com.google.firebase.components.ComponentRegistrar {
    <init>();
}
