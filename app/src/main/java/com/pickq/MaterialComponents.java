package com.pickq;

import static com.pickq.ExpressiveTheme.*;

import android.content.res.ColorStateList;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

final class MaterialComponents {
  private MaterialComponents() {}

  static ImageButton iconButton(MainActivity activity, int icon, String description, Runnable action) {
    ImageButton button = new ImageButton(activity);
    button.setImageResource(icon);
    button.setImageTintList(ColorStateList.valueOf(activity.palette.onSurface));
    button.setScaleType(ImageView.ScaleType.CENTER);
    button.setPadding(0, 0, 0, 0);
    button.setBackground(new InsetDrawable(
        clickable(activity, surface(activity, activity.palette.surface, 20)), activity.dp(4)));
    button.setContentDescription(description);
    button.setLayoutParams(new LinearLayout.LayoutParams(activity.dp(48), activity.dp(48)));
    button.setStateListAnimator(null);
    button.setOnClickListener(view -> action.run());
    return button;
  }

  static void section(MainActivity activity, String title, Button action) {
    LinearLayout header = new LinearLayout(activity);
    header.setGravity(Gravity.CENTER_VERTICAL);
    header.setPaddingRelative(activity.dp(4), activity.dp(8), activity.dp(4), 0);
    TextView label = activity.label(title, 16);
    emphasize(label, 650);
    label.setTextColor(activity.palette.onSurfaceVariant);
    markHeading(label);
    header.addView(label, new LinearLayout.LayoutParams(0, -2, 1));
    if (action != null) header.addView(action);
    activity.body.addView(header, new LinearLayout.LayoutParams(-1, -2));
  }

  static void markHeading(TextView view) {
    if (Build.VERSION.SDK_INT >= 28) view.setAccessibilityHeading(true);
  }

  static GradientDrawable groupedSurface(
      MainActivity activity, int color, int outerRadius, boolean first, boolean last) {
    GradientDrawable shape = surface(activity, color, outerRadius);
    int top = activity.dp(first ? outerRadius : 4);
    int bottom = activity.dp(last ? outerRadius : 4);
    shape.setCornerRadii(new float[] {top, top, top, top, bottom, bottom, bottom, bottom});
    return shape;
  }

  static void listItem(
      MainActivity activity, String title, String subtitle, int icon, int background, int foreground,
      boolean first, boolean last, Runnable action) {
    LinearLayout row = new LinearLayout(activity);
    row.setGravity(Gravity.CENTER_VERTICAL);
    row.setMinimumHeight(activity.dp(subtitle == null ? 56 : 72));
    row.setPaddingRelative(activity.dp(16), activity.dp(10), activity.dp(16), activity.dp(10));
    row.setBackground(clickable(activity, groupedSurface(activity, background, 24, first, last)));

    if (icon != 0) {
      ImageView leading = decorativeIcon(activity, icon, activity.palette.onPrimaryContainer);
      leading.setBackground(surface(activity, activity.palette.primaryContainer, 14));
      LinearLayout.LayoutParams leadingLayout =
          new LinearLayout.LayoutParams(activity.dp(40), activity.dp(40));
      leadingLayout.setMarginEnd(activity.dp(12));
      row.addView(leading, leadingLayout);
    }

    LinearLayout copy = new LinearLayout(activity);
    copy.setOrientation(LinearLayout.VERTICAL);
    TextView headline = activity.label(title, 16);
    emphasize(headline, 600);
    headline.setTextColor(foreground);
    headline.setPadding(0, 0, 0, 0);
    copy.addView(headline);
    if (subtitle != null) {
      TextView support = activity.label(subtitle, 14);
      support.setTextColor(activity.palette.onSurfaceVariant);
      support.setPadding(0, 0, 0, 0);
      copy.addView(support);
    }
    row.addView(copy, new LinearLayout.LayoutParams(0, -2, 1));

    ImageView trailing = decorativeIcon(activity, R.drawable.ic_chevron_end, activity.palette.onSurfaceVariant);
    LinearLayout.LayoutParams trailingLayout =
        new LinearLayout.LayoutParams(activity.dp(24), activity.dp(24));
    trailingLayout.setMarginStart(activity.dp(12));
    row.addView(trailing, trailingLayout);
    row.setContentDescription(subtitle == null ? title : title + "，" + subtitle);
    copy.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
    row.setOnClickListener(view -> action.run());
    row.setFocusable(true);
    LinearLayout.LayoutParams placement = new LinearLayout.LayoutParams(-1, -2);
    placement.topMargin = activity.dp(first ? 6 : 2);
    placement.bottomMargin = activity.dp(last ? 6 : 0);
    activity.body.addView(row, placement);
  }

  private static ImageView decorativeIcon(MainActivity activity, int icon, int color) {
    ImageView view = new ImageView(activity);
    view.setImageResource(icon);
    view.setScaleType(ImageView.ScaleType.CENTER);
    view.setImageTintList(ColorStateList.valueOf(color));
    view.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    return view;
  }

  static Drawable outlinedField(MainActivity activity) {
    StateListDrawable shape = new StateListDrawable();
    shape.addState(new int[] {-android.R.attr.state_enabled},
        surface(activity, activity.palette.surfaceContainer, 12));
    shape.addState(new int[] {android.R.attr.state_focused},
        outlined(activity, activity.palette.surfaceLowest, 12, true));
    shape.addState(new int[0], outlined(activity, activity.palette.surfaceLowest, 12, false));
    return shape;
  }
}
