# Preserve native crypto bindings and Kotlin metadata used by the crypto library.
-keep class fr.acinq.secp256k1.** { *; }
-keepclasseswithmembernames,includedescriptorclasses class * { native <methods>; }
-keepattributes Signature,InnerClasses,EnclosingMethod,*Annotation*
