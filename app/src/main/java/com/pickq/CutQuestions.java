package com.pickq;

import static com.pickq.ExpressiveTheme.*;

import android.graphics.drawable.InsetDrawable;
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
    emphasize(action, 650);
    action.setTooltipText("移入斩题库");
    action.setBackground(new InsetDrawable(clickable(activity,
        surface(activity, activity.palette.primaryContainer, 20)), activity.dp(4)));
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
    for (JSONObject question : cut) addRow(question);
    if (cut.isEmpty()) MaterialComponents.empty(activity, R.drawable.ic_archive, "暂无斩题",
        "练习时点「斩」可暂时移除已掌握的题目，之后可以在这里恢复。");
  }

  private void addRow(JSONObject question) {
    LinearLayout row = new LinearLayout(activity);
    row.setGravity(Gravity.CENTER_VERTICAL);
    row.setMinimumHeight(activity.dp(64));
    row.setPaddingRelative(activity.dp(4), activity.dp(6), activity.dp(10), activity.dp(6));
    row.setBackground(card(activity));

    String summary = ImageTags.summary(question.optString("title"));
    TextView title = activity.label(summary, 16);
    title.setMinHeight(activity.dp(48));
    title.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
    title.setMaxLines(2);
    title.setEllipsize(TextUtils.TruncateAt.END);
    title.setBackground(clickable(activity, surface(activity, activity.palette.surfaceLowest, 16)));
    title.setFocusable(true);
    title.setOnClickListener(view -> activity.showMistake(question, "斩题详情"));
    row.addView(title, new LinearLayout.LayoutParams(0, -2, 1));

    Button restore = activity.button("恢复", () -> {
      if (!setCut(question, false)) return;
      show();
      activity.toast("已恢复到练习和模拟考试");
    });
    restore.setContentDescription("恢复：" + summary);
    restore.setTextColor(activity.palette.onPrimaryContainer);
    restore.setBackground(clickable(activity, surface(activity, activity.palette.primaryContainer, CONTROL_RADIUS)));
    row.addView(restore);
    activity.body.addView(row, MaterialComponents.rowLayout(activity, 8));
  }
}
