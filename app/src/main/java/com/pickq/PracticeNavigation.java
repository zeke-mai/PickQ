package com.pickq;

import static com.pickq.ExpressiveTheme.*;
import static com.pickq.MaterialComponents.*;

import android.animation.ValueAnimator;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.ScaleDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import org.json.JSONObject;

/** Controls stay mounted as the three cached question pages move underneath them. */
final class PracticeNavigation extends LinearLayout {
  private final MainActivity activity;
  private final ImageButton previous, next;
  private final TextView mode, position, yes, no;
  private final ProgressBar track;
  private final LinearLayout counters;
  private final TextView overview;

  PracticeNavigation(MainActivity activity) {
    super(activity);
    this.activity = activity;
    Colors colors = activity.palette;
    setGravity(Gravity.CENTER_VERTICAL);
    setBaselineAligned(false);
    mode = text(activity, "", 16, colors.onSurface);
    emphasize(mode, 650);
    mode.setMaxLines(1);
    mode.setEllipsize(TextUtils.TruncateAt.END);
    position = text(activity, "", 14, colors.primary);
    position.setPaddingRelative(activity.dp(8), 0, 0, 0);
    emphasize(position, 600);
    activity.bar.addView(pair(mode, position), new LayoutParams(0, -2, 1));

    track = new ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal);
    ScaleDrawable fill = new ScaleDrawable(surface(activity, colors.primary, 2), Gravity.START, 1f, -1);
    LayerDrawable layers = new LayerDrawable(new Drawable[] {surface(activity, colors.surfaceHigh, 2), fill});
    layers.setId(0, android.R.id.background);
    layers.setId(1, android.R.id.progress);
    track.setProgressDrawable(layers);
    track.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    LayoutParams line = new LayoutParams(-1, activity.dp(4));
    line.bottomMargin = activity.dp(12);
    activity.root.addView(track, line);

    previous = arrow("上一题", -1);
    next = arrow("下一题", 1);
    addView(previous);
    counters = new LinearLayout(activity);
    counters.setGravity(Gravity.CENTER);
    yes = counter(R.drawable.ic_correct, colors.correct);
    no = counter(R.drawable.ic_incorrect, colors.incorrect);
    counters.addView(yes);
    counters.addView(no);
    overview = text(activity, "", 14, colors.primary);
    emphasize(overview, 600);
    overview.setGravity(Gravity.CENTER);
    overview.setPadding(activity.dp(8), 0, activity.dp(8), 0);
    overview.setMinHeight(activity.dp(48));
    overview.setCompoundDrawablesRelativeWithIntrinsicBounds(symbol(activity, R.drawable.ic_grid,
        colors.primary), null, null, null);
    overview.setCompoundDrawablePadding(activity.dp(5));
    overview.setBackground(clickable(activity, surface(activity, colors.surfaceLowest, CONTROL_RADIUS)));
    overview.setOnClickListener(v -> activity.showQuestionOverview());
    overview.setFocusable(true);
    UiMotion.press(overview);
    activity.progressLabel = overview;
    activity.resultStats = pair(counters, overview);
    addView(activity.resultStats, new LayoutParams(0, -2, 1));
    addView(next);
  }

  /** Stack the two labels when the available width would clip either one. */
  private LinearLayout pair(android.view.View first, android.view.View second) {
    LinearLayout pair = new LinearLayout(activity) {
      @Override protected void onMeasure(int width, int height) {
        int free = MeasureSpec.getSize(width);
        int wrap = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED);
        first.measure(wrap, wrap);
        second.measure(wrap, wrap);
        boolean stack = first.getVisibility() == VISIBLE
            && first.getMeasuredWidth() + second.getMeasuredWidth() > free;
        setOrientation(stack ? VERTICAL : HORIZONTAL);
        super.onMeasure(width, height);
      }
    };
    pair.setGravity(Gravity.CENTER);
    pair.setBaselineAligned(false);
    pair.addView(first, new LayoutParams(-2, -2));
    pair.addView(second, new LayoutParams(-2, -2));
    return pair;
  }

  private ImageButton arrow(String title, int step) {
    ImageButton arrow = iconButton(activity, R.drawable.ic_chevron_end, title, () -> activity.move(step));
    if (step < 0) arrow.setRotation(180);
    arrow.setBackground(new android.graphics.drawable.InsetDrawable(clickable(activity,
        surface(activity, activity.palette.surfaceLow, CONTROL_RADIUS)), activity.dp(4)));
    return arrow;
  }

  private TextView counter(int icon, int color) {
    TextView count = text(activity, "", 14, color);
    count.setGravity(Gravity.CENTER);
    count.setPadding(activity.dp(4), 0, activity.dp(4), 0);
    count.setCompoundDrawablesRelativeWithIntrinsicBounds(symbol(activity, icon, color), null, null, null);
    count.setCompoundDrawablePadding(activity.dp(3));
    return count;
  }

  void position() {
    int current = activity.index + 1;
    int total = activity.questions.size();
    mode.setText(activity.exam ? (activity.review ? "试卷回顾" : "模拟考试")
        : activity.session != null ? activity.session.title
        : activity.mistakePractice ? "错题练习" : activity.randomPractice ? "随机练习" : "顺序练习");
    position.setText(activity.getString(R.string.question_index, current, total));
    position.setContentDescription("第 " + current + " 题，共 " + total + " 题");
    track.setMax(total);
    track.setProgress(current, track.isLaidOut() && ValueAnimator.areAnimatorsEnabled());
    previous.setEnabled(current > 1);
    previous.setAlpha(previous.isEnabled() ? 1f : .35f);
    next.setEnabled(current < total);
    next.setAlpha(next.isEnabled() ? 1f : .35f);
  }

  void results() {
    if (activity.reciting()) {
      counters.setVisibility(GONE);
      overview.setText("题号总览");
      overview.setContentDescription("打开题号总览");
      return;
    }
    int done = 0, right = 0, graded = 0;
    // Active papers store only nonempty answers. Avoid scanning the paper on each tap.
    if (activity.paper.active()) done = activity.examAnswers.size();
    else for (JSONObject question : activity.questions) {
      if (activity.answer(question).isEmpty()) continue;
      done++;
      if (activity.exam ? activity.review : activity.result(question).has(activity.rightKey())) {
        graded++;
        if (activity.result(question).optBoolean(activity.exam ? "examRight" : activity.rightKey())) right++;
      }
    }
    boolean hidden = activity.exam && !activity.review;
    counters.setVisibility(hidden ? GONE : VISIBLE);
    if (!hidden) {
      yes.setText(activity.getString(R.string.result_count, right));
      yes.setContentDescription("答对 " + right + " 题");
      no.setText(activity.getString(R.string.result_count, graded - right));
      no.setContentDescription("答错 " + (graded - right) + " 题");
    }
    overview.setText(activity.getString(R.string.practice_progress, done, activity.questions.size()));
    overview.setContentDescription(overview.getText() + "，打开题号总览");
  }
}
