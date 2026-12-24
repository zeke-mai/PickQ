package com.pickq;

import android.app.AlertDialog;
import android.view.Gravity;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONObject;

final class DuplicateQuestions {
  private final MainActivity activity;

  DuplicateQuestions(MainActivity activity) {
    this.activity = activity;
  }

  void show() {
    JSONArray questions = activity.bank.optJSONArray("questions");
    Map<String, List<Integer>> groups = new LinkedHashMap<>();
    for (int i = 0; i < questions.length(); i++) {
      JSONObject q = questions.optJSONObject(i);
      String stem = ImportReview.stem(q.optString("type"), q.optString("title"));
      groups.computeIfAbsent(stem, key -> new ArrayList<>()).add(i);
    }
    LinearLayout content = activity.settingsContent();
    AlertDialog dialog = activity.settingsDialog("检查重复题", content, "关闭", null);
    for (List<Integer> group : groups.values()) {
      if (group.size() > 1) content.addView(groupCard(questions, group, dialog));
    }
    if (content.getChildCount() == 0) {
      content.addView(activity.label("没有找到题型和题干相同的试题。", 15));
    }
    dialog.show();
  }

  private LinearLayout groupCard(JSONArray questions, List<Integer> group, AlertDialog report) {
    LinearLayout card = new LinearLayout(activity);
    card.setOrientation(LinearLayout.VERTICAL);
    card.setBackground(activity.bg(activity.palette.surfaceLow));
    card.setPadding(activity.dp(8), activity.dp(6), activity.dp(8), activity.dp(8));
    LinearLayout.LayoutParams cardLayout = new LinearLayout.LayoutParams(-1, -2);
    cardLayout.bottomMargin = activity.dp(12);
    card.setLayoutParams(cardLayout);

    JSONObject first = questions.optJSONObject(group.get(0));
    String header = first.optString("type") + " · " + group.size() + " 道重复题";
    TextView heading = activity.label(header, 15);
    MaterialComponents.markHeading(heading);
    card.addView(heading);
    card.addView(activity.label(ImageTags.summary(first.optString("title")), 16));

    Set<Integer> selected = new LinkedHashSet<>();
    Button edit = activity.button("编辑", () -> {
      if (selected.size() != 1) return;
      JSONObject question = questions.optJSONObject(selected.iterator().next());
      activity.editQuestion(question, () -> refresh(report), null);
    });
    Button delete = activity.button("删除", () -> {
      if (!selected.isEmpty()) confirmDelete(questions, new LinkedHashSet<>(selected), report);
    });
    delete.setTextColor(activity.palette.incorrect);
    setAvailable(edit, false);
    setAvailable(delete, false);
    for (int index : group) {
      JSONObject question = questions.optJSONObject(index);
      LinearLayout row = new LinearLayout(activity);
      row.setGravity(Gravity.CENTER_VERTICAL);
      CheckBox check = new CheckBox(activity);
      check.setMinHeight(activity.dp(48));
      check.setText(activity.getString(R.string.duplicate_choice, index + 1, ImageTags.summary(answer(question))));
      check.setMaxLines(2);
      check.setEllipsize(android.text.TextUtils.TruncateAt.END);
      check.setOnCheckedChangeListener((button, checked) -> {
        if (checked) selected.add(index);
        else selected.remove(index);
        setAvailable(edit, selected.size() == 1);
        setAvailable(delete, !selected.isEmpty());
      });
      row.addView(check, new LinearLayout.LayoutParams(0, -2, 1));
      Button detail = activity.button("详情", () -> showDetail(question, index));
      detail.setContentDescription("查看第 " + (index + 1) + " 题详情");
      row.addView(detail);
      card.addView(row);
    }
    LinearLayout actions = new LinearLayout(activity);
    actions.setGravity(Gravity.END);
    actions.setPadding(0, activity.dp(6), 0, 0);
    actions.addView(edit);
    actions.addView(delete);
    card.addView(actions);
    return card;
  }

  private void showDetail(JSONObject question, int index) {
    StringBuilder details = new StringBuilder(question.optString("title"));
    JSONObject options = question.optJSONObject("options");
    for (char key = 'A'; options != null && key <= 'H'; key++) {
      String letter = String.valueOf(key);
      if (options.has(letter)) details.append("\n").append(letter).append(". ").append(options.optString(letter));
    }
    details.append("\n\n参考答案：").append(answer(question));
    LinearLayout content = activity.settingsContent();
    content.addView(activity.questionLabel(details.toString(), 16));
    activity.settingsDialog("第 " + (index + 1) + " 题", content, "关闭", null).show();
  }

  private static String answer(JSONObject question) {
    String value = question.optString("answer");
    return value.trim().isEmpty() ? "未提供" : value;
  }

  private static void setAvailable(Button action, boolean available) {
    action.setEnabled(available);
    action.setAlpha(available ? 1f : 0.45f);
  }

  private void confirmDelete(JSONArray questions, Set<Integer> selected, AlertDialog report) {
    new AlertDialog.Builder(activity).setTitle("删除选中的 " + selected.size() + " 道题？")
        .setMessage("选中的题目及其作答记录将从当前题库删除。")
        .setNegativeButton("取消", null)
        .setPositiveButton("删除", (d, w) -> delete(questions, selected, report)).show();
  }

  private void delete(JSONArray questions, Set<Integer> selected, AlertDialog report) {
    JSONObject bank = activity.bank;
    String positionKey = "position:" + bank.optString("id");
    Object previousPosition = bank.opt("position");
    int position = activity.prefs.getInt(positionKey, bank.optInt("position"));
    JSONArray remaining = new JSONArray();
    int activeIndex = 0;
    int removedBefore = 0;
    for (int i = 0; i < questions.length(); i++) {
      JSONObject question = questions.optJSONObject(i);
      boolean removed = selected.contains(i);
      if (!removed) remaining.put(question);
      if (!CutQuestions.contains(question)) {
        if (removed && activeIndex < position) removedBefore++;
        activeIndex++;
      }
    }
    int newPosition = position - removedBefore;
    activity.put(bank, "questions", remaining);
    activity.put(bank, "position", newPosition);
    if (activity.save()) {
      activity.prefs.edit().putInt(positionKey, newPosition).apply();
      activity.toast("已删除 " + selected.size() + " 道题");
      refresh(report);
    } else {
      activity.put(bank, "questions", questions);
      activity.put(bank, "position", previousPosition);
    }
  }

  private void refresh(AlertDialog report) {
    report.dismiss();
    show();
  }
}
