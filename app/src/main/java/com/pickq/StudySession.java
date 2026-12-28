package com.pickq;

import android.app.AlertDialog;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONObject;

/** Save question IDs, never copies of questions. Edits, cuts and deletions remain visible on resume. */
final class StudySession {
  private static final JSONObject EMPTY = new JSONObject();
  static final String RECITE = "背题模式", TARGETED = "专项练习", REVIEW = "智能复习", NOTES = "收藏练习";
  static final String[] MODES = {RECITE, TARGETED, REVIEW, NOTES};
  final String title;
  final boolean recite;
  final JSONObject state;
  final JSONObject results;

  private StudySession(String title, JSONObject state) {
    this.title = title;
    this.recite = title.equals(RECITE);
    this.state = state;
    this.results = state.optJSONObject("results");
  }

  JSONObject read(JSONObject q) {
    JSONObject result = results.optJSONObject(q.optString("id"));
    return result == null ? EMPTY : result;
  }

  static JSONObject saved(JSONObject bank, String title) {
    JSONObject rounds = bank.optJSONObject("studyRounds");
    return rounds == null ? null : rounds.optJSONObject(title);
  }

  static void start(MainActivity a, String title, List<JSONObject> source) {
    List<JSONObject> pool = new ArrayList<>(source);
    pool.removeIf(CutQuestions::contains);
    if (pool.isEmpty()) {
      a.toast("没有符合条件的可练习题目");
      return;
    }
    JSONObject old = saved(a.bank, title);
    Runnable create = () -> {
      JSONArray ids = new JSONArray();
      for (JSONObject q : pool) ids.put(a.id(q));
      JSONObject state = new JSONObject();
      a.put(state, "ids", ids);
      a.put(state, "results", new JSONObject());
      a.put(state, "current", ids.optString(0));
      JSONObject rounds = a.bank.optJSONObject("studyRounds");
      if (rounds == null) {
        rounds = new JSONObject();
        a.put(a.bank, "studyRounds", rounds);
      }
      a.put(rounds, title, state);
      a.saveWhenIdle();
      new StudySession(title, state).open(a, pool);
    };
    if (old == null) {
      create.run();
      return;
    }
    new AlertDialog.Builder(a).setTitle(title)
        .setMessage("已有上次进度。开始新一轮将替换该模式的进度，错题和笔记会保留。")
        .setNeutralButton("取消", null)
        .setNegativeButton("继续上次", (d, w) -> resume(a, title))
        .setPositiveButton("开始新一轮", (d, w) -> create.run()).show();
  }

  static void resume(MainActivity a, String title) {
    JSONObject state = saved(a.bank, title);
    if (state == null) return;
    Map<String, JSONObject> lookup = new HashMap<>();
    for (JSONObject q : StudyPlan.active(a.bank)) lookup.put(a.id(q), q);
    List<JSONObject> pool = new ArrayList<>();
    JSONArray ids = state.optJSONArray("ids");
    for (int i = 0; ids != null && i < ids.length(); i++) {
      JSONObject q = lookup.remove(ids.optString(i));
      if (q != null) pool.add(q);
    }
    if (pool.isEmpty()) {
      a.bank.optJSONObject("studyRounds").remove(title);
      a.saveWhenIdle();
      a.bankPage();
      a.toast("上次的题目已删除或已斩，请重新选择");
      return;
    }
    new StudySession(title, state).open(a, pool);
  }

  private void open(MainActivity a, List<JSONObject> pool) {
    a.session = this;
    a.exam = a.review = a.mistakePractice = a.randomPractice = false;
    a.practicePositionKey = null;
    a.orders.clear();
    a.pendingAnswers.clear();
    a.questions.clear();
    a.questions.addAll(pool);
    a.index = 0;
    for (int i = 0; i < pool.size(); i++)
      if (a.id(pool.get(i)).equals(state.optString("current"))) a.index = i;
    a.practice();
  }
}
