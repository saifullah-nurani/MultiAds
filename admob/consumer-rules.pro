# The library itself uses no reflection, and the Google Mobile Ads SDK brings its own rules.

# The SDK's WorkManager creates these by reflection, but the old versions it brings do not keep their
# constructors. Without this, a minified app crashes at start.
-keep class * extends androidx.room.RoomDatabase { <init>(); }
-keep class * extends androidx.work.InputMerger { <init>(); }
