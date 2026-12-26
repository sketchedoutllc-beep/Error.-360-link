# Add project specific ProGuard rules here.
# Keep line number metadata for Google Play Console crash de-obfuscation
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Preserve Firestore POJO / Kotlin data class fields and reflection constructors
-keepattributes *Annotation*
-keepclassmembers class com.example.model.** {
    *;
}
-keep class com.example.model.** {
    <init>(...);
}

# Preserve Credential Manager & Google Identity reflection hooks
-if class androidx.credentials.CredentialManager
-keep class androidx.credentials.playservices.** { *; }
-keep class com.google.android.libraries.identity.googleid.** { *; }
