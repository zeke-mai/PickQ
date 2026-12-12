package com.pickq;

import android.animation.AnimatorInflater;
import android.animation.ValueAnimator;
import android.view.View;
import android.view.animation.PathInterpolator;

/** Timings for short, interruptible transitions. Swipe settling has its own distance curve. */
final class UiMotion {
  static final PathInterpolator EASE_OUT = new PathInterpolator(.2f, 0f, 0f, 1f);
  static final int ENTER = 240;
  static final int EXIT = 170;

  private UiMotion() {}

  static void press(View view) {
    view.setStateListAnimator(ValueAnimator.areAnimatorsEnabled()
        ? AnimatorInflater.loadStateListAnimator(view.getContext(), R.animator.press)
        : null);
  }

  static void appear(View view, int distance) {
    if (!ValueAnimator.areAnimatorsEnabled()) return;
    view.setAlpha(.35f);
    view.setTranslationY(distance);
    view.animate().alpha(1f).translationY(0f)
        .setDuration(ENTER).setInterpolator(EASE_OUT).start();
  }
}
