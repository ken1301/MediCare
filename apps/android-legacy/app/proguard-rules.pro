# Keep Kotlin metadata and generic signatures used by Retrofit/Gson reflection.
-keepattributes Signature,*Annotation*,InnerClasses,EnclosingMethod

# Retrofit discovers service methods and annotations at runtime.
-keep interface com.example.carenest.** { *; }

# Gson serializes API DTO fields reflectively. Keep model fields and names stable.
-keep class com.example.carenest.**data.remote.** { *; }
-keep class com.example.carenest.**data.model.** { *; }
-keep class com.example.carenest.**domain.model.** { *; }

# STOMP callback types are discovered by the client library and must retain names.
-keep class ua.naiksoftware.stomp.** { *; }
