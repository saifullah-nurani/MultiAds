# The library itself uses no reflection, and the Vungle SDK brings its own rules.

# Optional parts of the OkHttp version that the SDK brings. Without this, R8 stops the build.
-dontwarn org.bouncycastle.jsse.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**
