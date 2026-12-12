package com.pickq;

import static com.pickq.ExpressiveTheme.*;

import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.TextView;
import java.util.Locale;

final class AccuracyRing extends FrameLayout {
  private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final float fraction;
  private final float stroke;
  private final int trackColor, progressColor;
  private ValueAnimator animator;
  private float displayed;

  static AccuracyRing completion(MainActivity activity, int done, int total) {
    return new AccuracyRing(activity, done, total, false, true);
  }

  AccuracyRing(MainActivity activity, int right, int done, boolean large) {
    this(activity, right, done, large, false);
  }

  private AccuracyRing(MainActivity activity, int value, int total, boolean large, boolean completion) {
    super(activity);
    Colors palette = activity.palette;
    setWillNotDraw(false);
    fraction = total == 0 ? 0f : (float) value / total;
    displayed = fraction;
    stroke = activity.dp(large ? 9 : completion ? 7 : 4);
    trackColor = completion ? 0x46ffffff : palette.surfaceHigh;
    progressColor = completion ? Color.WHITE : palette.primary;
    String percent = total == 0 ? "—"
        : completion ? (value == total ? 100 : Math.min(99, Math.round(100f * fraction))) + "%"
        : String.format(Locale.CHINA, "%.1f%%", 100.0 * value / total);
    String label = completion ? "完成度" : "正确率";
    setContentDescription(label + " " + (total == 0 ? "暂无数据" : percent));
    setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);

    TextView number = new TextView(activity);
    number.setText(percent);
    number.setTextColor(completion ? Color.WHITE : palette.onSurface);
    int size = large ? 26 : completion ? 20 : 13;
    number.setAutoSizeTextTypeUniformWithConfiguration(9, size, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
    number.setMaxLines(1);
    number.setPadding((int) stroke * 2, 0, (int) stroke * 2, 0);
    emphasize(number, 700);
    number.setGravity(Gravity.CENTER);
    number.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    if (large || completion) number.setTranslationY(-activity.dp(8));
    addView(number, new LayoutParams(-1, -1));
    if (large || completion) {
      TextView caption = new TextView(activity);
      caption.setText(label);
      caption.setTextColor(completion ? 0xefffffff : palette.onSurfaceVariant);
      caption.setTextSize(large ? 13 : 11);
      caption.setGravity(Gravity.CENTER);
      caption.setTranslationY(activity.dp(large ? 18 : 13));
      caption.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
      addView(caption, new LayoutParams(-1, -1));
    }
  }

  @Override protected void onAttachedToWindow() {
    super.onAttachedToWindow();
    if (fraction <= 0 || !ValueAnimator.areAnimatorsEnabled()) return;
    animator = ValueAnimator.ofFloat(0, fraction);
    animator.setDuration(520);
    animator.setInterpolator(UiMotion.EASE_OUT);
    animator.addUpdateListener(frame -> {
      displayed = (float) frame.getAnimatedValue();
      invalidate();
    });
    animator.start();
  }

  @Override protected void onDetachedFromWindow() {
    if (animator != null) animator.cancel();
    displayed = fraction;
    super.onDetachedFromWindow();
  }

  @Override protected void onDraw(Canvas canvas) {
    super.onDraw(canvas);
    float x = getWidth() / 2f, y = getHeight() / 2f;
    float radius = Math.min(x, y) - stroke;
    if (radius <= 0) return;
    paint.setStyle(Paint.Style.STROKE);
    paint.setStrokeWidth(stroke);
    paint.setStrokeCap(Paint.Cap.ROUND);
    paint.setColor(trackColor);
    canvas.drawCircle(x, y, radius, paint);
    if (displayed > 0) {
      paint.setColor(progressColor);
      canvas.drawArc(x - radius, y - radius, x + radius, y + radius, -90, 360 * displayed, false, paint);
    }
  }
}
