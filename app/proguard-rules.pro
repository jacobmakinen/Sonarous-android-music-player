-dontwarn java.awt.Graphics2D
-dontwarn java.awt.Image
-dontwarn java.awt.geom.AffineTransform
-dontwarn java.awt.image.ImageObserver
-dontwarn java.awt.image.RenderedImage
-dontwarn javax.imageio.ImageWriter
-dontwarn javax.imageio.stream.ImageOutputStream
-dontwarn java.awt.image.BufferedImage
-dontwarn javax.imageio.ImageIO
-dontwarn javax.imageio.stream.ImageInputStream
-dontwarn javax.swing.filechooser.FileFilter

-keep class org.jcodec.containers.mp4.boxes.FileTypeBox {
    public <init>(org.jcodec.containers.mp4.boxes.Header);
}

# Jaudiotagger
-keep class org.jaudiotagger.** { *; }

# JCodec MP4 reflection
-keep class org.jcodec.containers.mp4.boxes.** {
    *;
}

-keep class org.jcodec.containers.mp4.boxes.Header {
    *;
}

# Preserve classes and constructors used by jaudiotagger reflection.
# Allows for correct reflection but too broad
#-keep class * {
#    public <init>(...);
#}

# Uncomment this to preserve the line number information for
# debugging stack traces.
#-keepattributes SourceFile,LineNumberTable

# If you keep the line number information, uncomment this to
# hide the original source file name.
#-renamesourcefileattribute SourceFile