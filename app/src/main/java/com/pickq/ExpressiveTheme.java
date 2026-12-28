package com.pickq;

import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.widget.TextView;

final class ExpressiveTheme {
  static final int PRIMARY = 0xff604ada;
  static final int ON_PRIMARY = 0xffffffff;
  static final int PRIMARY_CONTAINER = 0xffedeaff;
  static final int ON_PRIMARY_CONTAINER = 0xff36268d;
  static final int SURFACE = 0xfff6f7fb;
  static final int SURFACE_LOWEST = 0xffffffff;
  static final int SURFACE_CONTAINER = 0xffebedf5;
  static final int ON_SURFACE = 0xff1c2035;
  static final int ON_SURFACE_VARIANT = 0xff626880;
  static final int CARD_RADIUS = 20;
  static final int CONTROL_RADIUS = 14;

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
    final int primary, primaryContainer, onPrimaryContainer, bannerStart, bannerEnd;
    final int surface, surfaceLow, surfaceContainer, surfaceHigh, outline, outlineVariant, ripple;
    final int onPrimary, onSurface, onSurfaceVariant, surfaceLowest;
    final int folder, ocean, mint, coral, hairline;
    final int correct, incorrect, wrongChoice, warning, difference;
    final int correctContainer, errorContainer, warningContainer, destructiveContainer, badgeInk;

    Colors(Palette choice, boolean dark) {
      this(choice, dark, false);
    }

    Colors(Palette choice, boolean dark, boolean warm) {
      primary = dark ? choice.darkPrimary : choice.source;
      onPrimary = dark ? choice.containerInk : ON_PRIMARY;
      surface = warm ? (dark ? 0xff211c16 : 0xfff4ebd8) : dark ? 0xff151318 : SURFACE;
      surfaceLowest = warm ? (dark ? 0xff2b251f : 0xfffff8e9) : dark ? 0xff211f29 : SURFACE_LOWEST;
      surfaceLow = warm ? (dark ? 0xff393128 : 0xfff4ecd9) : dark ? 0xff2b2935 : 0xfff4f5fa;
      surfaceContainer = dark ? 0xff34323f : SURFACE_CONTAINER;
      surfaceHigh = dark ? 0xff41404d : 0xffe3e6f1;
      onSurface = dark ? 0xfff2f0fc : ON_SURFACE;
      onSurfaceVariant = dark ? 0xffbdbbd0 : ON_SURFACE_VARIANT;
      outline = dark ? 0xff666479 : 0xffc6cbdc;
      outlineVariant = dark ? 0xff454351 : 0xffe0e3ef;
      hairline = dark ? 0xff363441 : 0xffebedf6;
      primaryContainer = !dark && choice == Palette.LAVENDER
          ? PRIMARY_CONTAINER : mix(surfaceLowest, primary, dark ? .17f : .10f);
      onPrimaryContainer = dark ? mix(0xffffffff, primary, .40f) : choice.containerInk;
      bannerStart = dark ? mix(surfaceLowest, choice.source, .62f) : choice.source;
      bannerEnd = dark ? mix(bannerStart, primary, .26f) : mix(choice.source, choice.darkPrimary, .42f);
      ripple = (primary & 0x00ffffff) | 0x28000000;
      folder = dark ? 0xffffc86f : 0xffd88612;
      ocean = dark ? 0xff91caff : 0xff3778d7;
      mint = dark ? 0xff67d8c7 : 0xff098779;
      coral = dark ? 0xffffa6a7 : 0xffdb5364;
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

  static int mix(int base, int color, float amount) {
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
    shape.setStroke(activity.dp(selected ? 2 : 1), selected ? activity.palette.primary : activity.palette.outlineVariant);
    return shape;
  }

  static GradientDrawable card(MainActivity activity) {
    GradientDrawable shape = surface(activity, activity.palette.surfaceLowest, CARD_RADIUS);
    shape.setStroke(Math.max(1, activity.dp(1)), activity.palette.hairline);
    return shape;
  }

  static GradientDrawable banner(MainActivity activity) {
    GradientDrawable shape = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
        new int[] {activity.palette.bannerStart, activity.palette.bannerEnd});
    shape.setCornerRadius(activity.dp(24));
    return shape;
  }

  static RippleDrawable clickable(MainActivity activity, GradientDrawable shape) {
    return new RippleDrawable(ColorStateList.valueOf(activity.palette.ripple), shape, null);
  }

  static RippleDrawable filled(MainActivity activity, GradientDrawable shape) {
    int ripple = (activity.palette.onPrimary & 0x00ffffff) | 0x40000000;
    return new RippleDrawable(ColorStateList.valueOf(ripple), shape, null);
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
