package com.pickq;

import static com.pickq.ExpressiveTheme.*;

import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.List;

final class PracticeAnswerViews {
  private PracticeAnswerViews() {}

  static boolean longAnswer(String type) {
    return type.equals("简答题") || type.equals("论述题");
  }

  static void styleLongAnswerInput(MainActivity activity, EditText field) {
    field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
        | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
    field.setGravity(Gravity.TOP | Gravity.START);
    field.setMinHeight(activity.dp(168));
    field.setPadding(activity.dp(16), activity.dp(14), activity.dp(16), activity.dp(14));
    field.setTextSize(16);
    field.setTextColor(activity.palette.onSurface);
    field.setBackground(MaterialComponents.outlinedField(activity));
    field.setHint("在此填写答案");
  }

  static void addResult(MainActivity activity, LinearLayout body, String reference, String response,
      boolean choice, boolean graded, boolean right) {
    Colors colors = activity.palette;
    LinearLayout result = new LinearLayout(activity);
    result.setOrientation(LinearLayout.VERTICAL);
    result.setBackground(card(activity));
    result.setPadding(activity.dp(16), activity.dp(14), activity.dp(16), activity.dp(14));
    TextView correct = questionText(activity, "参考答案：" + (reference.isEmpty() ? "未提供" : reference), 15);
    correct.setTextColor(colors.correct);
    result.addView(correct);
    int ink = !graded ? colors.primary : right ? colors.correct : colors.incorrect;
    TextView answer = MaterialComponents.text(activity,
        (choice ? "选择答案：" : "你的答案：") + (response.isEmpty() ? "未作答" : response), 15, ink);
    activity.reading.apply(answer, 15);
    answer.setPadding(0, activity.dp(6), 0, 0);
    result.addView(answer);
    body.addView(result, cardLayout(activity));
  }

  static void addExplanation(MainActivity activity, LinearLayout body, String explanation) {
    if (explanation.trim().isEmpty()) return;
    if (!ExplanationMathView.hasFormula(explanation)) {
      addCard(activity, body, "解析", questionText(activity, explanation, 16), activity.palette.onSurface);
      return;
    }
    List<ImageTags.Tag> tags = ImageTags.find(explanation);
    if (tags.isEmpty()) {
      addCard(activity, body, "解析", new ExplanationMathView(activity, explanation), activity.palette.onSurface);
      return;
    }
    // Keep remote images out of the isolated, local-only KaTeX WebView.
    LinearLayout parts = new LinearLayout(activity);
    parts.setOrientation(LinearLayout.VERTICAL);
    int offset = 0;
    for (ImageTags.Tag tag : tags) {
      addPart(activity, parts, explanation.substring(offset, tag.start));
      parts.addView(questionText(activity, explanation.substring(tag.start, tag.end), 16));
      offset = tag.end;
    }
    addPart(activity, parts, explanation.substring(offset));
    addCard(activity, body, "解析", parts, activity.palette.onSurface);
  }

  private static void addPart(MainActivity activity, LinearLayout parts, String text) {
    if (text.trim().isEmpty()) return;
    parts.addView(ExplanationMathView.hasFormula(text)
        ? new ExplanationMathView(activity, text) : questionText(activity, text, 16));
  }

  static void addComparison(MainActivity activity, LinearLayout body, String submitted, String reference) {
    CharSequence[] compared = AnswerDifferences.highlight(submitted, reference, activity.palette.difference);
    TextView answer = activity.label("", 16);
    activity.reading.apply(answer, 16);
    answer.setPadding(0, 0, 0, 0);
    answer.setText(submitted.trim().isEmpty() ? "未作答" : compared[0]);
    addCard(activity, body, "你的答案", answer, activity.palette.primary);
    addCard(activity, body, "参考答案",
        questionText(activity, reference.trim().isEmpty() ? "未提供" : compared[1], 16), activity.palette.correct);
  }

  private static TextView questionText(MainActivity activity, CharSequence text, int size) {
    TextView content = activity.questionLabel(text, size);
    content.setPadding(0, 0, 0, 0);
    return content;
  }

  private static void addCard(
      MainActivity activity, LinearLayout body, String title, View content, int accent) {
    LinearLayout card = new LinearLayout(activity);
    card.setOrientation(LinearLayout.VERTICAL);
    card.setBackground(card(activity));
    card.setPadding(activity.dp(16), activity.dp(14), activity.dp(16), activity.dp(16));
    TextView heading = activity.label(title, 15);
    heading.setTextColor(accent);
    heading.setPadding(0, 0, 0, activity.dp(8));
    heading.setTypeface(null, android.graphics.Typeface.BOLD);
    card.addView(heading);
    card.addView(content, new LinearLayout.LayoutParams(-1, -2));
    body.addView(card, cardLayout(activity));
  }

  static LinearLayout.LayoutParams cardLayout(MainActivity activity) {
    LinearLayout.LayoutParams layout = new LinearLayout.LayoutParams(-1, -2);
    layout.topMargin = activity.dp(12);
    return layout;
  }
}
