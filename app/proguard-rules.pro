# R8 only drops library code that nothing calls. Names stay, so stack traces read as written.
-dontobfuscate
-keepattributes Signature,InnerClasses,EnclosingMethod,*Annotation*,SourceFile,LineNumberTable

# Gson and Retrofit build these by reflection, and layouts name views.
-keep class com.xx.blbl.** { *; }

# The danmaku engine creates its systems and components by reflection and calls native code.
-keep class com.kuaishou.akdanmaku.** { *; }
-keep class com.badlogic.** { *; }

# Protobuf lite finds message fields by name.
-keep class * extends com.google.protobuf.GeneratedMessageLite { *; }

# The app excludes kxml2 and uses the platform's XMLPull.
-dontwarn org.kxml2.**
-dontwarn org.xmlpull.**
