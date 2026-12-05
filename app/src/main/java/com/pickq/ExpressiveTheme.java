package com.pickq;

import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.util.TypedValue;
import android.view.View;
import android.widget.TextView;

final class ExpressiveTheme {
  static final int PRIMARY = 0xff5543b3;
  static final int ON_PRIMARY = 0xffffffff;
  static final int PRIMARY_CONTAINER = 0xffe9dfff;
  static final int ON_PRIMARY_CONTAINER = 0xff28135e;
  static final int SECONDARY_CONTAINER = 0xffe8e3f3;
  static final int ON_SECONDARY_CONTAINER = 0xff352d48;
  static final int TERTIARY_CONTAINER = 0xfffbdceb;
  static final int ON_TERTIARY_CONTAINER = 0xff53233c;
  static final int SURFACE = 0xfffcf8ff;
  static final int SURFACE_LOWEST = 0xffffffff;
  static final int SURFACE_LOW = 0xfff6f0fa;
  static final int SURFACE_CONTAINER = 0xfff0eaf5;
  static final int SURFACE_HIGH = 0xffebe4f1;
  static final int ON_SURFACE = 0xff201b28;
  static final int ON_SURFACE_VARIANT = 0xff514a5d;
  static final int OUTLINE_VARIANT = 0xffd7cde2;

  enum Palette {
    LAVENDER("薰衣草紫", PRIMARY, ON_PRIMARY_CONTAINER, R.style.PickQPaletteLavender),
    BLUE("海盐蓝", 0xff255b9f, 0xff122e56, R.style.PickQPaletteBlue),
    TEAL("松石绿", 0xff006a60, 0xff003a33, R.style.PickQPaletteTeal),
    ROSE("蔷薇红", 0xff984567, 0xff532139, R.style.PickQPaletteRose);

    final String label;
    final int primary, primaryContainer, onPrimaryContainer, secondaryContainer, tertiaryContainer;
    final int surface, surfaceLow, surfaceContainer, surfaceHigh, outline, outlineVariant, ripple;
    final int nativeStyle;

    Palette(String label, int primary, int onPrimaryContainer, int nativeStyle) {
      this.label = label;
      this.primary = primary;
      this.onPrimaryContainer = onPrimaryContainer;
      this.nativeStyle = nativeStyle;
      boolean original = nativeStyle == R.style.PickQPaletteLavender;
      primaryContainer = original ? PRIMARY_CONTAINER : tint(primary, 0.16f);
      secondaryContainer = original ? SECONDARY_CONTAINER : tint(primary, 0.10f);
      tertiaryContainer = original ? TERTIARY_CONTAINER
          : tint(primary == 0xff984567 ? 0xff745010 : 0xff984567, 0.16f);
      surface = original ? SURFACE : tint(primary, 0.025f);
      surfaceLow = original ? SURFACE_LOW : tint(primary, 0.055f);
      surfaceContainer = original ? SURFACE_CONTAINER : tint(primary, 0.075f);
      surfaceHigh = original ? SURFACE_HIGH : tint(primary, 0.10f);
      outline = tint(primary, 0.76f);
      outlineVariant = original ? OUTLINE_VARIANT : tint(primary, 0.23f);
      ripple = (primary & 0x00ffffff) | 0x24000000;
    }

    static Palette read(String key) {
      for (Palette palette : values()) if (palette.name().equals(key)) return palette;
      return LAVENDER;
    }
  }

  private static int tint(int rgb, float amount) {
    int red = 255 - Math.round((255 - ((rgb >> 16) & 255)) * amount);
    int green = 255 - Math.round((255 - ((rgb >> 8) & 255)) * amount);
    int blue = 255 - Math.round((255 - (rgb & 255)) * amount);
    return android.graphics.Color.rgb(red, green, blue);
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

  static void title(TextView text, int size) {
    text.setTextSize(TypedValue.COMPLEX_UNIT_SP, size);
    emphasize(text, 650);
  }

  static void animateArrival(View view, int offset) {
    if (!android.animation.ValueAnimator.areAnimatorsEnabled()) return;
    view.setTranslationY(offset);
    view.setAlpha(0.85f);
    view.animate().translationY(0).alpha(1f).setDuration(300)
        .setInterpolator(new android.view.animation.OvershootInterpolator(0.65f));
  }
}
