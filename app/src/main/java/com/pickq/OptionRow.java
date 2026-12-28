package com.pickq;

import static com.pickq.ExpressiveTheme.*;

import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.LeadingMarginSpan;
import android.text.style.ReplacementSpan;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import org.json.JSONObject;

/** Each option keeps its original key for grading and its visible letter for reading. */
final class OptionRow extends LinearLayout {
  private static final int RADIUS = 18;
  private final MainActivity activity;
  private final Button option;
  private final TextView status;

  OptionRow(MainActivity activity, Button option) {
    super(activity);
    this.activity = activity;
    this.option = option;
    setGravity(Gravity.CENTER_VERTICAL);
    setBaselineAligned(false);
    option.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
    option.setMinHeight(activity.dp(56));
    option.setLineSpacing(activity.dp(2), 1.05f);
    activity.reading.apply(option, 16);
    option.setPaddingRelative(activity.dp(12), activity.dp(12), activity.dp(12), activity.dp(12));
    option.setForeground(new RippleDrawable(ColorStateList.valueOf(activity.palette.ripple), null,
        surface(activity, Color.WHITE, RADIUS)));
    addView(option, new LayoutParams(0, -2, 1f));
    status = MaterialComponents.text(activity, "", 12, activity.palette.badgeInk);
    emphasize(status, 650);
    status.setPadding(activity.dp(7), activity.dp(5), activity.dp(7), activity.dp(5));
    LayoutParams layout = new LayoutParams(-2, -2);
    layout.setMarginStart(activity.dp(6));
    addView(status, layout);
  }

  static void refresh(MainActivity activity, LinearLayout front, JSONObject question) {
    String expected = question.optString("answer");
    boolean locked = activity.reciting() || activity.review || (!activity.exam && !activity.answer(question).isEmpty());
    boolean graded = locked && !expected.isEmpty();
    JSONObject choices = question.optJSONObject("options");
    char letter = 'A';
    for (int i = 0; i < front.getChildCount(); i++) {
      if (!(front.getChildAt(i) instanceof OptionRow row)) continue;
      String key = (String) row.option.getTag();
      row.bind(letter++, choices.optString(key), activity.draft.contains(key), locked,
          graded, expected.contains(key), activity.multiple(question));
    }
  }

  private void bind(char letter, String content, boolean selected, boolean locked,
      boolean graded, boolean correct, boolean multi) {
    Colors colors = activity.palette;
    int panel = selected ? colors.primaryContainer : colors.surfaceLow;
    int ink = selected ? colors.primary : colors.onSurface;
    int accent = selected ? colors.primary : colors.onSurfaceVariant;
    String marker = "";
    if (graded && correct) {
      boolean missed = multi && !selected && !activity.reciting();
      if (missed) marker = "+ 漏选";
      panel = missed ? colors.warningContainer : colors.correctContainer;
      accent = ink = missed ? colors.warning : colors.correct;
    } else if (graded && selected) {
      if (multi) marker = "× 错选";
      panel = colors.errorContainer;
      accent = ink = colors.wrongChoice;
    }
    boolean highlighted = selected || (graded && correct);
    GradientDrawable surface = surface(activity, panel, RADIUS);
    if (highlighted) surface.setStroke(activity.dp(selected && !graded ? 2 : 1), accent);
    option.setBackground(surface);
    option.setSelected(selected);
    option.setClickable(!locked);
    option.setTextColor(ink);
    option.setContentDescription(letter + "，" + ImageTags.summary(content)
        + (graded && correct ? "，正确选项" : graded && selected ? "，错误选项" : ""));
    int size = Math.max(activity.dp(28), Math.round(option.getTextSize() * 1.65f));
    int gap = activity.dp(10);
    SpannableString text = new SpannableString(letter + "  " + content);
    text.setSpan(new Letter(size, gap, highlighted ? accent : colors.surfaceLowest,
        highlighted ? colors.badgeInk : colors.onSurfaceVariant), 0, 3, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    text.setSpan(new LeadingMarginSpan.Standard(0, size + gap), 0, text.length(),
        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    QuestionText.bind(activity, option, text, size + gap);
    status.setVisibility(marker.isEmpty() ? GONE : VISIBLE);
    if (!marker.isEmpty()) {
      status.setText(marker);
      status.setBackground(surface(activity, accent, 9));
    }
  }

  /** Keep a single accessible button and align wrapped lines with the option text. */
  private static final class Letter extends ReplacementSpan {
    private final int size, gap, background, ink;

    Letter(int size, int gap, int background, int ink) {
      this.size = size;
      this.gap = gap;
      this.background = background;
      this.ink = ink;
    }

    @Override public int getSize(Paint paint, CharSequence text, int start, int end, Paint.FontMetricsInt fm) {
      if (fm != null) {
        int center = (fm.ascent + fm.descent) / 2;
        fm.top = fm.ascent = Math.min(fm.ascent, center - size / 2);
        fm.bottom = fm.descent = Math.max(fm.descent, center + size / 2);
      }
      return size + gap;
    }

    @Override public void draw(Canvas canvas, CharSequence text, int start, int end,
        float x, int top, int baseline, int bottom, Paint paint) {
      int oldColor = paint.getColor();
      float center = baseline + (paint.ascent() + paint.descent()) / 2;
      if (bottom - top > size * 2) center = (top + bottom) / 2f;
      float radius = size * .32f;
      paint.setColor(background);
      canvas.drawRoundRect(x, center - size / 2f, x + size, center + size / 2f, radius, radius, paint);
      paint.setColor(ink);
      float left = x + (size - paint.measureText(text, start, start + 1)) / 2;
      canvas.drawText(text, start, start + 1, left, center - (paint.ascent() + paint.descent()) / 2, paint);
      paint.setColor(oldColor);
    }
  }
}
