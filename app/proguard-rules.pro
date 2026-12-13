-keep class ru.centertv.app.data.** { *; }
-keepclassmembers class * implements android.os.Parcelable { *; }
-dontwarn org.checkerframework.**
-dontwarn javax.annotation.**
-keep class ru.centertv.app.ui.My3BackgroundView { *; }

-keep class com.google.zxing.** { *; }
-dontwarn com.google.zxing.**
