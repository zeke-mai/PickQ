package com.pickq;

import android.app.AlertDialog;
import android.widget.TextView;
import java.math.BigDecimal;
import java.util.*;
import org.json.*;

/** One unfinished paper per bank. Only IDs, awarded weights, order and answers are duplicated. */
final class ExamDraft {
  private final MainActivity a;
  private TextView timer;
  private final Runnable ticker = this::tick;
  private AlertDialog prompt;
  JSONObject state;
  private long deadline;
  java.util.function.LongSupplier clock = System::currentTimeMillis;

  ExamDraft(MainActivity activity) { a = activity; }

  void begin(Map<String, BigDecimal> points, int minutes) {
    state = new JSONObject();
    JSONArray ids = new JSONArray();
    JSONObject weights = new JSONObject();
    for (JSONObject q : a.questions) {
      ids.put(a.id(q));
      a.put(weights, a.id(q), points.get(a.id(q)).toPlainString());
    }
    deadline = minutes == 0 ? 0 : clock.getAsLong() + minutes * 60000L;
    a.put(state, "deadline", deadline);
    a.put(state, "ids", ids);
    a.put(state, "weights", weights);
    a.put(state, "answers", new JSONObject());
    a.put(state, "orders", new JSONObject());
    a.put(state, "marks", new JSONObject());
    a.put(a.bank, "activeExam", state);
    a.save();
  }

  void choose() {
    JSONObject saved = a.bank.optJSONObject("activeExam");
    if (saved == null) {
      a.examFlow.setup();
      return;
    }
    new AlertDialog.Builder(a).setTitle("未完成的考试")
        .setMessage("继续上次考试会恢复题序、分值和已填答案。限时试卷按原截止时间交卷。")
        .setPositiveButton("继续考试", (d, w) -> resume(saved))
        .setNegativeButton("放弃并重新组卷", (d, w) -> new AlertDialog.Builder(a)
            .setMessage("确认删除这份未交卷的试卷及答案？")
            .setNegativeButton("取消", null).setPositiveButton("放弃", (x, y) -> {
              a.bank.remove("activeExam");
              a.save();
              a.bankPage();
              a.examFlow.setup();
            }).show())
        .setNeutralButton("取消", null).show();
  }

  boolean reopenTimed() {
    for (int i = 0; i < a.banks.length(); i++) {
      JSONObject bank = a.banks.optJSONObject(i);
      JSONObject saved = bank.optJSONObject("activeExam");
      if (saved == null || (saved.optLong("deadline") == 0 && !saved.optBoolean("submitted"))) continue;
      a.bank = bank;
      return resume(saved);
    }
    return false;
  }

  boolean resume(JSONObject saved) {
    Map<String, JSONObject> lookup = new HashMap<>();
    for (JSONObject q : StudyPlan.active(a.bank)) lookup.put(a.id(q), q);
    ArrayList<JSONObject> paper = new ArrayList<>();
    Map<String, BigDecimal> weights = new HashMap<>();
    Map<String, String> answers = new HashMap<>();
    Map<String, List<String>> order = new HashMap<>();
    try {
      JSONArray ids = saved.getJSONArray("ids");
      saved.getJSONObject("marks");
      for (int i = 0; i < ids.length(); i++) {
        String id = ids.getString(i);
        JSONObject q = lookup.remove(id);
        if (q == null) throw new IllegalArgumentException();
        paper.add(q);
        weights.put(id, ExamAllocation.readExamScore(saved.getJSONObject("weights").getString(id)));
        String response = saved.getJSONObject("answers").optString(id);
        if (!response.isEmpty()) answers.put(id, response);
        JSONArray keys = saved.getJSONObject("orders").optJSONArray(id);
        if (keys != null && a.choice(q)) {
          List<String> list = new ArrayList<>();
          for (int k = 0; k < keys.length(); k++) list.add(keys.getString(k));
          if (list.size() != new HashSet<>(list).size() || list.size() != q.getJSONObject("options").length())
            throw new IllegalArgumentException();
          for (String k : list) if (!q.getJSONObject("options").has(k)) throw new IllegalArgumentException();
          order.put(id, list);
        }
      }
      if (paper.isEmpty()) throw new IllegalArgumentException();
    } catch (JSONException | IllegalArgumentException error) {
      a.toast("试卷数据不完整或题目已变更，请恢复已斩题或重新组卷");
      return false;
    }
    state = saved;
    deadline = saved.optLong("deadline");
    a.examFlow.restorePoints(weights);
    a.questions = paper;
    a.examAnswers = answers;
    a.orders = order;
    a.pendingAnswers.clear();
    a.session = null;
    a.randomPractice = a.mistakePractice = a.review = false;
    a.exam = true;
    a.index = Math.max(0, Math.min(paper.size() - 1, saved.optInt("index")));
    a.practice();
    if (saved.optBoolean("submitted") || expired()) a.examFlow.finish();
    return true;
  }

  boolean active() {
    return state != null && a.exam && !a.review && a.screen.equals("practice");
  }

  boolean expired() {
    return deadline > 0 && clock.getAsLong() >= deadline;
  }

  void savePosition() {
    if (!active()) return;
    a.put(state, "index", a.index);
    a.saveWhenIdle();
  }

  void order(String id, List<String> keys) {
    if (!active()) return;
    a.put(state.optJSONObject("orders"), id, new JSONArray(keys));
    a.saveWhenIdle();
  }

  String answer(String id, String value) {
    if (active() && (expired() || state.optBoolean("submitted"))) return a.examAnswers.get(id);
    String old = value.isEmpty() ? a.examAnswers.remove(id) : a.examAnswers.put(id, value);
    if (active()) {
      a.put(state.optJSONObject("answers"), id, value.isEmpty() ? null : value);
      a.saveWhenIdle();
    }
    return old;
  }

  void attach(TextView clock) {
    timer = clock;
    if (deadline != 0 && active()) {
      a.ui.removeCallbacks(ticker);
      a.ui.post(ticker);
    } else clock.setVisibility(android.view.View.GONE);
  }

  void tick() {
    a.ui.removeCallbacks(ticker);
    if (!active() || deadline == 0 || state.optBoolean("submitted")) return;
    long left = deadline - clock.getAsLong();
    if (left <= 0) {
      a.examFlow.finish();
      return;
    }
    long s = (left + 999) / 1000;
    timer.setText(String.format(Locale.ROOT, "剩余时间  %02d:%02d:%02d", s / 3600, s / 60 % 60, s % 60));
    timer.setTextColor(left <= 60000 ? a.palette.incorrect : a.palette.primary);
    a.ui.postDelayed(ticker, Math.min(1000, left));
  }

  void submitPrompt() {
    prompt = new AlertDialog.Builder(a).setMessage("确认交卷？未答题按零分计。")
        .setPositiveButton("交卷", (d, w) -> a.examFlow.finish())
        .setNegativeButton("继续答题", null).show();
  }

  void leave() {
    AlertDialog.Builder builder = new AlertDialog.Builder(a)
        .setMessage(deadline == 0 ? "保存后可从题库继续本场考试。" : "限时考试离开后仍继续计时，到期自动交卷。")
        .setNegativeButton("继续答题", null)
        .setPositiveButton("保存并离开", (d, w) -> {
          if (!active()) return;
          savePosition();
          if (!a.save()) return;
          if (deadline > 0) a.moveTaskToBack(true);
          else {
            reset();
            a.exam = false;
            a.bankPage();
          }
        });
    prompt = builder.show();
  }

  void stopTimer() {
    a.ui.removeCallbacks(ticker);
    if (prompt != null) prompt.dismiss();
    if (a.questionOverview != null) a.questionOverview.dismiss();
    prompt = null;
    timer = null;
  }

  void reset() {
    stopTimer();
    state = null;
    deadline = 0;
  }
}
