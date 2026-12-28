package com.pickq;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

import android.app.AlertDialog;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import java.nio.file.Files;
import java.util.*;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowAlertDialog;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28)
public class StudyTest {
  private ActivityController<MainActivity> controller;
  private MainActivity a;
  private JSONArray qs;

  @Before public void setup() throws Exception {
    RuntimeEnvironment.getApplication().getSharedPreferences("settings", 0)
        .edit().clear().putBoolean("updates", false).commit();
    controller = Robolectric.buildActivity(MainActivity.class).setup().visible();
    a = controller.get();
    qs = new JSONArray();
    for (int i = 0; i < 6; i++) {
      qs.put(new JSONObject().put("id", "q" + i).put("type", "多选题").put("title", "Question " + i)
          .put("chapter", i < 3 ? "一" : "二").put("difficulty", i % 2 == 0 ? "难" : "易")
          .put("options", new JSONObject().put("A", "a").put("B", "b").put("C", "c"))
          .put("answer", "AC").put("explanation", "选第一和第三个"));
    }
    a.bank = new JSONObject().put("id", "study").put("name", "复习").put("questions", qs);
    a.banks = new JSONArray().put(a.bank);
    a.bankPage();
  }

  @After public void finish() {
    controller.pause().stop().destroy();
  }

  private View find(View root, String key) {
    if (key.contentEquals(String.valueOf(root.getContentDescription()))
        || root instanceof TextView text && key.contentEquals(text.getText())) return root;
    if (root instanceof ViewGroup group) {
      for (int i = 0; i < group.getChildCount(); i++) {
        View item = find(group.getChildAt(i), key);
        if (item != null) return item;
      }
    }
    return null;
  }

  private AlertDialog dialog() {
    shadowOf(Looper.getMainLooper()).idle();
    return ShadowAlertDialog.getLatestAlertDialog();
  }

  @Test public void bothStudyShortcutsHaveUsableTouchTargetsOnNarrowScreens() {
    a.root.measure(View.MeasureSpec.makeMeasureSpec(a.dp(320), View.MeasureSpec.EXACTLY),
        View.MeasureSpec.makeMeasureSpec(a.dp(580), View.MeasureSpec.EXACTLY));
    a.root.layout(0, 0, a.dp(320), a.dp(580));
    for (String title : List.of("背题模式", "专项练习")) {
      View button = find(a.body, title);
      assertTrue(button.isClickable());
      assertTrue(button.getHeight() >= a.dp(48));
      assertTrue(button.getWidth() >= a.dp(104));
    }
  }

  @Test public void recitingDisplaysSolutionsWithoutSelectingGradingOrOverwriting() throws Exception {
    JSONObject first = qs.getJSONObject(0).put("response", "B").put("wrong", 4);
    qs.getJSONObject(1).put("type", "简答题").put("answer", "参考解法");
    qs.getJSONObject(2).put("cut", true);
    String original = qs.toString();
    find(a.body, "背题模式").performClick();
    assertTrue(a.reciting());
    assertEquals(5, a.questions.size());
    View page = a.practicePages.get(0).view;
    assertNotNull(find(page, "参考答案：AC"));
    assertNotNull(find(page, "选第一和第三个"));
    assertNull(find(page, "提交答案"));
    assertNull(find(page, "+ 漏选"));
    assertEquals(View.GONE, a.resultStats.getChildAt(0).getVisibility());
    page.findViewWithTag("B").performClick();
    a.draft = "B";
    a.submit(first);
    a.record(first, false);
    assertFalse(PracticeResults.complete(a));
    a.jumpToQuestion(1);
    assertNotNull(find(a.practicePages.get(1).view, "参考答案：参考解法"));
    a.showQuestionOverview();
    assertNull(find(a.questionOverview.getWindow().getDecorView(), "答错"));
    a.questionOverview.dismiss();
    a.bankPage();
    StudySession.resume(a, "背题模式");
    assertEquals(1, a.index);
    assertEquals(original, qs.toString());
    a.bankPage();
    a.startPractice(false);
    assertEquals("B", a.answer(first));
  }

  @Test public void filtersUseBankNumbersAndCanCombinePersonalMarksAndDifficulty() throws Exception {
    qs.getJSONObject(0).put("starred", true);
    JSONObject wanted = qs.getJSONObject(2).put("starred", true).put("mark", "重点");
    qs.getJSONObject(4).put("starred", true).put("cut", true);
    assertEquals(List.of(wanted), StudyTools.filter(qs, 2, 6, "一", "多选题", "难", "收藏"));
    assertEquals(List.of(wanted), StudyTools.filter(qs, 1, 6, null, null, null, "重点"));
    assertTrue(StudyTools.filter(qs, 1, 6, null, null, "易", "收藏").isEmpty());
    find(a.body, "专项练习").performClick();
    AlertDialog setup = dialog();
    View body = setup.getWindow().getDecorView();
    find(body, "章节  ·  全部").performClick();
    AlertDialog chapters = dialog();
    chapters.getListView().performItemClick(null, 2, 2);
    shadowOf(Looper.getMainLooper()).idle();
    find(body, "开始练习").performClick();
    assertEquals("专项练习", a.session.title);
    assertEquals(List.of(qs.getJSONObject(3), qs.getJSONObject(5)), a.questions);
  }

  @Test public void sessionsIsolateResultsResumeByIdAndHandleCutOfLastQuestion() throws Exception {
    JSONObject first = qs.getJSONObject(0).put("response", "AC").put("right", true);
    a.prefs.edit().putInt("position:study", 4).commit();
    StudySession.start(a, "专项练习", StudyPlan.active(a.bank));
    assertEquals("", a.answer(first));
    a.draft = "B";
    a.submit(first);
    assertEquals("B", a.answer(first));
    assertFalse(a.result(first).getBoolean("right"));
    assertEquals(1, first.getInt("wrong"));
    assertEquals("AC", first.getString("response"));
    assertTrue(first.getBoolean("right"));
    a.jumpToQuestion(3);
    a.bankPage();
    a.study.review();
    find(dialog().getWindow().getDecorView(), "复习到期题").performClick();
    assertEquals(List.of(first), a.questions);
    assertEquals("", a.answer(first));
    a.draft = "AC";
    a.submit(first);
    assertTrue(PracticeResults.complete(a));
    assertEquals(1, first.getInt("reviewStage"));
    assertFalse(StudyPlan.due(first, StudyPlan.today()));
    dialog().dismiss();
    a.bankPage();
    qs.getJSONObject(1).put("cut", true);
    qs.remove(2);
    assertTrue(a.save());
    a.banks = new JSONArray(new String(Files.readAllBytes(new java.io.File(a.getFilesDir(), "banks.json").toPath()),
        java.nio.charset.StandardCharsets.UTF_8));
    a.bank = a.banks.getJSONObject(0);
    StudySession.resume(a, "专项练习");
    assertEquals("q3", a.id(a.questions.get(a.index)));
    assertEquals("B", a.answer(a.questions.get(0)));
    assertEquals(4, a.prefs.getInt("position:study", 0));
    a.bankPage();
    StudySession.resume(a, "智能复习");
    a.cutCurrentQuestion();
    assertEquals("bank", a.screen);
    assertNull(StudySession.saved(a.bank, "智能复习"));
    assertNotNull(StudySession.saved(a.bank, "专项练习"));
  }

  @Test public void annotationActionsKeepDraftPersistAndNeverShowInExam() throws Exception {
    a.startPractice(false);
    JSONObject q = qs.getJSONObject(0);
    View page = a.practicePages.get(0).view;
    page.findViewWithTag("A").performClick();
    find(page, "收藏本题").performClick();
    assertNotNull(find(page, "取消收藏"));
    find(page, "标记本题").performClick();
    dialog().getListView().performItemClick(null, 1, 1);
    find(page, "添加笔记").performClick();
    AlertDialog note = dialog();
    ((EditText) find(note.getWindow().getDecorView(), "笔记内容")).setText("检查单位\n再核对符号");
    note.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
    shadowOf(Looper.getMainLooper()).idle();
    assertEquals("A", a.draft);
    assertEquals("检查单位\n再核对符号", q.getString("note"));
    assertEquals("不确定", q.getString("mark"));
    assertTrue(StudyPlan.due(q, StudyPlan.today()));
    assertTrue(Notebook.matches(q, "收藏"));
    assertTrue(Notebook.matches(q, "有笔记"));
    assertTrue(a.save());
    a.bankPage();
    a.notebook.show();
    AlertDialog book = dialog();
    assertEquals("练习本组 · 1 题", book.getButton(AlertDialog.BUTTON_POSITIVE).getText().toString());
    book.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
    shadowOf(Looper.getMainLooper()).idle();
    assertEquals("收藏练习", a.session.title);
    assertEquals(List.of(q), a.questions);
    a.bankPage();
    a.exam = true;
    a.practice();
    assertNull(find(a.practicePages.get(0).view, "取消收藏"));
    assertNull(find(a.practicePages.get(0).view, "查看或编辑笔记"));
  }

  @Test public void reviewOnlyAdvancesOnDueDaysAndMistakesResetTheInterval() throws Exception {
    JSONObject q = new JSONObject().put("wrong", 3);
    assertEquals("顽固错题", StudyPlan.level(q));
    long day = 20000;
    for (int days : new int[] {1, 3, 7, 15, 30, 30}) {
      assertTrue(StudyPlan.due(q, day));
      StudyPlan.record(q, true, day);
      StudyPlan.record(q, true, day);
      day += days;
      assertEquals(day, q.getLong("reviewDue"));
      assertFalse(StudyPlan.due(q, day - 1));
      assertFalse(CutQuestions.contains(q));
    }
    assertEquals("已掌握", StudyPlan.level(q));
    StudyPlan.record(q, false, day - 5);
    assertEquals("顽固错题", StudyPlan.level(q));
    assertTrue(StudyPlan.due(q, day - 5));
    assertEquals(4, q.getInt("wrong"));
    assertEquals(0, q.getInt("reviewStage"));
    q.put("cut", true);
    assertFalse(StudyPlan.due(q, day));
  }

  @Test public void mixedRoundRespectsQuotasAndFillsOnlyWithUniqueActiveQuestions() throws Exception {
    long day = 10000;
    JSONObject repeated = qs.getJSONObject(0).put("wrong", 4);
    JSONObject due = qs.getJSONObject(1).put("wrong", 1);
    JSONObject known = qs.getJSONObject(2).put("reviewStage", 3).put("reviewDue", day + 3).put("practiced", true);
    qs.getJSONObject(3).put("cut", true);
    qs.getJSONObject(4).put("response", "AC");
    JSONObject unseen = qs.getJSONObject(5);
    List<JSONObject> pool = StudyPlan.active(a.bank);
    List<JSONObject> mixed = StudyPlan.mix(pool, new int[] {1, 1, 1, 1}, day);
    assertEquals(4, mixed.size());
    assertTrue(mixed.containsAll(List.of(repeated, due, known, unseen)));
    assertEquals(5, new HashSet<>(StudyPlan.mix(pool, new int[] {12, 8, 6, 4}, day)).size());
    assertEquals(List.of(repeated), StudyPlan.mix(pool, new int[] {1, 0, 0, 0}, day));
  }
}
