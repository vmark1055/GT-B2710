-injars build/classes
-outjars build/obf
-libraryjars build/midp-stubs.jar

-dontshrink
-dontoptimize
-dontobfuscate
-dontwarn **

-microedition
-target 1.3

-keep class player.** { *; }
