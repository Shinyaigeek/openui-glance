# A tap carries the widget's class name in its PendingIntent, and the library creates the widget from
# it by reflection. Keeping the name lets a tap on a widget drawn before an app update still resolve.
-keep class * extends dev.shinyaigeek.openui.glance.OpenUIGlanceWidget { <init>(); }
# Glance keeps every ActionCallback class but not its constructor, so in full mode R8 drops the
# constructor and onAction, and Glance's reflective newInstance() on a tap fails.
-keep class dev.shinyaigeek.openui.glance.OpenUIActionCallback { <init>(); }
