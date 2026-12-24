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
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

final class MaterialComponents {
  private MaterialComponents() {}

  static TextView text(MainActivity activity, String value, int size, int color) {
    TextView view = new TextView(activity);
    view.setText(value);
    styleText(activity, view, size, color);
    return view;
  }

  static void styleText(MainActivity activity, TextView view, int size, int color) {
    view.setTextSize(size);
    view.setTextColor(color);
    view.setLineSpacing(activity.dp(1), 1.06f);
    view.setIncludeFontPadding(false);
  }

  static Button button(MainActivity activity, String title, Runnable action) {
    Button button = new Button(activity);
    button.setText(title);
    return styleButton(activity, button, action);
  }

  static Button styleButton(MainActivity activity, Button button, Runnable action) {
    button.setAllCaps(false);
    button.setTextSize(15);
    button.setTextColor(activity.palette.onSurface);
    button.setLetterSpacing(0);
    emphasize(button, 550);
    button.setMinWidth(activity.dp(48));
    button.setMinimumWidth(activity.dp(48));
    button.setMinHeight(activity.dp(48));
    button.setMinimumHeight(activity.dp(48));
    button.setPadding(activity.dp(16), activity.dp(10), activity.dp(16), activity.dp(10));
    button.setBackground(clickable(activity,
        outlined(activity, activity.palette.surfaceLowest, CONTROL_RADIUS, false)));
    LinearLayout.LayoutParams layout = new LinearLayout.LayoutParams(-2, -2);
    layout.setMarginStart(activity.dp(8));
    button.setLayoutParams(layout);
    button.setOnClickListener(view -> action.run());
    UiMotion.press(button);
    return button;
  }

  static void primary(MainActivity activity, Button button) {
    int[][] states = {{-android.R.attr.state_enabled}, {}};
    Colors colors = activity.palette;
    button.setTextColor(new ColorStateList(states, new int[] {colors.onSurfaceVariant, colors.onPrimary}));
    StateListDrawable shape = new StateListDrawable();
    shape.addState(states[0], surface(activity, colors.surfaceHigh, CONTROL_RADIUS));
    shape.addState(states[1], filled(activity, surface(activity, colors.primary, CONTROL_RADIUS)));
    button.setBackground(shape);
    emphasize(button, 650);
  }

  static Drawable symbol(MainActivity activity, int icon, int color) {
    Drawable drawable = activity.getDrawable(icon).mutate();
    drawable.setTint(color);
    return drawable;
  }

  static ImageButton iconButton(MainActivity activity, int icon, String description, Runnable action) {
    ImageButton button = new ImageButton(activity);
    button.setImageDrawable(symbol(activity, icon, activity.palette.onSurface));
    button.setScaleType(ImageView.ScaleType.CENTER);
    button.setPadding(0, 0, 0, 0);
    button.setBackground(new InsetDrawable(clickable(activity, card(activity)), activity.dp(4)));
    button.setContentDescription(description);
    button.setLayoutParams(new LinearLayout.LayoutParams(activity.dp(48), activity.dp(48)));
    button.setOnClickListener(view -> action.run());
    UiMotion.press(button);
    return button;
  }

  static void section(MainActivity activity, String title, String detail) {
    LinearLayout header = new LinearLayout(activity);
    header.setGravity(Gravity.CENTER_VERTICAL);
    header.setPaddingRelative(activity.dp(4), activity.dp(20), activity.dp(4), activity.dp(10));
    TextView label = text(activity, title, 17, activity.palette.onSurface);
    emphasize(label, 650);
    markHeading(label);
    header.addView(label, new LinearLayout.LayoutParams(0, -2, 1));
    if (detail != null) header.addView(text(activity, detail, 13, activity.palette.onSurfaceVariant));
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

  static ImageView decorativeIcon(MainActivity activity, int icon, int color) {
    ImageView view = new ImageView(activity);
    view.setImageDrawable(symbol(activity, icon, color));
    view.setScaleType(ImageView.ScaleType.CENTER);
    view.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    return view;
  }

  static ImageView iconTile(MainActivity activity, int icon, int accent) {
    ImageView leading = decorativeIcon(activity, icon, accent);
    int tint = mix(activity.palette.surfaceLowest, accent, activity.darkMode ? .18f : .10f);
    leading.setBackground(surface(activity, tint, 13));
    return leading;
  }

  static LinearLayout.LayoutParams rowLayout(MainActivity activity, int gap) {
    LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
    params.topMargin = activity.dp(gap);
    return params;
  }

  static void action(View view, String description, Runnable action) {
    view.setContentDescription(description);
    view.setOnClickListener(v -> action.run());
    view.setFocusable(true);
    UiMotion.press(view);
  }

  static LinearLayout empty(MainActivity activity, int icon, String title, String help) {
    LinearLayout box = new LinearLayout(activity);
    box.setOrientation(LinearLayout.VERTICAL);
    box.setGravity(Gravity.CENTER);
    box.setPadding(activity.dp(20), activity.dp(38), activity.dp(20), activity.dp(38));
    box.setBackground(card(activity));
    ImageView image = iconTile(activity, icon, activity.palette.primary);
    box.addView(image, new LinearLayout.LayoutParams(activity.dp(52), activity.dp(52)));
    TextView heading = text(activity, title, 18, activity.palette.onSurface);
    emphasize(heading, 650);
    heading.setGravity(Gravity.CENTER);
    heading.setPadding(0, activity.dp(14), 0, activity.dp(6));
    box.addView(heading);
    TextView info = text(activity, help, 14, activity.palette.onSurfaceVariant);
    info.setGravity(Gravity.CENTER);
    box.addView(info);
    activity.body.addView(box, rowLayout(activity, 6));
    return box;
  }

  static void caption(MainActivity activity, LinearLayout parent, String value) {
    TextView title = text(activity, value, 14, activity.palette.primary);
    emphasize(title, 650);
    markHeading(title);
    title.setPaddingRelative(activity.dp(4), activity.dp(10), 0, activity.dp(8));
    parent.addView(title);
  }

  static EditText field(MainActivity activity, String hint) {
    EditText input = new EditText(activity);
    input.setTextSize(16);
    input.setTextColor(activity.palette.onSurface);
    input.setHintTextColor(activity.palette.onSurfaceVariant);
    input.setHint(hint);
    input.setMinimumHeight(activity.dp(50));
    input.setPaddingRelative(activity.dp(14), activity.dp(10), activity.dp(14), activity.dp(10));
    input.setBackground(outlinedField(activity));
    return input;
  }

  static EditText labeledField(MainActivity activity, LinearLayout parent, String caption, String value) {
    TextView title = text(activity, caption, 14, activity.palette.onSurfaceVariant);
    title.setPadding(activity.dp(2), activity.dp(12), 0, activity.dp(6));
    parent.addView(title);
    EditText field = field(activity, caption);
    field.setId(View.generateViewId());
    field.setText(value);
    title.setLabelFor(field.getId());
    parent.addView(field, new LinearLayout.LayoutParams(-1, -2));
    return field;
  }

  static void styleSwitch(MainActivity activity, android.widget.Switch toggle) {
    Colors colors = activity.palette;
    GradientDrawable thumb = surface(activity, 0xffffffff, 12);
    thumb.setSize(activity.dp(20), activity.dp(20));
    toggle.setThumbDrawable(new InsetDrawable(thumb, activity.dp(3)));
    toggle.setSwitchMinWidth(activity.dp(46));
    toggle.setSwitchPadding(activity.dp(8));
    toggle.setSplitTrack(false);
    StateListDrawable track = new StateListDrawable();
    track.addState(new int[] {android.R.attr.state_checked},
        surface(activity, colors.primary, 16));
    track.addState(new int[0], surface(activity, colors.outline, 16));
    toggle.setTrackDrawable(track);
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
