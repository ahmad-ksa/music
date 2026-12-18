-keepattributes *Annotation*, InnerClasses, SourceFile, LineNumberTable
-keepclassmembers class com.ahmadksa.music.** {
    *** Companion;
}
-keepclasseswithmembers class com.ahmadksa.music.** {
    kotlinx.serialization.KSerializer serializer(...);
}
