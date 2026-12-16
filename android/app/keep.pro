# Our own classes stay as they are: the helper is started by its name, the engine calls methods by
# theirs, and both sides of IHelper come from here. Only the libraries are shrunk.
-keep class com.xploitwizer.deskwizer.** { *; }
-dontobfuscate
