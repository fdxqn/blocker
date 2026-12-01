# Don't obfuscate classes under com.merxury package
# In order to make the error readable, we need to keep the class name
-keep class com.merxury.** { *; }
# Protect librootkotlinx IPC/RootCommand/Parcelable classes from R8 -repackageclasses
-keep class be.mygod.librootkotlinx.** { *; }
-keep class * implements be.mygod.librootkotlinx.RootCommand { *; }
-keep class * implements be.mygod.librootkotlinx.RootCommandNoResult { *; }
# Keep file names and line numbers for Crashlytics.
-keepattributes SourceFile,LineNumberTable
# Repackage obfuscated classes into a flat package to reduce descriptor sizes
-repackageclasses
