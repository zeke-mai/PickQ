package com.pickq;

import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.widget.TextView;

final class ExpressiveTheme {
  static final int PRIMARY = 0xff5543b3;
  static final int ON_PRIMARY = 0xffffffff;
  static final int PRIMARY_CONTAINER = 0xffe9dfff;
  static final int ON_PRIMARY_CONTAINER = 0xff28135e;
  static final int SECONDARY_CONTAINER = 0xffe8e3f3;
  static final int ON_SECONDARY_CONTAINER = 0xff352d48;
  static final int SURFACE = 0xfffcf8ff;
  static final int SURFACE_LOWEST = 0xffffffff;
  static final int SURFACE_LOW = 0xfff6f0fa;
  static final int SURFACE_CONTAINER = 0xfff0eaf5;
  static final int SURFACE_HIGH = 0xffebe4f1;
  static final int ON_SURFACE = 0xff201b28;
  static final int ON_SURFACE_VARIANT = 0xff514a5d;
  static final int OUTLINE_VARIANT = 0xffd7cde2;

  enum Palette {
    LAVENDER("薰衣草紫", PRIMARY, ON_PRIMARY_CONTAINER, 0xffcbbdff, R.style.PickQPaletteLavender, R.style.PickQDarkLavender),
    BLUE("海盐蓝", 0xff255b9f, 0xff122e56, 0xffa9c8ff, R.style.PickQPaletteBlue, R.style.PickQDarkBlue),
    TEAL("松石绿", 0xff006a60, 0xff003a33, 0xff83d7c9, R.style.PickQPaletteTeal, R.style.PickQDarkTeal),
    ROSE("蔷薇红", 0xff984567, 0xff532139, 0xffffb0cd, R.style.PickQPaletteRose, R.style.PickQDarkRose);

    final String label;
    final int source, containerInk, darkPrimary, nativeStyle, darkStyle;

    Palette(String label, int source, int containerInk, int darkPrimary, int nativeStyle, int darkStyle) {
      this.label = label;
      this.source = source;
      this.containerInk = containerInk;
      this.darkPrimary = darkPrimary;
      this.nativeStyle = nativeStyle;
      this.darkStyle = darkStyle;
    }

    static Palette read(String key) {
      for (Palette palette : values()) if (palette.name().equals(key)) return palette;
      return LAVENDER;
    }
  }

  static final class Colors {
    final int primary, primaryContainer, onPrimaryContainer, secondaryContainer;
    final int surface, surfaceLow, surfaceContainer, surfaceHigh, outline, outlineVariant, ripple;
    final int onPrimary, onSurface, onSurfaceVariant, surfaceLowest;
    final int correct, incorrect, wrongChoice, warning, difference;
    final int correctContainer, errorContainer, warningContainer, destructiveContainer, badgeInk;

    Colors(Palette choice, boolean dark) {
      boolean original = choice == Palette.LAVENDER;
      primary = dark ? choice.darkPrimary : choice.source;
      primaryContainer = dark ? mix(0xff211d28, primary, .20f)
          : original ? PRIMARY_CONTAINER : tint(primary, .16f);
      onPrimaryContainer = dark ? mix(0xffffffff, primary, .40f) : choice.containerInk;
      secondaryContainer = dark ? mix(0xff211d28, primary, .12f)
          : original ? SECONDARY_CONTAINER : tint(primary, .10f);
      surface = dark ? 0xff151318 : original ? SURFACE : tint(primary, .025f);
      surfaceLowest = dark ? 0xff1c1921 : SURFACE_LOWEST;
      surfaceLow = dark ? 0xff242029 : original ? SURFACE_LOW : tint(primary, .055f);
      surfaceContainer = dark ? 0xff2c2732 : original ? SURFACE_CONTAINER : tint(primary, .075f);
      surfaceHigh = dark ? 0xff37313d : original ? SURFACE_HIGH : tint(primary, .10f);
      outline = dark ? 0xff93899c : tint(primary, .76f);
      outlineVariant = dark ? 0xff504858 : original ? OUTLINE_VARIANT : tint(primary, .23f);
      ripple = (primary & 0x00ffffff) | 0x24000000;
      onPrimary = dark ? choice.containerInk : ON_PRIMARY;
      onSurface = dark ? 0xffeee7f0 : ON_SURFACE;
      onSurfaceVariant = dark ? 0xffcfc3d4 : ON_SURFACE_VARIANT;
      correct = dark ? 0xff8adcab : 0xff14683c;
      incorrect = dark ? 0xffffa8b2 : 0xffa61d2d;
      wrongChoice = dark ? incorrect : 0xffc62828;
      warning = dark ? 0xffffcc85 : 0xff7c4a00;
      difference = dark ? incorrect : 0xffb42332;
      correctContainer = dark ? 0xff203c2c : 0xffc9f0db;
      errorContainer = dark ? 0xff492831 : 0xffffd7d7;
      warningContainer = dark ? 0xff46331e : 0xffffe5b4;
      destructiveContainer = dark ? errorContainer : 0xffffeff0;
      badgeInk = dark ? surface : 0xffffffff;
    }
  }

  private static int tint(int rgb, float amount) {
    return mix(0xffffffff, rgb, amount);
  }

  private static int mix(int base, int color, float amount) {
    int red = channel(base >> 16, color >> 16, amount);
    int green = channel(base >> 8, color >> 8, amount);
    int blue = channel(base, color, amount);
    return android.graphics.Color.rgb(red, green, blue);
  }

  private static int channel(int base, int color, float amount) {
    int start = base & 255;
    return start + Math.round(((color & 255) - start) * amount);
  }

  private ExpressiveTheme() {}

  static GradientDrawable surface(MainActivity activity, int color, int radius) {
    GradientDrawable shape = new GradientDrawable();
    shape.setColor(color);
    shape.setCornerRadius(activity.dp(radius));
    return shape;
  }

  static GradientDrawable outlined(MainActivity activity, int color, int radius, boolean selected) {
    GradientDrawable shape = surface(activity, color, radius);
    shape.setStroke(activity.dp(selected ? 2 : 1), selected ? activity.palette.primary : activity.palette.outline);
    return shape;
  }

  static RippleDrawable clickable(MainActivity activity, GradientDrawable shape) {
    return new RippleDrawable(ColorStateList.valueOf(activity.palette.ripple), shape, null);
  }

  static void emphasize(TextView text, int weight) {
    if (android.os.Build.VERSION.SDK_INT >= 28) {
      text.setTypeface(Typeface.create(Typeface.DEFAULT, weight, false));
    } else {
      text.setTypeface(Typeface.create(weight >= 650 ? "sans-serif" : "sans-serif-medium",
          weight >= 650 ? Typeface.BOLD : Typeface.NORMAL));
    }
  }

}
