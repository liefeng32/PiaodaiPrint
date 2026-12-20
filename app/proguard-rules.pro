# Keep line numbers for readable crash reports while keeping the release build optimized.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# The app reflects only on framework BluetoothSocket methods (channel-1 fallback).
# No app classes need to be kept by name.
