# Both PDF libraries call into Java from native code or load classes by name.
-keep class io.legere.pdfiumandroid.** { *; }
-keep class com.tom_roush.** { *; }
-dontwarn com.tom_roush.**
-dontwarn org.bouncycastle.**
-dontwarn com.gemalto.jp2.**
# The front-buffer renderer is reached through the platform on some versions.
-keep class androidx.graphics.** { *; }

# The text reader is called from native code.
-keep class com.googlecode.tesseract.android.** { *; }
-keep class com.googlecode.leptonica.android.** { *; }
