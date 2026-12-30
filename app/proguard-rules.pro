# PDFBox-Android uses reflection for font and COS resources.
-keep class com.tom_roush.** { *; }
-dontwarn com.tom_roush.**
-dontwarn org.bouncycastle.**
-dontwarn javax.imageio.**
-dontwarn java.awt.**
-keep class com.kiteoffice.** { *; }
