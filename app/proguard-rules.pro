# kotlinx.serialization: mantém os serializadores gerados do backup.
-keepattributes *Annotation*, InnerClasses
-keepclassmembers @kotlinx.serialization.Serializable class io.github.andrexagris.rachaconta.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class io.github.andrexagris.rachaconta.**$$serializer { *; }
