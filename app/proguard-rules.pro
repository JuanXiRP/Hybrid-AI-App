# R8 rules for the release build (minify + resource shrinking are on).
#
# Hilt, Room, Coil, Maps, Play Billing and Retrofit 2.11 ship consumer rules, so nothing is
# added for them here. What follows is the little that the libraries do not cover.

# Readable stack traces in Sentry: keep line numbers, hide the real source file name. The mapping
# file R8 writes is what turns them back into the original names.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Credential Manager (Google Sign-In): the Play Services provider is looked up by reflection.
# From the androidx.credentials documentation.
-if class androidx.credentials.CredentialManager
-keep class androidx.credentials.playservices.** { *; }

# kotlinx.serialization — the official snippet from the library README ("Android" section).
# The library jar ships most of this itself; it stays here because every wire DTO, the Room
# converters and NetworkJson decode through generated serializers that R8 must not strip.

# Keep `Companion` object fields of serializable classes.
-if @kotlinx.serialization.Serializable class **
-keepclassmembers class <1> {
    static <1>$Companion Companion;
}

# Keep `serializer()` on companion objects (both default and named) of serializable classes.
-if @kotlinx.serialization.Serializable class ** {
    static **$* *;
}
-keepclassmembers class <2>$<3> {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep `INSTANCE.serializer()` of serializable objects.
-if @kotlinx.serialization.Serializable class ** {
    public static ** INSTANCE;
}
-keepclassmembers class <1> {
    public static <1> INSTANCE;
    kotlinx.serialization.KSerializer serializer(...);
}

# @Serializable and @SerialName are used at runtime by the generated code.
-keepattributes RuntimeVisibleAnnotations,AnnotationDefault
