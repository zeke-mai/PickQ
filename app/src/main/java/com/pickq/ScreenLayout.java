package com.pickq;

import static com.pickq.ExpressiveTheme.*;
import static com.pickq.MaterialComponents.*;

import android.graphics.drawable.Drawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Shared toolbar and readable content width, including when resized without recreation. */
final class ScreenLayout extends LinearLayout {
  private final MainActivity activity;
  private final TextView title;
  private final boolean library;
  private final LinearLayout toolbar;
  private int barHeight;

  ScreenLayout(MainActivity activity, String name) {
    super(activity);
    this.activity = activity;
    library = activity.screen.equals("home");
    setOrientation(VERTICAL);
    setBackgroundColor(activity.palette.surface);
    toolbar = new LinearLayout(activity);
    toolbar.setGravity(Gravity.CENTER_VERTICAL);
    title = text(activity, name, library ? 25 : 20, activity.palette.onSurface);
    emphasize(title, 700);
    if (name.isEmpty()) title.setVisibility(GONE);
    else markHeading(title);
    title.setPaddingRelative(activity.dp(library ? 4 : 10), activity.dp(6), activity.dp(8), activity.dp(6));
    title.setEllipsize(TextUtils.TruncateAt.END);
    if (library) {
      Drawable logo = activity.getDrawable(R.drawable.ic_pickq).mutate();
      logo.setBounds(0, 0, activity.dp(32), activity.dp(32));
      title.setCompoundDrawablesRelative(logo, null, null, null);
      title.setCompoundDrawablePadding(activity.dp(10));
    }
    toolbar.addView(title, new LayoutParams(0, -2, 1));
    addView(toolbar, new LayoutParams(-1, -2));
    activity.bar = toolbar;
    // Practice and import own their scrolling viewports.
    if (activity.screen.equals("practice") || activity.screen.equals("import")) {
      activity.body = null;
      return;
    }
    ScrollView scroll = new ScrollView(activity);
    scroll.setFillViewport(true);
    scroll.setVerticalScrollBarEnabled(false);
    activity.body = new LinearLayout(activity);
    activity.body.setOrientation(VERTICAL);
    scroll.addView(activity.body);
    addView(scroll, new LayoutParams(-1, 0, 1));
  }

  @Override protected void onMeasure(int widthSpec, int heightSpec) {
    int width = MeasureSpec.getSize(widthSpec);
    boolean compact = MeasureSpec.getSize(heightSpec) < activity.dp(480);
    int inset = Math.max(activity.dp(width < activity.dp(360) ? 12 : 18),
        (width - activity.dp(680)) / 2);
    setPadding(inset, 0, inset, activity.dp(compact ? 6 : 12));
    int height = activity.dp(compact ? 54 : library ? 76 : 68);
    if (barHeight != height) {
      barHeight = height;
      toolbar.setMinimumHeight(height);
      title.setMaxLines(compact ? 1 : 2);
    }
    super.onMeasure(widthSpec, heightSpec);
  }
}
