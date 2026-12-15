# Structured output keep rules.
#
# The @Generable class is referenced twice by name at runtime:
#  - the KSP-generated AiCategorization_GeneratedProvider (schema for the request)
#  - the response deserializer that maps the model's JSON back into the class
# R8 renaming or stripping either one produces "invalid request" errors at runtime.
-keep class com.example.upispeaker.ai.AiCategorization { *; }
-keep class * implements com.google.mlkit.genai.schema.guided.GenerableProvider { *; }
