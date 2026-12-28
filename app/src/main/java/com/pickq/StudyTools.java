package com.pickq;

import static com.pickq.MaterialComponents.*;

import android.app.AlertDialog;
import android.text.InputType;
import android.view.Gravity;
import android.widget.*;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONObject;

final class StudyTools {
  private final MainActivity a;

  StudyTools(MainActivity activity) {
    a = activity;
  }

  void shortcuts() {
    LinearLayout row = new LinearLayout(a);
    row.setBaselineAligned(false);
    shortcut(row, R.drawable.ic_book, StudySession.RECITE,
        () -> StudySession.start(a, StudySession.RECITE, StudyPlan.active(a.bank)));
    row.addView(new Space(a), new LinearLayout.LayoutParams(a.dp(8), 1));
    shortcut(row, R.drawable.ic_filter, StudySession.TARGETED, this::targeted);
    a.body.addView(row, rowLayout(a, 8));
    List<String> saved = new ArrayList<>();
    for (String mode : StudySession.MODES) if (StudySession.saved(a.bank, mode) != null) saved.add(mode);
    if (!saved.isEmpty()) {
      Button resume = a.button(saved.size() == 1 ? "继续上次 · " + saved.get(0) : "继续上次学习", () -> {
        if (saved.size() == 1) StudySession.resume(a, saved.get(0));
        else new AlertDialog.Builder(a).setTitle("继续上次学习").setItems(saved.toArray(new String[0]),
            (d, index) -> StudySession.resume(a, saved.get(index))).setNegativeButton("取消", null).show();
      });
      resume.setCompoundDrawablesRelativeWithIntrinsicBounds(
          symbol(a, R.drawable.ic_history, a.palette.primary), null, null, null);
      resume.setCompoundDrawablePadding(a.dp(6));
      a.body.addView(resume, rowLayout(a, 8));
    }
    a.body.addView(new Space(a), new LinearLayout.LayoutParams(-1, a.dp(8)));
  }

  private void shortcut(LinearLayout row, int icon, String label, Runnable action) {
    LinearLayout tile = new LinearLayout(a);
    tile.setGravity(Gravity.CENTER);
    tile.setMinimumHeight(a.dp(60));
    tile.setBackground(ExpressiveTheme.clickable(a, ExpressiveTheme.card(a)));
    tile.addView(decorativeIcon(a, icon, a.palette.primary));
    TextView title = text(a, label, 16, a.palette.onSurface);
    ExpressiveTheme.emphasize(title, 600);
    title.setPaddingRelative(a.dp(8), a.dp(8), 0, a.dp(8));
    tile.addView(title);
    MaterialComponents.action(tile, label, action);
    row.addView(tile, new LinearLayout.LayoutParams(0, -2, 1));
  }

  private final class Selector {
    final String label;
    final String[] choices;
    final Button button;
    int current;

    Selector(LinearLayout box, String label, List<String> values) {
      this.label = label;
      choices = values.toArray(new String[0]);
      button = a.button(label(), () -> new AlertDialog.Builder(a).setTitle(label)
          .setSingleChoiceItems(choices, current, (d, index) -> {
            select(index);
            d.dismiss();
          }).setNegativeButton("取消", null).show());
      button.setCompoundDrawablesRelativeWithIntrinsicBounds(null, null,
          symbol(a, R.drawable.ic_chevron_end, a.palette.onSurfaceVariant), null);
      a.settingsRow(box, button, a.palette.onSurface, a.palette.surfaceLow);
    }

    String label() {
      return label + "  ·  " + choices[current];
    }

    void select(int index) {
      current = index;
      button.setText(label());
    }

    String value() {
      return current == 0 ? null : choices[current];
    }
  }

  private Selector selector(LinearLayout box, String title, String key, List<JSONObject> pool) {
    Set<String> values = new LinkedHashSet<>();
    for (JSONObject q : pool) if (!q.optString(key).isEmpty()) values.add(q.optString(key));
    List<String> choices = new ArrayList<>();
    choices.add(values.isEmpty() ? "全部（未设置）" : "全部");
    choices.addAll(values);
    Selector s = new Selector(box, title, choices);
    s.button.setEnabled(!values.isEmpty());
    return s;
  }

  private EditText number(LinearLayout row, String title, String value) {
    LinearLayout col = new LinearLayout(a);
    col.setOrientation(LinearLayout.VERTICAL);
    if (row.getChildCount() > 0) row.addView(new Space(a), new LinearLayout.LayoutParams(a.dp(8), 1));
    row.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
    EditText input = labeledField(a, col, title, value);
    input.setInputType(InputType.TYPE_CLASS_NUMBER);
    input.setSingleLine(true);
    input.setSelectAllOnFocus(true);
    input.setPadding(a.dp(10), a.dp(6), a.dp(10), a.dp(6));
    return input;
  }

  private static int read(EditText input, int fallback) {
    String value = input.getText().toString().trim();
    if (value.isEmpty()) return fallback;
    try {
      int n = Integer.parseInt(value);
      if (n >= 0 && n <= 1_000_000) return n;
    } catch (NumberFormatException ignored) {
      // Display the same validation error for overflowing input.
    }
    return -1;
  }

  static List<JSONObject> filter(JSONArray items, int first, int last, String chapter, String type,
      String difficulty, String group) {
    List<JSONObject> pool = new ArrayList<>();
    for (int i = first - 1; i < last; i++) {
      JSONObject q = items.optJSONObject(i);
      if (CutQuestions.contains(q)) continue;
      if (chapter != null && !chapter.equals(q.optString("chapter"))) continue;
      if (type != null && !type.equals(q.optString("type"))) continue;
      if (difficulty != null && !difficulty.equals(q.optString("difficulty"))) continue;
      if (group != null) {
        boolean include = switch (group) {
          case "未做题" -> StudyPlan.unseen(q);
          case "错题" -> q.optInt("wrong") > 0;
          case "顽固错题", "待巩固", "初步掌握", "已掌握" -> StudyPlan.tracked(q) && group.equals(StudyPlan.level(q));
          default -> Notebook.matches(q, group);
        };
        if (!include) continue;
      }
      pool.add(q);
    }
    return pool;
  }

  void targeted() {
    JSONArray items = a.bank.optJSONArray("questions");
    List<JSONObject> pool = StudyPlan.active(a.bank);
    if (pool.isEmpty()) {
      a.toast("暂无可练习题目，可去斩题库恢复");
      return;
    }
    LinearLayout box = a.settingsContent();
    AlertDialog dialog = a.settingsDialog("专项练习", box, "取消", null);
    Selector chapter = selector(box, "章节", "chapter", pool);
    Selector type = selector(box, "题型", "type", pool);
    Selector difficulty = selector(box, "难度", "difficulty", pool);
    Selector group = new Selector(box, "范围", Arrays.asList("全部", "未做题", "错题", "收藏", "有笔记",
        "不确定", "重点", "有争议", "顽固错题", "待巩固", "初步掌握", "已掌握"));
    LinearLayout row = new LinearLayout(a);
    box.addView(row);
    EditText start = number(row, "起始题号", "1");
    EditText end = number(row, "结束题号", String.valueOf(items.length()));
    EditText count = number(row, "题数", "");
    count.setHint("全部");
    box.addView(text(a, "按题库原顺序编号，跳过已斩题。题数不足时取全部匹配题目。", 13,
        a.palette.onSurfaceVariant), rowLayout(a, 8));
    CheckBox shuffle = new CheckBox(a);
    shuffle.setText("随机抽取");
    a.settingsRow(box, shuffle, a.palette.onSurface, a.palette.surfaceLow);
    for (String mode : new String[] {StudySession.TARGETED, StudySession.RECITE}) {
      boolean practice = mode.equals(StudySession.TARGETED);
      Button launch = a.button(practice ? "开始练习" : "按此条件背题", () -> {
        int first = read(start, 1), last = read(end, items.length()), n = read(count, items.length());
        if (first < 1 || first > last || last > items.length() || n < 1) {
          a.toast("请检查起止题号（1–" + items.length() + "）和题数");
          return;
        }
        List<JSONObject> match = filter(items, first, last, chapter.value(), type.value(),
            difficulty.value(), group.value());
        if (match.isEmpty()) {
          a.toast("没有符合条件的题目，请调整筛选范围");
          return;
        }
        if (shuffle.isChecked()) Collections.shuffle(match);
        dialog.dismiss();
        StudySession.start(a, mode, match.subList(0, Math.min(n, match.size())));
      });
      if (practice) primary(a, launch);
      box.addView(launch, rowLayout(a, 10));
    }
    dialog.show();
  }

  void review() {
    List<JSONObject> pool = StudyPlan.active(a.bank);
    long day = StudyPlan.today();
    List<JSONObject> due = StudyPlan.dueList(pool, day);
    LinearLayout box = a.settingsContent();
    AlertDialog dialog = a.settingsDialog("智能复习", box, "关闭", null);
    TextView summary = text(a, "今日待复习 " + due.size() + " 题", 19, a.palette.onSurface);
    ExpressiveTheme.emphasize(summary, 650);
    box.addView(summary);
    box.addView(text(a, "错题和“不确定”的题目进入复习。到期答对后，间隔依次为 1、3、7、15、30 天。答错当天重练，连续三轮答对记为已掌握。", 14,
        a.palette.onSurfaceVariant), rowLayout(a, 8));
    Button today = a.button("复习到期题", () -> {
      dialog.dismiss();
      StudySession.start(a, StudySession.REVIEW, due);
    });
    primary(a, today);
    today.setEnabled(!due.isEmpty());
    if (due.isEmpty()) today.setAlpha(.5f);
    box.addView(today, rowLayout(a, 12));
    caption(a, box, "混合练习 · 自定义题数");
    LinearLayout top = new LinearLayout(a), bottom = new LinearLayout(a);
    box.addView(top);
    box.addView(bottom);
    EditText[] fields = {number(top, "高频错题", "12"), number(top, "到期题", "8"),
        number(bottom, "未做题", "6"), number(bottom, "已掌握", "4")};
    box.addView(text(a, "自动去重，优先用到期题补足缺额，再从其余题目抽取。已斩题不会加入。", 13,
        a.palette.onSurfaceVariant), rowLayout(a, 10));
    Button mix = a.button("开始混合练习", () -> {
      int[] quota = new int[4];
      for (int i = 0; i < fields.length; i++) {
        quota[i] = read(fields[i], 0);
        if (quota[i] < 0) {
          fields[i].setError("请输入有效题数");
          return;
        }
      }
      if (Arrays.stream(quota).sum() == 0) {
        a.toast("请至少选择 1 题");
        return;
      }
      dialog.dismiss();
      StudySession.start(a, StudySession.REVIEW, StudyPlan.mix(pool, quota, day));
    });
    box.addView(mix, rowLayout(a, 12));
    dialog.show();
  }
}
