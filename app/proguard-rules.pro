# R8 only drops library code that nothing calls. Names stay, so stack traces read as written.
-dontobfuscate
-keepattributes Signature,InnerClasses,EnclosingMethod,*Annotation*,SourceFile,LineNumberTable

# Gson and Retrofit build these by reflection, and layouts name views.
# Without R, which would keep every resource of every library.
-keep class !com.xx.blbl.R,!com.xx.blbl.R$*,com.xx.blbl.** { *; }

# The danmaku engine creates its systems and components by reflection.
-keep class com.kuaishou.akdanmaku.** { *; }
# The engine's object pools do the same.
-keepclassmembers class com.badlogic.** { <init>(); }

# The app excludes kxml2 and uses the platform's XMLPull.
-dontwarn org.kxml2.**
-dontwarn org.xmlpull.**
