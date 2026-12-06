package com.pickq;

import android.app.AlertDialog;
import android.text.Editable;
import android.text.TextWatcher;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONObject;

final class QuestionTools {
  private final MainActivity activity;

  QuestionTools(MainActivity activity) {
    this.activity = activity;
  }

  void search() {
    LinearLayout content = activity.settingsContent();
    EditText input = new EditText(activity);
    input.setSingleLine(true);
    input.setHint("输入题干关键词或题号");
    content.addView(input);
    ListView list = new ListView(activity);
    int maxHeight = activity.getResources().getConfiguration().screenHeightDp / 2;
    content.addView(list, new LinearLayout.LayoutParams(-1, activity.dp(maxHeight)));
    List<Integer> results = new ArrayList<>();
    List<String> titles = new ArrayList<>();
    for (JSONObject question : activity.questions) titles.add(searchKey(question.optString("title")));
    ArrayAdapter<String> adapter = new ArrayAdapter<>(activity, android.R.layout.simple_list_item_1);
    list.setAdapter(adapter);
    AlertDialog dialog = new AlertDialog.Builder(activity)
        .setTitle("搜索试题").setView(content).setNegativeButton("关闭", null).create();
    Runnable filter = () -> {
      String query = searchKey(input.getText().toString());
      results.clear();
      adapter.setNotifyOnChange(false);
      adapter.clear();
      for (int i = 0; i < titles.size(); i++) {
        if (!titles.get(i).contains(query) && !query.equals(String.valueOf(i + 1))) continue;
        results.add(i);
        adapter.add(line(i, activity.questions.get(i)));
      }
      if (results.isEmpty()) adapter.add("未找到试题");
      adapter.notifyDataSetChanged();
      list.setSelection(0);
    };
    input.addTextChangedListener(new TextWatcher() {
      public void beforeTextChanged(CharSequence text, int start, int count, int after) {}
      public void onTextChanged(CharSequence text, int start, int before, int count) { filter.run(); }
      public void afterTextChanged(Editable text) {}
    });
    list.setOnItemClickListener((parent, view, position, id) -> {
      if (results.isEmpty()) return;
      dialog.dismiss();
      activity.jumpToQuestion(results.get(position));
    });
    filter.run();
    dialog.show();
  }

  void checkDuplicates() {
    JSONArray questions = activity.bank.optJSONArray("questions");
    Map<String, List<Integer>> groups = new LinkedHashMap<>();
    for (int i = 0; i < questions.length(); i++) {
      JSONObject q = questions.optJSONObject(i);
      String stem = ImportReview.stem(q.optString("type"), q.optString("title"));
      groups.computeIfAbsent(stem, key -> new ArrayList<>()).add(i);
    }
    List<Integer> matches = new ArrayList<>();
    List<String> rows = new ArrayList<>();
    int groupNumber = 0;
    for (List<Integer> group : groups.values()) {
      if (group.size() < 2) continue;
      groupNumber++;
      for (int i : group) {
        matches.add(i);
        rows.add("第 " + groupNumber + " 组 · " + line(i, questions.optJSONObject(i)));
      }
    }
    AlertDialog.Builder dialog = new AlertDialog.Builder(activity)
        .setTitle("检查重复题").setNegativeButton("关闭", null);
    if (matches.isEmpty()) dialog.setMessage("没有找到题型和题干相同的试题。");
    else dialog.setItems(rows.toArray(new String[0]), (d, which) -> review(questions, matches.get(which)));
    dialog.show();
  }

  private void review(JSONArray questions, int index) {
    JSONObject q = questions.optJSONObject(index);
    StringBuilder details = new StringBuilder(line(index, q));
    JSONObject options = q.optJSONObject("options");
    for (char key = 'A'; options != null && key <= 'H'; key++) {
      String letter = String.valueOf(key);
      if (options.has(letter)) details.append("\n").append(letter).append(". ").append(options.optString(letter));
    }
    details.append("\n\n参考答案：").append(q.optString("answer", "未提供"));
    new AlertDialog.Builder(activity).setTitle("检查重复题").setMessage(details)
        .setNeutralButton("返回列表", (d, w) -> checkDuplicates())
        .setNegativeButton("删除", (d, w) -> confirmDelete(questions, index))
        .setPositiveButton("编辑", (d, w) -> activity.editQuestion(q, this::checkDuplicates, this::checkDuplicates))
        .setOnCancelListener(d -> checkDuplicates()).show();
  }

  private void confirmDelete(JSONArray questions, int index) {
    new AlertDialog.Builder(activity).setTitle("删除这道题？")
        .setMessage("该题及其作答记录将从当前题库删除。")
        .setNegativeButton("取消", (d, w) -> review(questions, index))
        .setPositiveButton("删除", (d, w) -> delete(questions, index))
        .setOnCancelListener(d -> review(questions, index)).show();
  }

  private void delete(JSONArray questions, int index) {
    JSONArray remaining = new JSONArray();
    int activeBefore = 0;
    for (int i = 0; i < questions.length(); i++) {
      JSONObject question = questions.optJSONObject(i);
      if (i != index) remaining.put(question);
      if (i < index && !CutQuestions.contains(question)) activeBefore++;
    }
    JSONObject bank = activity.bank;
    JSONObject removed = questions.optJSONObject(index);
    String positionKey = "position:" + bank.optString("id");
    Object previousPosition = bank.opt("position");
    int position = activity.prefs.getInt(positionKey, bank.optInt("position"));
    if (!CutQuestions.contains(removed) && activeBefore < position) position--;
    activity.put(bank, "questions", remaining);
    activity.put(bank, "position", position);
    if (activity.save()) {
      activity.prefs.edit().putInt(positionKey, position).apply();
      activity.toast("已删除试题");
    } else {
      activity.put(bank, "questions", questions);
      activity.put(bank, "position", previousPosition);
    }
    checkDuplicates();
  }

  private static String searchKey(String value) {
    return ImportReview.normal(value).toLowerCase(Locale.ROOT);
  }

  private static String line(int index, JSONObject q) {
    return (index + 1) + ". [" + q.optString("type") + "] " + q.optString("title");
  }
}
