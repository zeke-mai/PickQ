package com.pickq;

import static com.pickq.ExpressiveTheme.*;

import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

final class CutQuestions {
  private static final String KEY = "cut";
  private final MainActivity activity;

  CutQuestions(MainActivity activity) {
    this.activity = activity;
  }

  static boolean contains(JSONObject question) {
    return question.optBoolean(KEY);
  }

  boolean setCut(JSONObject question, boolean cut) {
    Object previous = question.opt(KEY);
    activity.put(question, KEY, cut ? Boolean.TRUE : null);
    if (activity.save()) return true;
    activity.put(question, KEY, previous);
    return false;
  }

  Button toolbarAction(Runnable cut) {
    Button action = activity.button("斩", cut);
    action.setId(R.id.cut_question);
    action.setContentDescription("斩题");
    action.setTextColor(activity.palette.primary);
    action.setTextSize(18);
    action.setPadding(0, 0, 0, 0);
    action.setGravity(Gravity.CENTER);
    action.setBackground(new RippleDrawable(
        ColorStateList.valueOf(activity.palette.ripple), null, new ColorDrawable(Color.WHITE)));
    action.setLayoutParams(new LinearLayout.LayoutParams(activity.dp(48), activity.dp(48)));
    return action;
  }

  void show() {
    activity.screen = "cut";
    activity.shell("斩题库");
    activity.addBack("返回题库", activity::bankPage);
    JSONArray questions = activity.bank.optJSONArray("questions");
    List<JSONObject> cut = new ArrayList<>();
    for (int i = 0; i < questions.length(); i++) {
      JSONObject question = questions.optJSONObject(i);
      if (contains(question)) cut.add(question);
    }
    for (int i = 0; i < cut.size(); i++) addRow(cut.get(i), i == 0, i == cut.size() - 1);
    if (cut.isEmpty()) {
      TextView empty = activity.label("暂无斩题", 16);
      empty.setGravity(Gravity.CENTER);
      empty.setTextColor(activity.palette.onSurfaceVariant);
      empty.setMinimumHeight(activity.dp(112));
      empty.setBackground(surface(activity, activity.palette.surfaceLow, 24));
      activity.body.addView(empty, new LinearLayout.LayoutParams(-1, -2));
    }
  }

  private void addRow(JSONObject question, boolean first, boolean last) {
    LinearLayout row = new LinearLayout(activity);
    row.setGravity(Gravity.CENTER_VERTICAL);
    row.setMinimumHeight(activity.dp(64));
    row.setPaddingRelative(activity.dp(4), activity.dp(6), activity.dp(10), activity.dp(6));
    row.setBackground(MaterialComponents.groupedSurface(
        activity, activity.palette.surfaceLow, 24, first, last));

    TextView title = activity.label(question.optString("title"), 16);
    title.setMinHeight(activity.dp(48));
    title.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
    title.setMaxLines(2);
    title.setEllipsize(TextUtils.TruncateAt.END);
    title.setBackground(clickable(activity, surface(activity, activity.palette.surfaceLow, 16)));
    title.setFocusable(true);
    title.setOnClickListener(view -> activity.showMistake(question, "斩题详情"));
    row.addView(title, new LinearLayout.LayoutParams(0, -2, 1));

    Button restore = activity.button("恢复", () -> {
      if (!setCut(question, false)) return;
      show();
      activity.toast("已恢复到练习和模拟考试");
    });
    restore.setContentDescription("恢复：" + question.optString("title"));
    restore.setTextColor(activity.palette.onPrimaryContainer);
    restore.setBackground(clickable(activity, surface(activity, activity.palette.primaryContainer, 24)));
    row.addView(restore);
    LinearLayout.LayoutParams layout = new LinearLayout.LayoutParams(-1, -2);
    layout.topMargin = activity.dp(first ? 4 : 2);
    activity.body.addView(row, layout);
  }
}
