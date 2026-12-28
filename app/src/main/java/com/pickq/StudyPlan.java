package com.pickq;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Review dates are local calendar days. Legacy mistakes enter the queue immediately. */
final class StudyPlan {
  private static final int[] DAYS = {1, 3, 7, 15, 30};
  static final String[] MARKS = {"不确定", "重点", "有争议"};

  private StudyPlan() {}

  static long today() {
    return LocalDate.now().toEpochDay();
  }

  static boolean tracked(JSONObject q) {
    return q.optInt("wrong") > 0 || q.has("reviewDue") || MARKS[0].equals(q.optString("mark"));
  }

  static boolean due(JSONObject q, long today) {
    return !CutQuestions.contains(q) && tracked(q) && q.optLong("reviewDue") <= today;
  }

  static String level(JSONObject q) {
    if (q.optInt("reviewStage") >= 3) return "已掌握";
    if (q.optInt("reviewStage") > 0) return "初步掌握";
    return q.optInt("wrong") >= 3 ? "顽固错题" : "待巩固";
  }

  static String reviewSummary(JSONObject q, long day) {
    if (CutQuestions.contains(q)) return level(q) + "  ·  已斩";
    long days = q.optLong("reviewDue") - day;
    return level(q) + "  ·  " + (days <= 0 ? "今日复习" : days + " 天后复习");
  }

  static void record(JSONObject q, Boolean correct, long day) {
    try {
      q.put("practiced", true);
      if (correct == null) return;
      if (!correct) {
        q.put("wrong", q.optInt("wrong") + 1);
        q.put("reviewDue", day).put("reviewStage", 0);
      } else if (due(q, day)) {
        int stage = Math.min(DAYS.length, Math.max(0, q.optInt("reviewStage")) + 1);
        q.put("reviewStage", stage).put("reviewDue", day + DAYS[stage - 1]);
      }
    } catch (JSONException impossible) {
      throw new IllegalStateException(impossible);
    }
  }

  static boolean unseen(JSONObject q) {
    return !q.optBoolean("practiced") && !q.has("examRight") && q.optInt("wrong") == 0
        && q.optString("response").isEmpty() && q.optString("randomResponse").isEmpty()
        && q.optString("mistakeResponse").isEmpty();
  }

  static List<JSONObject> active(JSONObject bank) {
    List<JSONObject> pool = new ArrayList<>();
    JSONArray items = bank.optJSONArray("questions");
    for (int i = 0; i < items.length(); i++) {
      JSONObject q = items.optJSONObject(i);
      if (!CutQuestions.contains(q)) pool.add(q);
    }
    return pool;
  }

  static List<JSONObject> dueList(List<JSONObject> pool, long today) {
    List<JSONObject> due = new ArrayList<>();
    for (JSONObject q : pool) if (due(q, today)) due.add(q);
    due.sort(Comparator.comparingLong((JSONObject q) -> q.optLong("reviewDue"))
        .thenComparing(Comparator.comparingInt((JSONObject q) -> q.optInt("wrong")).reversed()));
    return due;
  }

  /** Quotas in order: repeated mistakes, due questions, unseen questions, mastered questions. */
  static List<JSONObject> mix(List<JSONObject> pool, int[] quota, long today) {
    List<JSONObject> active = new ArrayList<>(pool);
    active.removeIf(CutQuestions::contains);
    Collections.shuffle(active);
    List<JSONObject> difficult = new ArrayList<>(), unseen = new ArrayList<>(), known = new ArrayList<>();
    for (JSONObject q : active) {
      if (q.optInt("wrong") >= 2 && q.optInt("reviewStage") < 3 && due(q, today)) difficult.add(q);
      if (unseen(q)) unseen.add(q);
      if (q.optInt("reviewStage") >= 3) known.add(q);
    }
    difficult.sort(Comparator.comparingInt((JSONObject q) -> q.optInt("wrong")).reversed());
    Set<JSONObject> picked = new LinkedHashSet<>();
    take(picked, difficult, quota[0]);
    List<JSONObject> due = dueList(active, today);
    take(picked, due, quota[1]);
    take(picked, unseen, quota[2]);
    take(picked, known, quota[3]);
    int total = quota[0] + quota[1] + quota[2] + quota[3];
    take(picked, due, total - picked.size());
    take(picked, active, total - picked.size());
    List<JSONObject> result = new ArrayList<>(picked);
    Collections.shuffle(result);
    return result;
  }

  private static void take(Set<JSONObject> picked, List<JSONObject> source, int count) {
    for (JSONObject q : source) {
      if (count <= 0) break;
      if (picked.add(q)) count--;
    }
  }
}
