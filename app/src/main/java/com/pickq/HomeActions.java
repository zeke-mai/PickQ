package com.pickq;

import static com.pickq.ExpressiveTheme.*;

import android.animation.ValueAnimator;
import android.content.res.ColorStateList;
import android.graphics.drawable.Drawable;
import android.view.Gravity;
import android.view.View;
import android.view.animation.PathInterpolator;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;

final class HomeActions extends FrameLayout {
  private static final int FAB_BOTTOM = 8;
  private static final int FAB_SIZE = 56;
  private final MainActivity activity;
  private final ScrollView list;
  private final ImageButton add;
  private final LinearLayout actions;
  private final View scrim;
  private boolean expanded;
  private float progress;
  private ValueAnimator transition;

  HomeActions(MainActivity activity, ScrollView list, Runnable importBank, Runnable createFolder) {
    super(activity);
    this.activity = activity;
    this.list = list;
    setClipChildren(false);
    list.setPadding(0, 0, 0, activity.dp(80));
    list.setClipToPadding(false);
    addView(list, new LayoutParams(-1, -1));

    scrim = new View(activity);
    scrim.setBackgroundColor(activity.darkMode ? 0x30000000 : 0x38000000);
    scrim.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    scrim.setOnClickListener(view -> close());
    scrim.setVisibility(GONE);
    addView(scrim, new LayoutParams(-1, -1));

    actions = new LinearLayout(activity);
    actions.setOrientation(LinearLayout.VERTICAL);
    actions.setGravity(Gravity.END);
    actions.setClipChildren(false);
    actions.setVisibility(GONE);
    addAction("新建文件夹", R.drawable.ic_folder, createFolder);
    addAction("导入题库", R.drawable.ic_library, importBank);
    addView(actions, placement(-2, -2, FAB_BOTTOM + FAB_SIZE + 12));

    add = new ImageButton(activity);
    add.setScaleType(ImageView.ScaleType.CENTER);
    add.setPadding(0, 0, 0, 0);
    add.setStateListAnimator(null);
    add.setElevation(activity.dp(6));
    add.setOnClickListener(view -> { if (!close()) expand(); });
    styleAdd();
    addView(add, placement(activity.dp(FAB_SIZE), activity.dp(FAB_SIZE), FAB_BOTTOM));
  }

  private void addAction(String title, int icon, Runnable run) {
    Button button = activity.button(title, () -> {
      close();
      run.run();
    });
    Drawable symbol = activity.getDrawable(icon).mutate();
    symbol.setTint(activity.palette.onPrimaryContainer);
    button.setCompoundDrawablesRelativeWithIntrinsicBounds(symbol, null, null, null);
    button.setCompoundDrawablePadding(activity.dp(10));
    button.setPaddingRelative(activity.dp(16), activity.dp(10), activity.dp(18), activity.dp(10));
    button.setTextColor(activity.palette.onPrimaryContainer);
    button.setBackground(clickable(activity, surface(activity, activity.palette.primaryContainer, 16)));
    button.setElevation(activity.dp(4));
    LinearLayout.LayoutParams layout = new LinearLayout.LayoutParams(-2, activity.dp(52));
    layout.topMargin = activity.dp(10);
    actions.addView(button, layout);
  }

  private LayoutParams placement(int width, int height, int bottom) {
    LayoutParams layout = new LayoutParams(width, height, Gravity.BOTTOM | Gravity.END);
    layout.setMarginEnd(activity.dp(4));
    layout.bottomMargin = activity.dp(bottom);
    return layout;
  }

  private void expand() {
    expanded = true;
    list.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
    drawProgress(progress);
    scrim.setVisibility(VISIBLE);
    actions.setVisibility(VISIBLE);
    styleAdd();
    animateTo(1f);
  }

  boolean close() {
    if (!expanded) return false;
    expanded = false;
    styleAdd();
    animateTo(0f);
    return true;
  }

  private void animateTo(float target) {
    if (transition != null) transition.cancel();
    if (!ValueAnimator.areAnimatorsEnabled() || progress == target) {
      drawProgress(target);
      return;
    }
    transition = ValueAnimator.ofFloat(progress, target);
    transition.setDuration(Math.max(80, Math.round((expanded ? 300 : 220) * Math.abs(target - progress))));
    transition.setInterpolator(new PathInterpolator(.2f, 0f, 0f, 1f));
    transition.addUpdateListener(animator -> drawProgress((float) animator.getAnimatedValue()));
    transition.start();
  }

  private void drawProgress(float value) {
    progress = value;
    scrim.setAlpha(value);
    for (int i = 0; i < actions.getChildCount(); i++) {
      View action = actions.getChildAt(i);
      float delay = (actions.getChildCount() - i - 1) * .12f;
      float reveal = Math.max(0f, Math.min(1f, (value - delay) / (1f - delay)));
      action.setAlpha(reveal);
      action.setTranslationY(activity.dp(18) * (1f - reveal));
      action.setClickable(expanded && reveal > .5f);
    }
    if (!expanded && value == 0f) {
      actions.setVisibility(GONE);
      scrim.setVisibility(GONE);
      list.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_AUTO);
    }
  }

  @Override
  protected void onDetachedFromWindow() {
    if (transition != null) transition.cancel();
    super.onDetachedFromWindow();
  }

  private void styleAdd() {
    add.setContentDescription(expanded ? "关闭添加菜单" : "添加");
    add.setImageResource(expanded ? R.drawable.ic_close : R.drawable.ic_add);
    add.setImageTintList(ColorStateList.valueOf(expanded ? activity.palette.onPrimary : activity.palette.onPrimaryContainer));
    add.setBackground(clickable(activity, surface(activity,
        expanded ? activity.palette.primary : activity.palette.primaryContainer, 16)));
  }
}
