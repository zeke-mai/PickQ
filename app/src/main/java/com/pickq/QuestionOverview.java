package com.pickq;

import static com.pickq.ExpressiveTheme.*;
import static com.pickq.MaterialComponents.*;

import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AbsListView;
import android.widget.BaseAdapter;
import android.widget.GridView;
import android.widget.LinearLayout;
import android.widget.TextView;
import org.json.JSONObject;

/** Sheet content only. The host handles window placement and drag gestures. */
final class QuestionOverview {
  private QuestionOverview() {}

  static GridView populate(MainActivity activity, LinearLayout panel, Runnable close) {
    Colors palette = activity.palette;
    panel.setOrientation(LinearLayout.VERTICAL);
    panel.setPadding(activity.dp(14), activity.dp(8), activity.dp(14), activity.dp(8));
    panel.setBackground(groupedSurface(activity, palette.surfaceLowest, 28, true, false));
    View handle = new View(activity);
    handle.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    handle.setBackground(surface(activity, palette.outline, 2));
    LinearLayout.LayoutParams handleLayout = new LinearLayout.LayoutParams(activity.dp(36), activity.dp(4));
    handleLayout.gravity = Gravity.CENTER_HORIZONTAL;
    handleLayout.bottomMargin = activity.dp(6);
    panel.addView(handle, handleLayout);

    LinearLayout heading = new LinearLayout(activity);
    heading.setGravity(Gravity.CENTER_VERTICAL);
    TextView title = text(activity, "题号总览", 20, palette.onSurface);
    title.setPaddingRelative(activity.dp(4), 0, 0, 0);
    emphasize(title, 700);
    markHeading(title);
    heading.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
    boolean ungradedExam = activity.exam && !activity.review;
    if (!ungradedExam && !activity.reciting()) {
      LinearLayout.LayoutParams ring = new LinearLayout.LayoutParams(activity.dp(64), activity.dp(64));
      ring.setMarginEnd(activity.dp(8));
      heading.addView(PracticeResults.overviewAccuracy(activity), ring);
    }
    heading.addView(iconButton(activity, R.drawable.ic_close, "关闭", close));
    panel.addView(heading);

    LinearLayout legend = new LinearLayout(activity);
    legend.setGravity(Gravity.CENTER_VERTICAL);
    legend.setPadding(activity.dp(4), activity.dp(8), 0, activity.dp(14));
    if (!ungradedExam) {
      key(activity, legend, "答对", palette.correct);
      key(activity, legend, "答错", palette.incorrect);
    }
    key(activity, legend, ungradedExam ? "已作答" : "未判分", palette.primary);
    key(activity, legend, "未答", palette.outline);
    if (!activity.reciting()) panel.addView(legend);

    GridView numbers = new GridView(activity);
    numbers.setId(R.id.question_overview_grid);
    numbers.setNumColumns(GridView.AUTO_FIT);
    numbers.setColumnWidth(activity.dp(48));
    numbers.setHorizontalSpacing(activity.dp(6));
    numbers.setVerticalSpacing(activity.dp(6));
    numbers.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
    numbers.setAdapter(new BaseAdapter() {
      public int getCount() { return activity.questions.size(); }
      public Object getItem(int position) { return activity.questions.get(position); }
      public long getItemId(int position) { return position; }

      public View getView(int position, View recycled, ViewGroup parent) {
        TextView number = recycled instanceof TextView ? (TextView) recycled : new TextView(activity);
        JSONObject q = activity.questions.get(position);
        boolean answered = !activity.answer(q).isEmpty();
        boolean ungraded = ungradedExam || (!activity.exam && !activity.result(q).has(activity.rightKey()));
        boolean correct = activity.result(q).optBoolean(activity.exam ? "examRight" : activity.rightKey());
        int color = palette.surfaceContainer;
        String status = activity.reciting() ? "背题" : "未答";
        if (answered) {
          color = ungraded ? palette.primaryContainer : correct ? palette.correctContainer : palette.errorContainer;
          status = ungraded ? (ungradedExam ? "已作答" : "已作答，未判分") : correct ? "答对" : "答错";
        }
        GradientDrawable tile = position == activity.index
            ? outlined(activity, color, CONTROL_RADIUS, true) : surface(activity, color, CONTROL_RADIUS);
        number.setBackground(tile);
        number.setGravity(Gravity.CENTER);
        number.setTextColor(!answered ? palette.onSurfaceVariant
            : ungraded ? palette.primary : correct ? palette.correct : palette.incorrect);
        emphasize(number, position == activity.index ? 700 : 550);
        number.setMaxLines(1);
        number.setAutoSizeTextTypeUniformWithConfiguration(9, 15, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        number.setText(String.valueOf(position + 1));
        number.setContentDescription("第 " + (position + 1) + " 题，" + status + (position == activity.index ? "，当前题" : ""));
        number.setLayoutParams(new AbsListView.LayoutParams(-1, activity.dp(48)));
        return number;
      }
    });
    panel.addView(numbers, new LinearLayout.LayoutParams(-1, 0, 1));
    return numbers;
  }

  private static void key(MainActivity activity, LinearLayout legend, String label, int color) {
    TextView item = text(activity, label, 13, activity.palette.onSurfaceVariant);
    GradientDrawable dot = surface(activity, color, 4);
    dot.setSize(activity.dp(8), activity.dp(8));
    item.setCompoundDrawablesRelativeWithIntrinsicBounds(dot, null, null, null);
    item.setCompoundDrawablePadding(activity.dp(5));
    legend.addView(item, new LinearLayout.LayoutParams(0, -2, 1));
  }
}
