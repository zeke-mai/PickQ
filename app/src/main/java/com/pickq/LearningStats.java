package com.pickq;

import static com.pickq.MaterialComponents.*;

import android.view.Gravity;
import android.widget.*;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.*;
import org.json.*;

final class LearningStats {
  private final MainActivity a;
  private final boolean all;
  private final Map<String, Counts> days = new HashMap<>(), chapters = new HashMap<>();
  private final Counts total = new Counts();
  private YearMonth month = YearMonth.now();

  static final class Counts {
    int attempts, graded, right;

    void add(JSONObject record) {
      attempts += record.optInt("attempts");
      graded += record.optInt("graded");
      right += record.optInt("right");
    }

    int rate() {
      return graded == 0 ? -1 : Math.round(100f * right / graded);
    }

    String accuracy() {
      return graded == 0 ? "—" : rate() + "%";
    }

    String summary() {
      return "作答 " + attempts + " 次    答对 " + right + " / " + graded + "    正确率 " + accuracy();
    }
  }

  static void record(MainActivity a, JSONObject q, Boolean result, long day) {
    JSONObject stats = child(a, a.bank, "learningStats");
    add(a, child(a, child(a, stats, "days"), LocalDate.ofEpochDay(day).toString()), result);
    add(a, child(a, child(a, stats, "chapters"), q.optString("chapter")), result);
  }

  private static JSONObject child(MainActivity a, JSONObject parent, String name) {
    JSONObject obj = parent.optJSONObject(name);
    if (obj == null) {
      obj = new JSONObject();
      a.put(parent, name, obj);
    }
    return obj;
  }

  private static void add(MainActivity a, JSONObject counter, Boolean result) {
    a.put(counter, "attempts", counter.optInt("attempts") + 1);
    if (result != null) a.put(counter, "graded", counter.optInt("graded") + 1);
    if (Boolean.TRUE.equals(result)) a.put(counter, "right", counter.optInt("right") + 1);
  }

  LearningStats(MainActivity activity, boolean all) {
    a = activity;
    this.all = all;
    if (all) {
      for (int i = 0; i < a.banks.length(); i++) read(a.banks.optJSONObject(i));
    } else read(a.bank);
  }

  private void read(JSONObject bank) {
    JSONObject stats = bank.optJSONObject("learningStats");
    if (stats == null) return;
    collect(stats.optJSONObject("days"), days, "");
    collect(stats.optJSONObject("chapters"), chapters, all ? bank.optString("name") + " · " : "");
  }

  private void collect(JSONObject source, Map<String, Counts> out, String prefix) {
    if (source == null) return;
    Iterator<String> keys = source.keys();
    while (keys.hasNext()) {
      String key = keys.next();
      JSONObject record = source.optJSONObject(key);
      if (record == null) continue;
      out.computeIfAbsent(prefix + key, k -> new Counts()).add(record);
      if (out == days) total.add(record);
    }
  }

  private LinearLayout card() {
    LinearLayout panel = new LinearLayout(a);
    panel.setOrientation(LinearLayout.VERTICAL);
    panel.setBackground(ExpressiveTheme.card(a));
    panel.setPadding(a.dp(12), a.dp(14), a.dp(12), a.dp(14));
    a.body.addView(panel, rowLayout(a, 10));
    return panel;
  }

  void show() {
    a.screen = all ? "statsAll" : "stats";
    a.shell(all ? "学习统计" : "题库统计");
    a.addBack(all ? "返回首页" : "返回题库", a::onBackPressed);
    LinearLayout header = card();
    TextView headline = text(a, "累计学习 " + days.size() + " 天", 21, a.palette.primary);
    ExpressiveTheme.emphasize(headline, 700);
    header.addView(headline);
    header.addView(text(a, total.summary(), 14, a.palette.onSurface), rowLayout(a, 8));
    header.addView(text(a, "从 0.5.0 起统计练习和交卷时的实际作答。未判分的回答只计次数，背题不计入。", 13,
        a.palette.onSurfaceVariant), rowLayout(a, 8));
    section(a, "近 7 天正确率", null);
    LinearLayout trend = card();
    LocalDate today = LocalDate.now();
    for (int i = 6; i >= 0; i--) {
      LocalDate date = today.minusDays(i);
      Counts c = days.getOrDefault(date.toString(), new Counts());
      LinearLayout row = new LinearLayout(a);
      row.setGravity(Gravity.CENTER_VERTICAL);
      row.addView(text(a, i == 0 ? "今天" : date.getMonthValue() + "/" + date.getDayOfMonth(),
          13, a.palette.onSurfaceVariant), new LinearLayout.LayoutParams(a.dp(54), -2));
      ProgressBar bar = new ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal);
      bar.setProgress(Math.max(0, c.rate()));
      row.addView(bar, new LinearLayout.LayoutParams(0, a.dp(16), 1));
      TextView value = text(a, c.accuracy(), 14, a.palette.primary);
      value.setGravity(Gravity.END);
      row.addView(value, new LinearLayout.LayoutParams(a.dp(58), -2));
      trend.addView(row, rowLayout(a, 4));
    }
    section(a, "学习日历", "点日期查看");
    calendar(card());
    section(a, "薄弱章节", "按正确率排序");
    List<String> keys = new ArrayList<>(chapters.keySet());
    keys.removeIf(k -> chapters.get(k).graded == 0);
    keys.sort(Comparator.comparingInt((String k) -> chapters.get(k).rate())
        .thenComparingInt(k -> -chapters.get(k).graded).thenComparing(k -> k));
    if (keys.isEmpty()) card().addView(text(a, "完成有判分的题目后，这里会显示各章节表现。", 14, a.palette.onSurfaceVariant));
    for (String key : keys.subList(0, Math.min(8, keys.size()))) {
      LinearLayout panel = card();
      String chapter = key.isEmpty() || key.endsWith(" · ") ? key + "未分章节" : key;
      panel.addView(text(a, chapter, 16, a.palette.onSurface));
      panel.addView(text(a, chapters.get(key).summary(), 14, a.palette.onSurfaceVariant), rowLayout(a, 6));
      if (!all) panel.addView(a.button("练习本章", () -> {
        List<JSONObject> pool = StudyPlan.active(a.bank);
        pool.removeIf(q -> !key.equals(q.optString("chapter")));
        StudySession.start(a, StudySession.TARGETED, pool);
      }), rowLayout(a, 8));
    }
  }

  private void calendar(LinearLayout panel) {
    panel.removeAllViews();
    LinearLayout nav = new LinearLayout(a);
    nav.setGravity(Gravity.CENTER_VERTICAL);
    ImageButton prev = iconButton(a, R.drawable.ic_chevron_end, "上个月", () -> {
      month = month.minusMonths(1);
      calendar(panel);
    });
    prev.setRotation(180);
    nav.addView(prev);
    TextView title = text(a, month.getYear() + " 年 " + month.getMonthValue() + " 月", 16, a.palette.onSurface);
    title.setGravity(Gravity.CENTER);
    nav.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
    ImageButton next = iconButton(a, R.drawable.ic_chevron_end, "下个月", () -> {
      month = month.plusMonths(1);
      calendar(panel);
    });
    next.setEnabled(month.isBefore(YearMonth.now()));
    next.setAlpha(next.isEnabled() ? 1 : .3f);
    nav.addView(next);
    panel.addView(nav);
    LocalDate today = LocalDate.now();
    TextView detail = text(a, "", 14, a.palette.primary);
    int offset = month.atDay(1).getDayOfWeek().getValue() - 1;
    LinearLayout row = null;
    for (int i = -7; i < month.lengthOfMonth() + offset + 6; i++) {
      if (i % 7 == 0) {
        if (i >= month.lengthOfMonth() + offset) break;
        row = new LinearLayout(a);
        panel.addView(row);
      }
      int n = i - offset + 1;
      TextView cell = text(a, i < 0 ? "一二三四五六日".substring(i + 7, i + 8) : "", 13, a.palette.onSurfaceVariant);
      cell.setGravity(Gravity.CENTER);
      LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, a.dp(36), 1);
      lp.setMargins(a.dp(1), a.dp(2), a.dp(1), a.dp(2));
      row.addView(cell, lp);
      if (n < 1 || n > month.lengthOfMonth()) continue;
      LocalDate date = month.atDay(n);
      Counts counts = days.getOrDefault(date.toString(), new Counts());
      cell.setText(String.valueOf(n));
      if (counts.attempts > 0) {
        cell.setBackground(ExpressiveTheme.surface(a, a.palette.primaryContainer, 12));
        cell.setTextColor(a.palette.primary);
      }
      if (date.isAfter(today)) cell.setAlpha(.4f);
      else {
        cell.setContentDescription(date + "，" + counts.summary());
        String summary = date + "\n" + counts.summary();
        cell.setOnClickListener(v -> detail.setText(summary));
        if (today.equals(date) || n == 1) detail.setText(summary);
      }
    }
    panel.addView(detail, rowLayout(a, 8));
  }
}
