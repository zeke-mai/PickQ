package com.pickq;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

import android.app.AlertDialog;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Looper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.TextView;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Map;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowAlertDialog;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28)
public class InteractionTest {
  ActivityController<MainActivity> controller;
  MainActivity activity;

  @Before
  public void setup() throws Exception {
    RuntimeEnvironment.getApplication()
        .getSharedPreferences("settings", 0)
        .edit()
        .clear()
        .putBoolean("updates", false)
        .commit();
    controller = Robolectric.buildActivity(MainActivity.class).setup().visible();
    activity = controller.get();
    JSONArray qs = new JSONArray();
    for (int i = 0; i < 4; i++)
      qs.put(
          new JSONObject()
              .put("id", "q" + i)
              .put("title", "Question " + i)
              .put("type", "多选题")
              .put("answer", "AB")
              .put("options", new JSONObject().put("A", "One").put("B", "Two")));
    activity.bank =
        new JSONObject()
            .put("id", "fixture")
            .put("name", "Example")
            .put("questions", qs)
            .put("folder", "Review");
    activity.banks = new JSONArray().put(activity.bank);
    activity
        .prefs
        .edit()
        .putString("folders", new JSONArray().put("Review").put("Other").toString())
        .commit();
  }

  @After
  public void cleanup() {
    controller.pause().stop().destroy();
  }

  void layout() {
    activity.root.measure(
        View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
        View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY));
    activity.root.layout(0, 0, 1080, 1920);
    shadowOf(Looper.getMainLooper()).idle();
    activity.root.measure(
        View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
        View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY));
    activity.root.layout(0, 0, 1080, 1920);
  }

  void settle() {
    shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1));
    layout();
  }

  View withText(View view, String text) {
    if (view instanceof TextView && ((TextView) view).getText().toString().equals(text)) return view;
    if (view instanceof ViewGroup) {
      ViewGroup group = (ViewGroup) view;
      for (int i = 0; i < group.getChildCount(); i++) {
        View match = withText(group.getChildAt(i), text);
        if (match != null) return match;
      }
    }
    return null;
  }

  @Test
  public void searchFromPracticeJumpsToTheMatchingQuestionAndKeepsTheDraft() {
    activity.startPractice(false);
    View first = activity.practicePages.get(0).view;
    first.findViewWithTag("A").performClick();
    activity.practiceMenu();
    AlertDialog settings = ShadowAlertDialog.getLatestAlertDialog();
    withText(settings.getWindow().getDecorView(), "搜索试题").performClick();
    AlertDialog search = ShadowAlertDialog.getLatestAlertDialog();
    ViewGroup content = (ViewGroup) search.findViewById(android.R.id.custom);
    ViewGroup controls = (ViewGroup) content.getChildAt(0);
    ((android.widget.EditText) controls.getChildAt(0)).setText("question 2");
    android.widget.ListView results = (android.widget.ListView) controls.getChildAt(1);
    assertEquals(1, results.getCount());
    results.performItemClick(null, 0, 0);
    assertEquals(2, activity.index);
    activity.jumpToQuestion(0);
    assertEquals("A", activity.draft);
  }

  @Test
  public void duplicateReviewGroupsSelectionsAndDeletesOnlyConfirmedQuestions() throws Exception {
    JSONArray questions = activity.bank.getJSONArray("questions");
    JSONObject removed = questions.getJSONObject(1);
    removed.put("title", "Question　0").put("answer", "A").put("response", "A");
    questions.getJSONObject(0).put("response", "AB");
    questions.getJSONObject(3).put("title", "Question 2");
    questions.put(new JSONObject(removed.toString()).put("id", "q4"));
    activity.bankPage();
    activity.bankSettings();
    withText(ShadowAlertDialog.getLatestAlertDialog().getWindow().getDecorView(),
        "检查重复题").performClick();
    AlertDialog review = ShadowAlertDialog.getLatestAlertDialog();
    View decor = review.getWindow().getDecorView();
    CheckBox second = (CheckBox) withText(decor, "第 2 题 · 答案 A");
    CheckBox fifth = (CheckBox) withText(decor, "第 5 题 · 答案 A");
    View firstGroup = (View) second.getParent().getParent();
    View secondGroup = (View) withText(decor, "第 3 题 · 答案 AB").getParent().getParent();
    assertSame(firstGroup, fifth.getParent().getParent());
    assertNotSame(firstGroup, secondGroup);
    View edit = withText(firstGroup, "编辑");
    View delete = withText(firstGroup, "删除");
    assertFalse(delete.isEnabled());
    second.setChecked(true);
    assertTrue(edit.isEnabled());
    edit.performClick();
    AlertDialog editor = ShadowAlertDialog.getLatestAlertDialog();
    assertNotNull(withText(editor.getWindow().getDecorView(), "Question　0"));
    editor.cancel();
    fifth.setChecked(true);
    assertFalse(edit.isEnabled());
    assertFalse(withText(secondGroup, "删除").isEnabled());
    delete.performClick();
    shadowOf(Looper.getMainLooper()).idle();
    ShadowAlertDialog.getLatestAlertDialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick();
    shadowOf(Looper.getMainLooper()).idle();
    JSONArray remaining = activity.bank.getJSONArray("questions");
    assertEquals(3, remaining.length());
    assertEquals("AB", remaining.getJSONObject(0).getString("response"));
    assertEquals("q2", remaining.getJSONObject(1).getString("id"));
  }

  @Test
  public void answeredQuestionUsesMathRendererForStoredExplanation() throws Exception {
    JSONObject question = activity.bank.getJSONArray("questions").getJSONObject(0);
    String explanation = "代入 x < 2\n$$\\frac{1}{2} \\pm \\sqrt{x}$$\n可得结果";
    question.put("response", "AB").put("right", true).put("explanation", explanation);
    activity.startPractice(false);
    View heading = withText(activity.practicePages.get(0).view, "解析");
    ExplanationMathView math = (ExplanationMathView) ((ViewGroup) heading.getParent()).getChildAt(1);
    String url = shadowOf(math).getLastLoadedUrl();
    assertEquals("https://pickq-formulas.invalid/explanation.html", url);
    WebResourceResponse page = math.getWebViewClient().shouldInterceptRequest(math, mathRequest(url, true));
    assertEquals(200, page.getStatusCode());
    assertEquals("no-store", page.getResponseHeaders().get("Cache-Control"));
    String document;
    try (java.io.InputStream stream = page.getData()) {
      document = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
    }
    assertTrue(document.contains("x &lt; 2\n$$\\frac{1}{2} \\pm \\sqrt{x}$$\n可得结果"));
    String scriptUrl = Uri.parse(url).buildUpon().path("/render.js").build().toString();
    WebResourceResponse script = math.getWebViewClient().shouldInterceptRequest(math, mathRequest(scriptUrl, false));
    assertEquals("application/javascript", script.getMimeType());
    script.getData().close();
    assertFalse(ExplanationMathView.hasFormula("未闭合 $$x"));
  }

  private WebResourceRequest mathRequest(String url, boolean mainFrame) {
    return new WebResourceRequest() {
      @Override public Uri getUrl() { return Uri.parse(url); }
      @Override public boolean isForMainFrame() { return mainFrame; }
      @Override public boolean isRedirect() { return false; }
      @Override public boolean hasGesture() { return false; }
      @Override public String getMethod() { return "GET"; }
      @Override public Map<String, String> getRequestHeaders() { return java.util.Collections.emptyMap(); }
    };
  }

  @Test
  public void shuffledLabelsKeepGradingAndFeedbackTiedToOptionContent() throws Exception {
    JSONObject question = activity.bank.getJSONArray("questions").getJSONObject(0);
    question.getJSONObject("options").put("C", "Three");
    question.put("chapter", "不显示的章节");
    activity.startPractice(false);
    activity.orders.put("q0", Arrays.asList("C", "A", "B"));
    activity.practice();
    View page = activity.practicePages.get(0).view;
    Button wrong = page.findViewWithTag("C"), correct = page.findViewWithTag("A");
    assertEquals("A  Three", wrong.getText().toString());
    assertEquals("B  One", correct.getText().toString());
    ViewGroup.MarginLayoutParams optionRow =
        (ViewGroup.MarginLayoutParams) ((View) correct.getParent()).getLayoutParams();
    assertEquals(activity.dp(8), optionRow.topMargin);
    assertEquals(activity.dp(18), ((GradientDrawable) correct.getBackground()).getCornerRadius(), 0f);
    assertEquals(Gravity.START, wrong.getGravity() & Gravity.RELATIVE_HORIZONTAL_GRAVITY_MASK);
    assertEquals("", ((TextView) activity.bar.getChildAt(1)).getText().toString());

    CheckBox all = (CheckBox) withText(page, "全选");
    View submit = withText(page, "提交答案");
    assertSame(all.getParent(), submit.getParent());
    assertNotSame(all.getParent(), wrong.getParent());
    assertEquals(ViewGroup.LayoutParams.WRAP_CONTENT, submit.getLayoutParams().width);
    TextView badge = (TextView) withText(page, "多选题");
    TextView title = (TextView) withText(page, "1. Question 0");
    assertNotNull(badge.getBackground());
    assertSame(badge.getParent(), title.getParent());
    android.widget.LinearLayout questionCard = (android.widget.LinearLayout) badge.getParent();
    assertEquals(android.widget.LinearLayout.VERTICAL, questionCard.getOrientation());
    assertEquals(0, questionCard.indexOfChild(badge));
    assertEquals(1, questionCard.indexOfChild(title));
    assertNull(withText(page, "多选题 · 不显示的章节"));
    assertEquals(
        android.util.TypedValue.applyDimension(
            android.util.TypedValue.COMPLEX_UNIT_SP, 17, title.getResources().getDisplayMetrics()),
        title.getTextSize(), 0.01f);
    all.performClick();
    assertEquals("ABC", activity.draft);
    assertEquals("A  Three", wrong.getText().toString());
    assertEquals("B  One", correct.getText().toString());
    assertTrue(wrong.isSelected());
    wrong.performClick();
    assertFalse(all.isChecked());
    assertEquals("B  One", correct.getText().toString());
    assertTrue(correct.isSelected());
    assertEquals(activity.dp(18), ((GradientDrawable) correct.getBackground()).getCornerRadius(), 0f);
    all.performClick();
    all.performClick();
    assertEquals("", activity.draft);
    wrong.performClick();
    correct.performClick();
    submit.performClick();

    page = activity.practicePages.get(0).view;
    assertNotNull(withText(page, "A  Three"));
    assertNotNull(withText((View) page.findViewWithTag("C").getParent(), "× 错选"));
    assertNotNull(withText(page, "B  One"));
    assertEquals(0xff14683c, ((Button) page.findViewWithTag("A")).getCurrentTextColor());
    assertNotNull(withText(page, "C  Two"));
    assertNotNull(withText((View) page.findViewWithTag("B").getParent(), "+ 漏选"));
    TextView reference = (TextView) withText(page, "参考答案：BC");
    TextView selected = (TextView) withText(page, "选择答案：AB");
    assertEquals(0xff14683c, reference.getCurrentTextColor());
    assertEquals(0xffa61d2d, selected.getCurrentTextColor());
    assertEquals(0xffc62828, ((Button) page.findViewWithTag("C")).getCurrentTextColor());
    assertEquals("CA", question.getString("response"));
    assertFalse(question.getBoolean("right"));
  }

  @Test
  public void singleChoiceUsesGreenForCorrectAndRedForWrongWithoutOptionMarkers() throws Exception {
    JSONObject question = activity.bank.getJSONArray("questions").getJSONObject(0);
    question.put("type", "单选题").put("answer", "A");
    activity.startPractice(false);
    View page = activity.practicePages.get(0).view;
    page.findViewWithTag("B").performClick();
    page = activity.practicePages.get(0).view;
    Button correct = page.findViewWithTag("A"), wrong = page.findViewWithTag("B");
    assertEquals("A  One", correct.getText().toString());
    assertEquals("B  Two", wrong.getText().toString());
    assertEquals(0xffc9f0db, ((android.graphics.drawable.GradientDrawable) correct.getBackground()).getColor().getDefaultColor());
    assertEquals(0xffffd7d7, ((android.graphics.drawable.GradientDrawable) wrong.getBackground()).getColor().getDefaultColor());

    question.remove("response");
    activity.practice();
    activity.practicePages.get(0).view.findViewWithTag("A").performClick();
    correct = activity.practicePages.get(0).view.findViewWithTag("A");
    assertEquals("A  One", correct.getText().toString());
    assertEquals(0xffc9f0db, ((android.graphics.drawable.GradientDrawable) correct.getBackground()).getColor().getDefaultColor());
  }

  @Test
  public void judgmentUsesColorsWithoutMissedOptionText() throws Exception {
    JSONObject question = activity.bank.getJSONArray("questions").getJSONObject(0);
    question.put("type", "判断题").put("answer", "A");
    activity.startPractice(false);
    activity.practicePages.get(0).view.findViewWithTag("B").performClick();
    View page = activity.practicePages.get(0).view;
    Button correct = page.findViewWithTag("A"), wrong = page.findViewWithTag("B");
    assertEquals("A  One", correct.getText().toString());
    assertEquals("B  Two", wrong.getText().toString());
    assertEquals(0xffc9f0db, ((GradientDrawable) correct.getBackground()).getColor().getDefaultColor());
    assertEquals(0xffffd7d7, ((GradientDrawable) wrong.getBackground()).getColor().getDefaultColor());
  }

  @Test
  public void submitLabelFitsAndHasSpaceFromSelectAllOnNarrowScreen() {
    activity.startPractice(false);
    View page = activity.practicePages.get(0).view;
    page.measure(
        View.MeasureSpec.makeMeasureSpec(activity.dp(300), View.MeasureSpec.EXACTLY),
        View.MeasureSpec.makeMeasureSpec(activity.dp(500), View.MeasureSpec.EXACTLY));
    page.layout(0, 0, page.getMeasuredWidth(), page.getMeasuredHeight());
    View all = withText(page, "全选");
    Button submit = (Button) withText(page, "提交答案");
    View row = (View) submit.getParent();
    assertEquals(row.getWidth(), submit.getLeft() + submit.getRight(), 1);
    assertTrue(all.getRight() <= submit.getLeft());
    assertTrue(submit.getTop() >= activity.dp(8));
    assertTrue(row.getHeight() - submit.getBottom() >= activity.dp(8));
    assertEquals(1, submit.getLineCount());
    assertEquals(0, submit.getLayout().getEllipsisCount(0));
    assertTrue(submit.getLayout().getLineWidth(0) <= submit.getLayout().getWidth());
  }

  GridView overviewNumbers() {
    return activity.questionOverview.findViewById(R.id.question_overview_grid);
  }

  @Test
  public void overviewShowsHalfScreenAnswerStatesAndJumpsDirectly() throws Exception {
    JSONArray questions = activity.bank.getJSONArray("questions");
    questions.getJSONObject(0).put("response", "AB").put("right", true);
    questions.getJSONObject(1).put("response", "A").put("right", false);
    activity.startPractice(false);
    layout();
    assertNull(withText(activity.resultBar, "题号总览"));
    View firstCounter = activity.resultStats.getChildAt(0);
    assertEquals(activity.resultStats.getWidth(), firstCounter.getLeft() + activity.progressLabel.getRight(), 1);
    assertTrue(activity.progressLabel.performClick());
    assertTrue(activity.questionOverview.isShowing());
    assertEquals(
        activity.dp(activity.getResources().getConfiguration().screenHeightDp) / 2,
        activity.questionOverview.getWindow().getAttributes().height);
    GridView numbers = overviewNumbers();
    assertEquals(4, numbers.getCount());
    View correct = numbers.getAdapter().getView(0, null, numbers);
    View wrong = numbers.getAdapter().getView(1, null, numbers);
    View unanswered = numbers.getAdapter().getView(2, null, numbers);
    assertEquals("第 1 题，答对，当前题", correct.getContentDescription());
    assertEquals("第 2 题，答错", wrong.getContentDescription());
    assertEquals("第 3 题，未答", unanswered.getContentDescription());
    assertEquals(0xffc9f0db, ((GradientDrawable) correct.getBackground()).getColor().getDefaultColor());
    assertEquals(0xffffd7d7, ((GradientDrawable) wrong.getBackground()).getColor().getDefaultColor());
    assertEquals(ExpressiveTheme.SURFACE_CONTAINER, ((GradientDrawable) unanswered.getBackground()).getColor().getDefaultColor());
    numbers.performItemClick(null, 3, 3);
    settle();
    assertNull(activity.questionOverview);
    assertEquals(3, activity.index);
    assertEquals(3, activity.prefs.getInt("position:fixture", -1));
    assertNotNull(withText(activity.practicePages.get(3).view, "4. Question 3"));
    assertTrue(activity.practicePages.size() <= 3);
  }

  @Test
  public void footerSwipeOpensOverviewWithoutRevealingExamResults() {
    activity.startPractice(false);
    activity.exam = true;
    activity.examAnswers.put("q0", "A");
    activity.practice();
    layout();
    long time = android.os.SystemClock.uptimeMillis();
    MotionEvent down = MotionEvent.obtain(time, time, MotionEvent.ACTION_DOWN, 10, activity.dp(42), 0);
    MotionEvent move = MotionEvent.obtain(time, time + 20, MotionEvent.ACTION_MOVE, 10, activity.dp(16), 0);
    MotionEvent up = MotionEvent.obtain(time, time + 40, MotionEvent.ACTION_UP, 10, activity.dp(4), 0);
    activity.resultBar.dispatchTouchEvent(down);
    activity.resultBar.dispatchTouchEvent(move);
    MainActivity.OverviewPanel panel = (MainActivity.OverviewPanel) overviewNumbers().getParent();
    assertEquals(activity.overviewHeight() - activity.dp(26), panel.getTranslationY(), 0.01f);
    assertTrue(panel.shade.getAlpha() > 0 && panel.shade.getAlpha() < 120);
    activity.resultBar.dispatchTouchEvent(up);
    down.recycle();
    move.recycle();
    up.recycle();
    assertTrue(activity.questionOverview.isShowing());
    GridView numbers = overviewNumbers();
    View answered = numbers.getAdapter().getView(0, null, numbers);
    assertEquals("第 1 题，已作答，当前题", answered.getContentDescription());
    assertEquals(ExpressiveTheme.PRIMARY_CONTAINER, ((GradientDrawable) answered.getBackground()).getColor().getDefaultColor());
    activity.questionOverview.dismiss();
  }

  @Test
  public void draggingOverviewDownFadesShadeAndClosesIt() {
    activity.startPractice(false);
    layout();
    activity.showQuestionOverview();
    MainActivity.OverviewPanel panel = (MainActivity.OverviewPanel) overviewNumbers().getParent();
    panel.animate().cancel();
    panel.moveTo(0);
    int openAlpha = panel.shade.getAlpha();
    assertTrue(openAlpha >= 119);
    long time = android.os.SystemClock.uptimeMillis();
    MotionEvent down = MotionEvent.obtain(time, time, MotionEvent.ACTION_DOWN, 10, activity.dp(10), 0);
    MotionEvent move = MotionEvent.obtain(time, time + 20, MotionEvent.ACTION_MOVE, 10, activity.dp(72), 0);
    MotionEvent up = MotionEvent.obtain(time, time + 40, MotionEvent.ACTION_UP, 10, activity.dp(72), 0);
    panel.dispatchTouchEvent(down);
    panel.dispatchTouchEvent(move);
    assertEquals(activity.dp(62), panel.getTranslationY(), 0.01f);
    assertTrue(panel.shade.getAlpha() > 0 && panel.shade.getAlpha() < openAlpha);
    panel.dispatchTouchEvent(up);
    down.recycle();
    move.recycle();
    up.recycle();
    settle();
    assertNull(activity.questionOverview);
    assertEquals(0, panel.shade.getAlpha());
  }

  @Test
  public void tappingOutsideFadesOverviewBeforeDismissal() {
    activity.startPractice(false);
    layout();
    activity.showQuestionOverview();
    settle();
    MainActivity.OverviewDialog sheet = (MainActivity.OverviewDialog) activity.questionOverview;
    assertTrue(sheet.panel.shade.getAlpha() > 0);
    long time = android.os.SystemClock.uptimeMillis();
    MotionEvent outside = MotionEvent.obtain(time, time, MotionEvent.ACTION_DOWN, 10, -activity.dp(40), 0);
    assertTrue(sheet.onTouchEvent(outside));
    outside.recycle();

    assertTrue(sheet.isShowing());
    settle();
    assertNull(activity.questionOverview);
    assertEquals(activity.overviewHeight(), sheet.panel.getTranslationY(), 0.01f);
    assertEquals(0, sheet.panel.shade.getAlpha());
  }

  @Test
  public void randomPracticeKeepsItsOwnAnswersOrderAndPosition() throws Exception {
    activity.prefs.edit().putInt("position:fixture", 2).commit();
    JSONObject existing = activity.bank.getJSONArray("questions").getJSONObject(2);
    existing.put("response", "AB").put("right", true);
    activity.bankPage();
    View random = withText(activity.root, "随机练习");
    assertNotNull(random);
    assertTrue(((View) random.getParent().getParent()).performClick());
    assertTrue(activity.randomPractice);
    assertEquals(0, activity.index);
    assertEquals("", activity.answer(existing));
    assertEquals("已做 0/4", activity.progressLabel.getText().toString());
    HashSet<String> ids = new HashSet<>();
    for (JSONObject q : activity.questions) ids.add(activity.id(q));
    assertEquals(new HashSet<>(Arrays.asList("q0", "q1", "q2", "q3")), ids);
    java.util.ArrayList<JSONObject> randomOrder = new java.util.ArrayList<>(activity.questions);
    layout();
    JSONObject answeredRandomly = activity.questions.get(0);
    activity.draft = "A";
    activity.submit(answeredRandomly);
    assertEquals("A", activity.answer(answeredRandomly));
    assertEquals("已做 1/4", activity.progressLabel.getText().toString());
    activity.move(1);
    settle();
    assertEquals(1, activity.index);
    activity.startPractice(false);
    assertEquals(2, activity.index);
    assertEquals("AB", activity.answer(existing));
    assertEquals("已做 1/4", activity.progressLabel.getText().toString());
    activity.startPractice(true);
    assertEquals(randomOrder, activity.questions);
    assertEquals(1, activity.index);
    assertEquals("A", activity.answer(answeredRandomly));
  }

  @Test
  public void reshuffleStartsFreshWithoutClearingSequentialAnswers() throws Exception {
    for (int i = 0; i < 4; i++) {
      activity.bank.getJSONArray("questions").getJSONObject(i)
          .put("randomResponse", "A")
          .put("randomRight", false)
          .put("wrong", 1);
    }
    activity.startPractice(true);
    layout();
    ArrayList<JSONObject> previous = new ArrayList<>(activity.questions);
    JSONObject answered = previous.get(0);
    answered.put("response", "AB").put("right", true);
    JSONObject inProgress = previous.get(1);
    inProgress.remove("randomResponse");
    inProgress.remove("randomRight");
    activity.practice();
    activity.move(1);
    settle();
    assertEquals(1, activity.index);
    activity.practicePages.get(1).view.findViewWithTag("B").performClick();
    assertEquals("B", activity.pendingAnswers.get(activity.id(inProgress)));

    activity.bar.findViewById(R.id.page_settings).performClick();
    AlertDialog menu = ShadowAlertDialog.getLatestAlertDialog();
    assertTrue(withText(menu.getWindow().getDecorView(), "重新随机").performClick());
    assertFalse(menu.isShowing());
    AlertDialog confirmation = ShadowAlertDialog.getLatestAlertDialog();
    confirmation.getButton(AlertDialog.BUTTON_NEGATIVE).performClick();
    shadowOf(Looper.getMainLooper()).idle();
    assertEquals(previous, activity.questions);
    assertEquals("A", activity.answer(answered));

    activity.bar.findViewById(R.id.page_settings).performClick();
    menu = ShadowAlertDialog.getLatestAlertDialog();
    withText(menu.getWindow().getDecorView(), "重新随机").performClick();
    ShadowAlertDialog.getLatestAlertDialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick();
    shadowOf(Looper.getMainLooper()).idle();
    assertNotEquals(previous, activity.questions);
    assertEquals(new HashSet<>(previous), new HashSet<>(activity.questions));
    assertEquals(0, activity.index);
    assertEquals("", activity.answer(answered));
    assertFalse(answered.has("randomRight"));
    assertEquals("AB", answered.getString("response"));
    assertTrue(answered.getBoolean("right"));
    assertEquals(1, answered.getInt("wrong"));
    assertTrue(activity.pendingAnswers.isEmpty());
    assertEquals("已做 0/4", activity.progressLabel.getText().toString());
    String stored = new String(java.nio.file.Files.readAllBytes(
        new java.io.File(activity.getFilesDir(), "banks.json").toPath()), StandardCharsets.UTF_8);
    assertFalse(stored.contains("randomResponse"));
    assertFalse(stored.contains("randomRight"));

    ArrayList<JSONObject> reshuffled = new ArrayList<>(activity.questions);
    activity.bankPage();
    activity.startPractice(true);
    assertEquals(reshuffled, activity.questions);
    assertEquals(0, activity.index);
    assertEquals("", activity.answer(answered));
  }

  @Test
  public void wrongListShowsReferenceWithoutSelectedAnswerAndStaysOpen() throws Exception {
    JSONArray bankQuestions = activity.bank.getJSONArray("questions");
    JSONObject mostMissed = bankQuestions.getJSONObject(3);
    mostMissed.put("wrong", 3);
    JSONObject randomMiss = bankQuestions.getJSONObject(0);
    activity.startPractice(true);
    activity.index = activity.questions.indexOf(randomMiss);
    activity.practice();
    activity.draft = "A";
    activity.submit(randomMiss);

    activity.wrongPage();
    assertEquals(2, activity.body.getChildCount());
    assertNotNull(withText(activity.body.getChildAt(0), "错 3 次"));
    View randomRow = activity.body.getChildAt(1);
    TextView title = (TextView) withText(randomRow, "Question 0");
    assertEquals(1, title.getMaxLines());
    assertEquals(android.text.TextUtils.TruncateAt.END, title.getEllipsize());
    assertNotNull(withText(randomRow, "错 1 次"));
    View list = activity.root;
    assertTrue(randomRow.performClick());
    AlertDialog detail = ShadowAlertDialog.getLatestAlertDialog();
    View content = detail.getWindow().getDecorView();
    assertNotNull(withText(content, randomMiss.getString("title")));
    assertNotNull(withText(content, "A  One"));
    assertNotNull(withText(content, "B  Two"));
    assertNotNull(withText(content, "参考答案：AB"));
    assertNull(withText(content, "选择答案：A"));
    assertNull(withText(content, "提交答案"));
    detail.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
    shadowOf(Looper.getMainLooper()).idle();
    assertFalse(detail.isShowing());
    assertEquals("wrong", activity.screen);
    assertSame(list, activity.root);
    assertSame(randomRow, activity.body.getChildAt(1));
  }

  @Test
  public void mergingFromBankSettingsCopiesBothSourcesAndKeepsTheirRecords() throws Exception {
    JSONObject first = activity.bank;
    JSONObject original = first.getJSONArray("questions").getJSONObject(0);
    original.put("randomResponse", "A").put("wrong", 2);
    JSONObject second = new JSONObject().put("id", "second").put("name", "Other bank")
        .put("questions", new JSONArray().put(new JSONObject(original.toString())));
    activity.banks.put(second);
    activity.bankSettings();
    AlertDialog settings = ShadowAlertDialog.getLatestAlertDialog();
    assertTrue(withText(settings.getWindow().getDecorView(), "合并题库").performClick());
    AlertDialog chooser = ShadowAlertDialog.getLatestAlertDialog();
    assertEquals(1, chooser.getListView().getCount());
    chooser.getListView().performItemClick(null, 0, chooser.getListView().getItemIdAtPosition(0));
    AlertDialog confirmation = ShadowAlertDialog.getLatestAlertDialog();
    shadowOf(Looper.getMainLooper()).idle();
    confirmation.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
    shadowOf(Looper.getMainLooper()).idle();

    assertEquals(3, activity.banks.length());
    assertSame(first, activity.banks.getJSONObject(0));
    assertSame(second, activity.banks.getJSONObject(1));
    JSONObject merged = activity.bank;
    assertEquals("Example + Other bank", merged.getString("name"));
    assertEquals("Review", merged.getString("folder"));
    JSONArray questions = merged.getJSONArray("questions");
    assertEquals(5, questions.length());
    JSONObject copy = questions.getJSONObject(0);
    assertNotEquals(activity.id(original), activity.id(copy));
    assertNotEquals(activity.id(copy), activity.id(questions.getJSONObject(4)));
    assertEquals("A", copy.getString("randomResponse"));
    assertEquals(2, copy.getInt("wrong"));
    copy.getJSONObject("options").put("A", "Edited");
    assertEquals("One", original.getJSONObject("options").getString("A"));
  }

  @Test
  public void judgmentShuffleIsIndependentInPracticeAndExam() throws Exception {
    JSONObject judgment = new JSONObject().put("type", "判断题");
    JSONObject choice = new JSONObject().put("type", "单选题");
    activity.prefs.edit().putBoolean("shuffle", true).putBoolean("examJudgmentShuffle", true).commit();
    assertFalse(activity.shuffleOptions(judgment));
    assertTrue(activity.shuffleOptions(choice));
    activity.exam = true;
    assertTrue(activity.shuffleOptions(judgment));
    assertFalse(activity.shuffleOptions(choice));
  }

  @Test
  public void legacyJudgmentOptionsStayInOrderWhenReopeningRandomPractice() throws Exception {
    JSONObject question = activity.bank.getJSONArray("questions").getJSONObject(0);
    question.put("type", "单选题").put("answer", "B")
        .put("options", new JSONObject().put("A", "对").put("B", "错"));
    activity.prefs.edit().putBoolean("shuffle", true).putBoolean("judgmentShuffle", true).commit();
    activity.startPractice(true);
    activity.practiceMenu();
    AlertDialog menu = ShadowAlertDialog.getLatestAlertDialog();
    android.widget.Switch shuffle =
        (android.widget.Switch) withText(menu.getWindow().getDecorView(), "判断题选项乱序");
    assertTrue(shuffle.isChecked());
    shuffle.performClick();
    assertFalse(shuffle.isChecked());
    menu.cancel();
    shadowOf(Looper.getMainLooper()).idle();
    activity.bankPage();
    activity.startPractice(true);
    assertFalse(activity.shuffleOptions(question));
    activity.index = activity.questions.indexOf(question);
    activity.practice();
    assertEquals(Arrays.asList("A", "B"), activity.orders.get(activity.id(question)));
    activity.practicePages.get(activity.index).view.findViewWithTag("B").performClick();
    assertTrue(question.getBoolean("randomRight"));
  }

  @Test
  public void practiceResultAppearsWhenAllRandomQuestionsAreAnswered() {
    activity.startPractice(true);
    for (int i = activity.questions.size() - 1; i >= 0; i--) {
      activity.index = i;
      activity.draft = i == 0 ? "A" : "AB";
      activity.submit(activity.questions.get(i));
      if (i > 0) assertNull(ShadowAlertDialog.getLatestAlertDialog());
    }
    AlertDialog result = ShadowAlertDialog.getLatestAlertDialog();
    assertNotNull(withText(result.getWindow().getDecorView(), "75.0%"));
    assertNotNull(withText(result.getWindow().getDecorView(), "共 4 题  ·  答对 3 题  ·  答错 1 题"));
  }

  @Test
  public void exportedBankCanBeImportedWithItsOptionsAndExplanation() throws Exception {
    JSONObject question = activity.bank.getJSONArray("questions").getJSONObject(0);
    question.put("title", "=第一行 < &\n第二行 _x0041_ 😀");
    question.put("explanation", "解析内容 ±2");
    question.getJSONObject("options").put("H", "末项");
    java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream();
    BankWorkbook.write(output, activity.bank.getJSONArray("questions"));
    java.util.List<java.util.Map<String, String>> rows =
        ExcelImporter.readForPreview(new java.io.ByteArrayInputStream(output.toByteArray()));
    assertEquals(4, rows.size());
    assertEquals(question.optString("id"), rows.get(0).get("题目ID"));
    assertEquals(question.optString("title"), rows.get(0).get("题干"));
    assertEquals(question.optString("explanation"), rows.get(0).get("解析"));
    assertEquals("末项", rows.get(0).get("选项H"));
    assertEquals("AB", rows.get(0).get("正确答案"));
  }

  @Test
  public void shareChooserGrantsReadAccessToNamedExcelFile() throws Exception {
    String token = java.util.UUID.randomUUID().toString();
    java.io.File folder = new java.io.File(
        new java.io.File(activity.getCacheDir(), SharedWorkbookProvider.CACHE_DIR), token);
    assertTrue(folder.mkdirs());
    String name = "电气题库 #1.xlsx";
    BankWorkbook.write(new java.io.FileOutputStream(new java.io.File(folder, name)),
        activity.bank.getJSONArray("questions"));
    android.net.Uri uri = new android.net.Uri.Builder().scheme("content")
        .authority(activity.getPackageName() + ".workbooks")
        .appendPath(token).appendPath(name).build();
    android.content.Intent chooser = BankExport.shareChooser(uri);
    android.content.Intent send = chooser.getParcelableExtra(android.content.Intent.EXTRA_INTENT);
    assertEquals(android.content.Intent.ACTION_SEND, send.getAction());
    assertEquals(SharedWorkbookProvider.MIME, send.getType());
    assertEquals(uri, send.getParcelableExtra(android.content.Intent.EXTRA_STREAM));
    assertEquals(uri, send.getClipData().getItemAt(0).getUri());
    assertEquals(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
        send.getFlags() & (android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
            | android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION));

    try (android.database.Cursor row = activity.getContentResolver().query(uri, null, null, null, null)) {
      assertTrue(row.moveToFirst());
      assertEquals(name, row.getString(row.getColumnIndexOrThrow(android.provider.OpenableColumns.DISPLAY_NAME)));
    }
    assertEquals(4, ExcelImporter.readForPreview(activity.getContentResolver().openInputStream(uri)).size());
  }

  @Test
  public void essayKeepsMultilineAnswerAndShowsSeparateExplanation() throws Exception {
    JSONObject q = activity.bank.getJSONArray("questions").getJSONObject(0);
    q.put("type", "论述题").put("answer", "参考内容").put("explanation", "第一点\n第二点");
    activity.startPractice(false);
    View page = activity.practicePages.get(0).view;
    android.widget.EditText field = (android.widget.EditText)
        ((ViewGroup) ((android.widget.ScrollView) page).getChildAt(0)).getChildAt(1);
    assertEquals(activity.dp(168), field.getMinHeight());
    assertTrue((field.getInputType() & android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0);
    activity.prefs.edit().putBoolean("auto", true).apply();
    field.setText("第一段\n第二段");
    assertTrue(withText(page, "提交答案").performClick());
    assertNull(ShadowAlertDialog.getLatestAlertDialog());
    assertEquals("第一段\n第二段", q.getString("response"));
    assertFalse(q.has("right"));
    assertEquals(0, q.optInt("wrong"));
    assertEquals("已做 1/4", activity.progressLabel.getText().toString());
    page = activity.practicePages.get(0).view;
    assertNotNull(withText(page, "你的答案"));
    assertNotNull(withText(page, "第一段\n第二段"));
    assertNotNull(withText(page, "参考内容"));
    View heading = withText(page, "解析");
    View explanation = withText(page, "第一点\n第二点");
    assertSame(heading.getParent(), explanation.getParent());
    assertNotNull(((View) heading.getParent()).getBackground());
    settle();
    assertEquals(0, activity.index);
  }

  @Test
  public void answerComparisonHighlightsOnlyChangedCharactersOnBothSides() {
    CharSequence[] compared = AnswerDifferences.highlight(
        "电流 MA\n电压 36 V", "电流 mA\n电压 36V", activity.palette.difference);
    for (int i = 0; i < compared.length; i++) {
      android.text.Spanned text = (android.text.Spanned) compared[i];
      android.text.style.ForegroundColorSpan[] spans = text.getSpans(
          0, text.length(), android.text.style.ForegroundColorSpan.class);
      assertEquals(1, spans.length);
      assertEquals(0xffb42332, spans[0].getForegroundColor());
      assertEquals(i == 0 ? "M" : "m", text.subSequence(
          text.getSpanStart(spans[0]), text.getSpanEnd(spans[0])).toString());
    }
  }

  @Test
  public void shortAnswersUseMultilineInputAndFillInChecksCase() throws Exception {
    JSONObject shortAnswer = activity.bank.getJSONArray("questions").getJSONObject(0);
    shortAnswer.put("type", "简答题").put("answer", "文本");
    activity.startPractice(false);
    android.widget.EditText field = (android.widget.EditText)
        ((ViewGroup) ((android.widget.ScrollView) activity.practicePages.get(0).view)
            .getChildAt(0)).getChildAt(1);
    assertTrue((field.getInputType() & android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0);
    JSONObject fill = new JSONObject().put("type", "填空题").put("answer", "mA | kV");
    assertTrue(activity.correct(fill, "mA|kV"));
    assertFalse(activity.correct(fill, "MA|kv"));
  }

  @Test
  public void clearAndRepeatRestartsOnlySequentialPractice() throws Exception {
    JSONObject q = activity.bank.getJSONArray("questions").getJSONObject(0);
    q.put("response", "AB").put("right", true).put("randomResponse", "A")
        .put("randomRight", false).put("wrong", 2);
    activity.prefs.edit().putInt("position:fixture", 2).putInt("randomPosition:fixture", 1).apply();
    activity.startPractice(false);
    assertEquals(2, activity.index);
    activity.practiceMenu();
    AlertDialog menu = ShadowAlertDialog.getLatestAlertDialog();
    assertTrue(withText(menu.getWindow().getDecorView(), "清空重练").performClick());
    AlertDialog confirmation = ShadowAlertDialog.getLatestAlertDialog();
    confirmation.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
    shadowOf(Looper.getMainLooper()).idle();
    assertEquals(0, activity.index);
    assertFalse(q.has("response"));
    assertFalse(q.has("right"));
    assertEquals("A", q.getString("randomResponse"));
    assertEquals(2, q.getInt("wrong"));
    activity.startPractice(true);
    assertEquals(1, activity.index);
  }

  @Test
  public void cuttingAndRestoringPreservesAnswersAndFiltersPracticeAndExams() throws Exception {
    JSONObject cut = activity.bank.getJSONArray("questions").getJSONObject(0);
    cut.put("response", "AB").put("right", true).put("wrong", 2);
    activity.startPractice(false);
    Button action = activity.bar.findViewById(R.id.cut_question);
    assertEquals("斩", action.getText().toString());
    assertEquals("斩题", action.getContentDescription());
    assertEquals(activity.bar.indexOfChild(activity.bar.findViewById(R.id.page_settings)) - 1,
        activity.bar.indexOfChild(action));
    assertTrue(action.performClick());
    assertEquals(3, activity.questions.size());
    assertEquals("q1", activity.id(activity.questions.get(activity.index)));
    assertTrue(CutQuestions.contains(cut));
    activity.startPractice(true);
    assertFalse(activity.questions.contains(cut));

    activity.bankPage();
    activity.examFlow.setup();
    AlertDialog setup = ShadowAlertDialog.getLatestAlertDialog();
    assertNotNull(withText(setup.getWindow().getDecorView(), "共 3 题"));
    setup.dismiss();
    activity.cutQuestions.show();
    assertNotNull(withText(activity.body, cut.getString("title")));
    View restore = withText(activity.body, "恢复");
    assertEquals("恢复：" + cut.getString("title"), restore.getContentDescription());
    assertTrue(restore.performClick());
    assertFalse(CutQuestions.contains(cut));
    assertEquals("AB", cut.getString("response"));
    assertEquals(2, cut.getInt("wrong"));
    activity.startPractice(false);
    assertEquals(4, activity.questions.size());
    assertEquals("q1", activity.id(activity.questions.get(activity.index)));
  }

  @Test
  public void overviewAccuracyUsesOnlyAnsweredQuestions() throws Exception {
    JSONArray entries = activity.bank.getJSONArray("questions");
    entries.getJSONObject(0).put("response", "AB").put("right", true);
    entries.getJSONObject(1).put("response", "A").put("right", false);
    activity.startPractice(false);
    layout();
    activity.showQuestionOverview();
    assertNotNull(withText(activity.questionOverview.getWindow().getDecorView(), "50.0%"));
  }

  @Test
  public void automaticExamScoresUpdateWithCountsAndAddUpExactly() {
    activity.examFlow.setup();
    AlertDialog setup = ShadowAlertDialog.getLatestAlertDialog();
    View content = setup.getWindow().getDecorView();
    ((CheckBox) withText(content, "按总分自动分配")).setChecked(true);
    android.widget.EditText count = content.findViewById(withText(content, "抽取题数").getLabelFor());
    android.widget.EditText perQuestion = content.findViewById(withText(content, "每题分值").getLabelFor());
    count.setText("3");
    assertEquals("33.33 / 33.34", perQuestion.getText().toString());
    shadowOf(Looper.getMainLooper()).idle();
    setup.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
    assertTrue(activity.exam);
    assertEquals(3, activity.questions.size());
    for (int i = 0; i < activity.questions.size(); i++) {
      activity.index = i;
      activity.practice();
      View page = activity.practicePages.get(i).view;
      assertNull(withText(page, "保存答案"));
      assertTrue(withText(page, "全选").performClick());
      assertEquals("AB", activity.answer(activity.questions.get(i)));
    }
    activity.examFlow.finish();
    AlertDialog result = ShadowAlertDialog.getLatestAlertDialog();
    assertNotNull(withText(result.getWindow().getDecorView(), "100 / 100 分"));
    activity.examFlow.finish();
    assertEquals(1, activity.bank.optJSONArray("examHistory").length());
    result.dismiss();
    activity.examFlow.showHistory();
    assertNotNull(withText(activity.body, "100 / 100 分"));
    assertTrue(withText(activity.body, "100 / 100 分").getParent() instanceof ViewGroup);
  }

  private void startExam(int minutes) {
    activity.examFlow.setup();
    AlertDialog setup = ShadowAlertDialog.getLatestAlertDialog();
    View content = setup.getWindow().getDecorView();
    android.widget.EditText duration = content.findViewById(
        withText(content, "考试时长（分钟，0 为不限时）").getLabelFor());
    duration.setText(String.valueOf(minutes));
    shadowOf(Looper.getMainLooper()).idle();
    setup.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
    shadowOf(Looper.getMainLooper()).idle();
  }

  @Test public void timedPaperRestoresQuestionOrderChoiceOrderAnswersAndGradesOnce() throws Exception {
    activity.prefs.edit().putBoolean("examShuffle", true).commit();
    startExam(5);
    assertTrue(activity.paper.active());
    JSONObject first = activity.questions.get(0);
    String id = activity.id(first);
    ArrayList<String> order = new ArrayList<>(activity.orders.get(id));
    withText(activity.practicePages.get(0).view, "全选").performClick();
    activity.jumpToQuestion(2);
    long end = activity.paper.state.getLong("deadline");
    controller.pause().stop().destroy();
    controller = Robolectric.buildActivity(MainActivity.class).setup().visible();
    activity = controller.get();
    assertTrue(activity.paper.active());
    assertEquals(2, activity.index);
    assertEquals(end, activity.paper.state.getLong("deadline"));
    assertEquals(id, activity.id(activity.questions.get(0)));
    assertEquals(order, activity.orders.get(id));
    assertEquals("AB", activity.examAnswers.get(id));
    assertEquals("已做 1/4", activity.progressLabel.getText().toString());
    activity.paper.state.put("deadline", System.currentTimeMillis() - 1);
    controller.pause().stop().destroy();
    controller = Robolectric.buildActivity(MainActivity.class).setup().visible();
    activity = controller.get();
    assertTrue(activity.review);
    assertFalse(activity.bank.has("activeExam"));
    activity.paper.tick();
    activity.examFlow.finish();
    JSONArray history = activity.bank.getJSONArray("examHistory");
    assertEquals(1, history.length());
    assertEquals("1", history.getJSONObject(0).getString("score"));
    assertEquals(1, activity.bank.getJSONObject("learningStats").getJSONObject("chapters")
        .getJSONObject("").getInt("attempts"));
  }

  @Test public void untimedPaperCanLeaveAndContinueWithSameAnswers() throws Exception {
    startExam(0);
    activity.practicePages.get(0).view.findViewWithTag("A").performClick();
    activity.jumpToQuestion(1);
    activity.onBackPressed();
    ShadowAlertDialog.getLatestAlertDialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick();
    shadowOf(Looper.getMainLooper()).idle();
    assertEquals("bank", activity.screen);
    activity.paper.choose();
    ShadowAlertDialog.getLatestAlertDialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick();
    shadowOf(Looper.getMainLooper()).idle();
    assertEquals(1, activity.index);
    assertEquals("A", activity.answer(activity.questions.get(0)));
    assertEquals(0, activity.paper.state.getLong("deadline"));
    activity.examFlow.finish();
    assertTrue(activity.review);
    assertFalse(activity.bank.has("activeExam"));
  }

  @Test public void rejectsOversizedDuration() {
    startExam(1441);
    assertFalse(activity.paper.active());
    assertFalse(activity.bank.has("activeExam"));
  }

  @Test public void countdownBlocksLateChangesAndDismissesOpenConfirmation() throws Exception {
    long[] now = {10000};
    activity.paper.clock = () -> now[0];
    startExam(1);
    assertNotNull(withText(activity.root, "剩余时间  00:01:00"));
    JSONObject first = activity.questions.get(0);
    activity.paper.answer(activity.id(first), "AB");
    activity.paper.submitPrompt();
    AlertDialog prompt = ShadowAlertDialog.getLatestAlertDialog();
    now[0] += 60001;
    activity.paper.answer(activity.id(first), "A");
    shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1));
    assertFalse(prompt.isShowing());
    assertTrue(activity.review);
    assertTrue(first.getBoolean("examRight"));
    assertEquals(1, activity.bank.getJSONArray("examHistory").length());
  }

  @Test public void interruptionDuringManualGradingDoesNotDoubleCountMistakes() throws Exception {
    for (int i = 0; i < 4; i++)
      activity.bank.getJSONArray("questions").getJSONObject(i).put("type", "简答题");
    startExam(0);
    for (JSONObject q : activity.questions) activity.paper.answer(activity.id(q), "答案");
    activity.examFlow.finish();
    ShadowAlertDialog.getLatestAlertDialog().getButton(AlertDialog.BUTTON_NEGATIVE).performClick();
    shadowOf(Looper.getMainLooper()).idle();
    assertEquals(1, activity.paper.state.getJSONObject("marks").length());
    controller.pause().stop().destroy();
    controller = Robolectric.buildActivity(MainActivity.class).setup().visible();
    activity = controller.get();
    for (int i = 0; i < 3; i++) {
      ShadowAlertDialog.getLatestAlertDialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick();
      shadowOf(Looper.getMainLooper()).idle();
    }
    assertTrue(activity.review);
    assertEquals(1, activity.questions.get(0).getInt("wrong"));
    assertEquals("3", activity.bank.getJSONArray("examHistory").getJSONObject(0).getString("score"));
  }

  @Test public void largeExamUpdatesProgressWithoutWalkingAllQuestions() {
    startExam(0);
    ArrayList<JSONObject> original = activity.questions;
    activity.questions = new ArrayList<JSONObject>(original) {
      @Override public java.util.Iterator<JSONObject> iterator() {
        throw new AssertionError("Progress must not rescan the entire paper");
      }
    };
    while (activity.questions.size() < 10000) activity.questions.add(new JSONObject());
    activity.paper.answer(activity.id(original.get(0)), "A");
    activity.updateProgress();
    assertEquals("已做 1/10000", activity.progressLabel.getText().toString());
    activity.paper.answer(activity.id(original.get(0)), "");
    activity.updateProgress();
    assertEquals("已做 0/10000", activity.progressLabel.getText().toString());
    activity.questions = original;
  }

  @Test public void statisticsTrackAttemptsButExcludeUngradedAndRecitingFromAccuracy() throws Exception {
    JSONObject first = activity.bank.getJSONArray("questions").getJSONObject(0).put("chapter", "函数");
    activity.startPractice(false);
    activity.draft = "AB";
    activity.submit(first);
    LearningStats.record(activity, first, false, StudyPlan.today());
    LearningStats.record(activity, first, null, StudyPlan.today());
    activity.bankPage();
    StudySession.start(activity, StudySession.RECITE, StudyPlan.active(activity.bank));
    activity.record(first, true);
    activity.bankPage();
    new LearningStats(activity, false).show();
    assertNotNull(withText(activity.body, "作答 3 次    答对 1 / 2    正确率 50%"));
    assertNotNull(withText(activity.body, "累计学习 1 天"));
    assertNotNull(withText(activity.body, "函数"));
    withText(activity.body, "练习本章").performClick();
    assertEquals(1, activity.questions.size());
    assertSame(first, activity.questions.get(0));
    activity.home();
    new LearningStats(activity, true).show();
    activity.onBackPressed();
    assertEquals("home", activity.screen);
  }

  @Test public void readingSettingsChangeQuestionOptionsAndWarmSurfaceAfterRestart() throws Exception {
    int before = activity.palette.surface;
    activity.prefs.edit().putString("reading", "3221").commit();
    activity.applyPalette(activity.paletteChoice);
    assertNotEquals(before, activity.palette.surface);
    activity.startPractice(false);
    View page = activity.practicePages.get(0).view;
    TextView title = (TextView) withText(page, "1. Question 0");
    TextView option = page.findViewWithTag("A");
    float scale = activity.getResources().getDisplayMetrics().scaledDensity;
    assertEquals(21 * scale, title.getTextSize(), .01f);
    assertEquals(20 * scale, option.getTextSize(), .01f);
    assertTrue(title.getLineSpacingMultiplier() > 1.3f);
    Reading.show(activity);
    AlertDialog d = ShadowAlertDialog.getLatestAlertDialog();
    assertNotNull(withText(d.getWindow().getDecorView(), "字号 · 特大"));
    d.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
    shadowOf(Looper.getMainLooper()).idle();
    controller.pause().stop().destroy();
    controller = Robolectric.buildActivity(MainActivity.class).setup().visible();
    activity = controller.get();
    assertEquals("monospace", activity.reading.family());
    assertTrue(activity.reading.warm());
  }

  @Test
  public void mistakePracticeIncludesOnlyActiveMistakesAndKeepsSequentialAnswers() throws Exception {
    JSONArray entries = activity.bank.getJSONArray("questions");
    JSONObject active = entries.getJSONObject(0).put("wrong", 2).put("response", "A");
    entries.getJSONObject(1).put("wrong", 8).put("cut", true);
    activity.wrongPage();
    assertTrue(withText(activity.bar, "练习错题").performClick());
    assertEquals(1, activity.questions.size());
    assertSame(active, activity.questions.get(0));
    assertEquals("", activity.answer(active));
    activity.draft = "AB";
    activity.submit(active);
    assertEquals("AB", active.getString("mistakeResponse"));
    assertEquals("A", active.getString("response"));
    ShadowAlertDialog.getLatestAlertDialog().dismiss();
    activity.onBackPressed();
    assertEquals("wrong", activity.screen);
  }

  @Test
  public void editingAQuestionKeepsSubmittedAnswersAndInProgressSelections() throws Exception {
    JSONArray entries = activity.bank.getJSONArray("questions");
    JSONObject submitted = entries.getJSONObject(0);
    submitted.put("response", "AB").put("right", true)
        .put("randomResponse", "A").put("randomRight", false)
        .put("mistakeResponse", "B").put("mistakeRight", false).put("wrong", 2);
    activity.startPractice(false);
    activity.edit();
    AlertDialog editor = ShadowAlertDialog.getLatestAlertDialog();
    android.widget.EditText title = (android.widget.EditText)
        withText(editor.getWindow().getDecorView(), submitted.getString("title"));
    title.setText("修改后的题目");
    shadowOf(Looper.getMainLooper()).idle();
    editor.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
    assertEquals("修改后的题目", submitted.getString("title"));
    assertEquals("AB", activity.answer(submitted));
    assertTrue(submitted.getBoolean("right"));
    assertEquals("A", submitted.getString("randomResponse"));
    assertFalse(submitted.getBoolean("randomRight"));
    assertEquals("B", submitted.getString("mistakeResponse"));
    assertFalse(submitted.getBoolean("mistakeRight"));
    assertEquals(2, submitted.getInt("wrong"));

    activity.index = 1;
    activity.practice();
    View option = activity.practicePages.get(1).view.findViewWithTag("A");
    assertTrue(option.performClick());
    activity.edit();
    editor = ShadowAlertDialog.getLatestAlertDialog();
    shadowOf(Looper.getMainLooper()).idle();
    editor.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
    assertEquals("A", activity.draft);
    assertTrue(activity.practicePages.get(1).view.findViewWithTag("A").isSelected());
  }

  @Test
  public void themeSelectionRecolorsTheAppAndSurvivesRecreation() {
    activity.settings();
    AlertDialog settings = ShadowAlertDialog.getLatestAlertDialog();
    assertTrue(withText(settings.getWindow().getDecorView(), "主题颜色 · 薰衣草紫").performClick());
    AlertDialog picker = ShadowAlertDialog.getLatestAlertDialog();
    android.widget.RadioButton teal =
        (android.widget.RadioButton) withText(picker.getWindow().getDecorView(), "松石绿");
    teal.performClick();
    assertTrue(teal.isChecked());
    picker.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
    shadowOf(Looper.getMainLooper()).idle();
    assertEquals(ExpressiveTheme.Palette.TEAL, activity.paletteChoice);
    assertEquals(activity.palette.surface,
        ((android.graphics.drawable.ColorDrawable) activity.root.getBackground()).getColor());
    assertEquals("TEAL", activity.prefs.getString("themePalette", ""));
    controller.recreate();
    activity = controller.get();
    assertEquals(ExpressiveTheme.Palette.TEAL, activity.paletteChoice);
  }

  @Test
  public void darkModeRecolorsTextAndSurvivesRestart() {
    activity.settings();
    AlertDialog settings = ShadowAlertDialog.getLatestAlertDialog();
    ((android.widget.Switch) withText(settings.getWindow().getDecorView(), "暗黑模式")).performClick();
    assertTrue(activity.darkMode);
    assertEquals(0xff151318, activity.getWindow().getStatusBarColor());
    assertEquals(activity.palette.onSurface,
        ((TextView) withText(activity.bar, "我的题库")).getCurrentTextColor());
    controller.recreate();
    activity = controller.get();
    assertTrue(activity.darkMode);
    activity.settings();
    settings = ShadowAlertDialog.getLatestAlertDialog();
    android.widget.Switch dark = (android.widget.Switch) withText(settings.getWindow().getDecorView(), "暗黑模式");
    assertTrue(dark.isChecked());
    dark.performClick();
    assertFalse(activity.darkMode);
    assertEquals(ExpressiveTheme.SURFACE, activity.getWindow().getStatusBarColor());
  }

  @Test
  public void groupedLibraryRowsNavigateWithLabeledToolbarActions() {
    activity.home();
    View folder = (View) withText(activity.body, "Review").getParent().getParent();
    assertEquals("Review，1 个题库", folder.getContentDescription());
    assertTrue(folder.performClick());
    assertEquals("folder", activity.screen);
    View bank = (View) withText(activity.body, "Example").getParent().getParent();
    assertTrue(bank.performClick());
    assertEquals("bank", activity.screen);
    View settings = activity.bar.findViewById(R.id.page_settings);
    assertEquals("题库设置", settings.getContentDescription());
    assertEquals("返回主界面", activity.bar.getChildAt(0).getContentDescription());
    View practice = (View) withText(activity.body, "顺序练习").getParent().getParent();
    assertEquals("顺序练习", practice.getContentDescription());
    assertNull(withText(practice, "继续上次进度 · 即时解析"));
    assertTrue(practice.performClick());
    assertEquals("practice", activity.screen);
  }

  @Test
  public void homeAddButtonOpensImportAndNewFolderActions() {
    activity.home();
    ViewGroup layer = (ViewGroup) activity.root.getChildAt(1);
    View list = layer.getChildAt(0);
    View fab = layer.getChildAt(3);
    assertTrue(list instanceof android.widget.ScrollView);
    assertTrue(fab instanceof android.widget.ImageButton);
    assertEquals("添加", fab.getContentDescription());
    assertNull(fab.getTooltipText());
    assertNull(withText(list, "新建文件夹"));
    android.widget.FrameLayout.LayoutParams placement =
        (android.widget.FrameLayout.LayoutParams) fab.getLayoutParams();
    assertEquals(Gravity.BOTTOM | Gravity.END, placement.gravity);
    assertTrue(list.getPaddingBottom() >= placement.height + placement.bottomMargin);
    assertTrue(fab.performClick());
    View importButton = withText(layer, "导入题库");
    View folderButton = withText(layer, "新建文件夹");
    assertSame(importButton.getParent(), folderButton.getParent());
    View actions = (View) importButton.getParent();
    assertEquals(View.VISIBLE, actions.getVisibility());
    assertEquals("关闭添加菜单", fab.getContentDescription());
    settle();
    assertEquals(1f, layer.getChildAt(1).getAlpha(), .01f);
    activity.onBackPressed();
    settle();
    assertEquals(View.GONE, actions.getVisibility());
    fab.performClick();
    settle();
    assertTrue(importButton.performClick());
    assertEquals(android.content.Intent.ACTION_OPEN_DOCUMENT,
        shadowOf(activity).getNextStartedActivity().getAction());
    settle();
    assertEquals(View.GONE, actions.getVisibility());
    fab.performClick();
    settle();
    assertTrue(folderButton.performClick());
    assertNotNull(withText(ShadowAlertDialog.getLatestAlertDialog().getWindow().getDecorView(), "新建文件夹"));
  }

  @Test
  public void updateSettingsShowOnlineCheckWithoutLocalApkPicker() {
    activity.settings();
    View settings = ShadowAlertDialog.getLatestAlertDialog().getWindow().getDecorView();
    assertNotNull(withText(settings, "检查更新"));
    assertNull(withText(settings, "从本地 APK 更新"));
  }

  @Test
  public void correctAnswerStartsAutomaticTurnWithin120Milliseconds() {
    activity.prefs.edit().putBoolean("auto", true).commit();
    activity.startPractice(false);
    layout();
    activity.draft = "AB";
    activity.submit(activity.questions.get(0));
    shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(120));
    assertTrue(activity.turning || activity.index == 1);
    settle();
    assertEquals(1, activity.index);
  }

  @Test
  public void folderDeletionKeepsBanksAnswersAndDiskData() throws Exception {
    JSONObject q = activity.bank.getJSONArray("questions").getJSONObject(0);
    q.put("response", "A").put("wrong", 3);
    activity.folderPage("Review");
    activity.deleteFolder("Review");
    ShadowAlertDialog.getLatestAlertDialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick();
    shadowOf(Looper.getMainLooper()).idle();
    assertEquals(1, activity.banks.length());
    assertEquals("", activity.bank.getString("folder"));
    assertEquals("A", q.getString("response"));
    assertEquals(3, q.getInt("wrong"));
    assertFalse(activity.folderNames().contains("Review"));
    assertTrue(activity.folderNames().contains("Other"));
    JSONArray stored =
        new JSONArray(
            new String(
                java.nio.file.Files.readAllBytes(
                    new java.io.File(activity.getFilesDir(), "banks.json").toPath()),
                StandardCharsets.UTF_8));
    assertEquals(
        3, stored.getJSONObject(0).getJSONArray("questions").getJSONObject(0).getInt("wrong"));
  }

  @Test
  public void cancellingFolderDeletionDoesNotMoveAnything() {
    activity.folderPage("Review");
    activity.deleteFolder("Review");
    ShadowAlertDialog.getLatestAlertDialog().getButton(AlertDialog.BUTTON_NEGATIVE).performClick();
    shadowOf(Looper.getMainLooper()).idle();
    assertEquals("Review", activity.bank.optString("folder"));
    assertTrue(activity.folderNames().contains("Review"));
  }

  @Test
  public void emptyLibraryOffersBothFirstActionsWithoutOpeningTheMenu() {
    activity.banks = new JSONArray();
    activity.prefs.edit().remove("folders").commit();
    activity.home();
    assertNull(withText(activity.body, "未分组题库"));
    assertTrue(withText(activity.body, "导入题库").performClick());
    assertEquals(android.content.Intent.ACTION_OPEN_DOCUMENT,
        shadowOf(activity).getNextStartedActivity().getAction());
    assertTrue(withText(activity.body, "新建文件夹").performClick());
    AlertDialog dialog = ShadowAlertDialog.getLatestAlertDialog();
    assertEquals("新建文件夹", shadowOf(dialog).getTitle());
    dialog.dismiss();
  }

  @Test
  public void libraryProgressKeepsModesSeparateAndExcludesCutQuestions() throws Exception {
    JSONArray entries = activity.bank.getJSONArray("questions");
    entries.getJSONObject(0).put("response", "AB").put("wrong", 2);
    entries.getJSONObject(1).put("randomResponse", "A");
    entries.getJSONObject(2).put("randomResponse", "AB");
    entries.getJSONObject(3).put("response", "AB").put("randomResponse", "A").put("cut", true);
    activity.bankPage();
    assertNotNull(withText(activity.body, "已做 1 / 3 题"));
    assertNotNull(withText(activity.body, "已做 2 题"));
    assertNotNull(withText(activity.body, "继续练习"));
    assertNotNull(withText(activity.body, "33%"));
    assertEquals("AB", entries.getJSONObject(3).getString("response"));
  }

  private View navigationButton(String description) {
    ArrayList<View> matches = new ArrayList<>();
    activity.resultBar.findViewsWithText(matches, description, View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION);
    assertEquals(1, matches.size());
    return matches.get(0);
  }

  @Test
  public void navigationButtonsKeepDraftAndPositionAndStopAtEdges() {
    activity.startPractice(false);
    layout();
    View previous = navigationButton("上一题"), next = navigationButton("下一题");
    assertFalse(previous.isEnabled());
    activity.practicePages.get(0).view.findViewWithTag("A").performClick();
    next.performClick();
    settle();
    assertEquals(1, activity.index);
    assertNotNull(withText(activity.bar, "2/4"));
    assertTrue(previous.isEnabled());
    previous.performClick();
    settle();
    assertEquals("A", activity.draft);
    assertTrue(activity.practicePages.get(0).view.findViewWithTag("A").isSelected());
    activity.jumpToQuestion(3);
    assertFalse(next.isEnabled());
  }

  @Test
  public void feedbackReplacesSubmitAndCorrectSelectionsUseSuccessInk() {
    activity.startPractice(false);
    View page = activity.practicePages.get(0).view;
    withText(page, "全选").performClick();
    withText(page, "提交答案").performClick();
    View result = activity.practicePages.get(0).view;
    assertNull(withText(result, "全选"));
    assertNull(withText(result, "提交答案"));
    assertEquals(activity.palette.correct,
        ((TextView) withText(result, "选择答案：AB")).getCurrentTextColor());
    assertFalse(result.findViewWithTag("A").isClickable());
  }

  @Test
  public void resizeImmediatelyRepositionsCachedPagesAndKeepsTheFooterAccessible() {
    activity.startPractice(false);
    activity.jumpToQuestion(1);
    settle();
    for (int[] size : new int[][] {{320, 560}, {820, 350}, {360, 640}}) {
      int width = activity.dp(size[0]), height = activity.dp(size[1]);
      activity.root.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
          View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY));
      activity.root.layout(0, 0, width, height);
      int pageWidth = activity.practiceViewport.getWidth();
      assertTrue(pageWidth <= activity.dp(680) + 1);
      assertTrue(activity.practiceViewport.getHeight() > 0);
      assertEquals(-pageWidth, activity.practicePages.get(0).view.getTranslationX(), .01f);
      assertEquals(0, activity.practicePages.get(1).view.getTranslationX(), .01f);
      assertEquals(pageWidth, activity.practicePages.get(2).view.getTranslationX(), .01f);
      assertTrue(activity.resultBar.getBottom() <= height);
      assertTrue(activity.progressLabel.getHeight() >= activity.dp(48));
    }
  }

  @Test
  public void repeatedTurnsReusePreparedPageAndKeepMenus() throws Exception {
    activity.startPractice(false);
    layout();
    FrameLayout viewport = activity.practiceViewport;
    View top = activity.bar, bottom = activity.resultBar;
    MainActivity.PracticePage prepared = activity.practicePages.get(1);
    activity.draft = "A";
    activity.pendingAnswers.put("q0", "A");
    long storageVersion = activity.storageVersion.get();
    activity.move(1);
    settle();
    assertEquals(storageVersion, activity.storageVersion.get());
    assertEquals(1, activity.index);
    assertSame(viewport, activity.practiceViewport);
    assertSame(top, activity.bar);
    assertSame(bottom, activity.resultBar);
    assertSame(prepared, activity.practicePages.get(1));
    assertTrue(activity.practicePages.size() <= 3);
    assertEquals(1, activity.prefs.getInt("position:fixture", -1));
    activity.move(-1);
    settle();
    assertEquals(0, activity.index);
    assertEquals("A", activity.draft);
  }

  @Test
  public void boundaryBounceDoesNotTurnOrExposeOtherPages() {
    activity.startPractice(false);
    layout();
    activity.dragPages(200);
    assertEquals(View.INVISIBLE, activity.practicePages.get(1).view.getVisibility());
    activity.settlePages(0);
    settle();
    assertEquals(0, activity.index);
    assertEquals(1f, activity.practicePages.get(0).view.getScaleX(), 0.001f);
    assertEquals(0f, activity.practicePages.get(0).view.getTranslationX(), 0.001f);
  }

  @Test
  public void pauseFlushesDeferredAnswerSave() throws Exception {
    activity.startPractice(false);
    layout();
    activity.draft = "A";
    activity.record(activity.questions.get(0), false);
    controller.pause();
    JSONArray stored =
        new JSONArray(
            new String(
                java.nio.file.Files.readAllBytes(
                    new java.io.File(activity.getFilesDir(), "banks.json").toPath()),
                StandardCharsets.UTF_8));
    assertEquals(
        "A",
        stored.getJSONObject(0).getJSONArray("questions").getJSONObject(0).getString("response"));
  }

  @Test
  public void repeatedSwipeRequestsCannotSkipQuestions() {
    activity.startPractice(false);
    layout();
    activity.move(1);
    activity.move(1);
    settle();
    assertEquals(1, activity.index);
  }

  @Test
  public void cancelledTransitionCannotChangeResetPage() {
    activity.startPractice(false);
    layout();
    activity.move(1);
    activity.practice();
    layout();
    settle();
    assertEquals(0, activity.index);
  }

  @Test
  public void gestureFollowsFingerAndDoesNotSelectOption() {
    activity.startPractice(false);
    layout();
    long time = android.os.SystemClock.uptimeMillis();
    touch(time, time, android.view.MotionEvent.ACTION_DOWN, 700, 180);
    touch(time, time + 16, android.view.MotionEvent.ACTION_MOVE, 500, 180);
    assertEquals(-200f, activity.practicePages.get(0).view.getTranslationX(), 0.1f);
    touch(time, time + 32, android.view.MotionEvent.ACTION_MOVE, 350, 180);
    assertEquals(-350f, activity.practicePages.get(0).view.getTranslationX(), 0.1f);
    touch(time, time + 48, android.view.MotionEvent.ACTION_UP, 200, 180);
    settle();
    assertEquals(1, activity.index);
    assertEquals("", activity.pendingAnswers.getOrDefault("q0", ""));
  }

  @Test
  public void shortFastFlickUsesScreenVelocity() {
    activity.startPractice(false);
    layout();
    long time = android.os.SystemClock.uptimeMillis();
    touch(time, time, android.view.MotionEvent.ACTION_DOWN, 700, 180);
    touch(time, time + 10, android.view.MotionEvent.ACTION_MOVE, 660, 180);
    touch(time, time + 20, android.view.MotionEvent.ACTION_UP, 630, 180);
    settle();
    assertEquals(1, activity.index);
  }

  void touch(long down, long time, int action, float x, float y) {
    android.view.MotionEvent event = android.view.MotionEvent.obtain(down, time, action, x, y, 0);
    activity.practiceViewport.dispatchTouchEvent(event);
    event.recycle();
  }

  @Test
  public void staleBackgroundSnapshotCannotOverwriteNewData() throws Exception {
    String old = activity.banks.toString();
    activity.bank.put("name", "Newest");
    activity.storageVersion.set(2);
    assertTrue(activity.writeSnapshot(activity.banks.toString(), 2));
    assertTrue(activity.writeSnapshot(old, 1));
    JSONArray stored =
        new JSONArray(
            new String(
                java.nio.file.Files.readAllBytes(
                    new java.io.File(activity.getFilesDir(), "banks.json").toPath()),
                StandardCharsets.UTF_8));
    assertEquals("Newest", stored.getJSONObject(0).getString("name"));
  }

  @Test
  public void examReviewReplacesSubmissionFooter() {
    activity.startPractice(false);
    layout();
    activity.exam = true;
    activity.practice();
    layout();
    assertEquals(2, activity.resultBar.getChildCount());
    activity.review = true;
    activity.practice();
    layout();
    assertEquals(1, activity.resultBar.getChildCount());
  }

  @Test
  public void questionBackButtonConfirmsExitDuringAnExam() {
    activity.startPractice(false);
    activity.exam = true;
    activity.practice();
    View back = activity.bar.getChildAt(0);
    assertEquals("返回题库", back.getContentDescription());
    back.performClick();
    AlertDialog confirmation = ShadowAlertDialog.getLatestAlertDialog();
    confirmation.getButton(AlertDialog.BUTTON_NEGATIVE).performClick();
    shadowOf(Looper.getMainLooper()).idle();
    assertEquals("practice", activity.screen);
    back.performClick();
    ShadowAlertDialog.getLatestAlertDialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick();
    shadowOf(Looper.getMainLooper()).idle();
    assertEquals("bank", activity.screen);
  }
}
