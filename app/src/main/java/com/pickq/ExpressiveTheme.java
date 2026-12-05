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
  static final int RIPPLE = 0x245543b3;

  private ExpressiveTheme() {}

  static GradientDrawable surface(MainActivity activity, int color, int radius) {
    GradientDrawable shape = new GradientDrawable();
    shape.setColor(color);
    shape.setCornerRadius(activity.dp(radius));
    return shape;
  }

  static RippleDrawable clickable(GradientDrawable shape) {
    return new RippleDrawable(ColorStateList.valueOf(RIPPLE), shape, null);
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
