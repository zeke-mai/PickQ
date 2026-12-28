package com.pickq;

import android.graphics.Bitmap;
import android.graphics.drawable.BitmapDrawable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ImageSpan;
import android.view.View.MeasureSpec;
import android.widget.Button;
import android.widget.TextView;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Bind inline images without changing stored questions or the clickable area of an option. */
final class QuestionText implements QuestionImages.Target {
  private final TextView view;
  private final CharSequence source;
  private final List<ImageTags.Tag> tags;
  private final int indent;
  private final Map<String, Bitmap> results = new HashMap<>();
  private int available;

  static TextView label(MainActivity activity, CharSequence text, int size) {
    TextView view = new TextView(activity) {
      @Override protected void onMeasure(int w, int h) {
        fitImages(this, w);
        super.onMeasure(w, h);
      }
    };
    MaterialComponents.styleText(activity, view, size, activity.palette.onSurface);
    activity.reading.apply(view, size);
    int padding = activity.dp(12);
    view.setPadding(padding, padding, padding, padding);
    bind(activity, view, text, 0);
    return view;
  }

  static Button option(MainActivity activity, Runnable action) {
    Button button = new Button(activity) {
      @Override protected void onMeasure(int w, int h) {
        fitImages(this, w);
        super.onMeasure(w, h);
      }
    };
    return MaterialComponents.styleButton(activity, button, action);
  }

  // Size cached images before TextView measures line heights, including after a rotation.
  private static void fitImages(TextView view, int widthSpec) {
    if (!(view.getTag(R.id.question_images) instanceof QuestionText binding)) return;
    int width = MeasureSpec.getSize(widthSpec) - view.getTotalPaddingLeft()
        - view.getTotalPaddingRight() - binding.indent;
    if (width <= 0 || width == binding.available) return;
    binding.available = width;
    if (!binding.results.isEmpty()) binding.render();
  }

  static void bind(MainActivity activity, TextView view, CharSequence text, int indent) {
    if (view.getTag(R.id.question_images) instanceof QuestionText previous) {
      if (previous.indent == 0) view.setContentDescription(null);
      ImageViewer.unbind(view);
      view.setTag(R.id.question_images, null);
    }
    List<ImageTags.Tag> tags = ImageTags.find(text);
    if (tags.isEmpty()) {
      view.setText(text);
      return;
    }

    QuestionText binding = new QuestionText(view, text, tags, indent);
    view.setTag(R.id.question_images, binding);
    ImageViewer.bind(activity, view, () -> binding.retry(activity));
    if (indent == 0) view.setContentDescription(ImageTags.summary(text.toString()));
    binding.render();
    Set<String> urls = new LinkedHashSet<>();
    for (ImageTags.Tag tag : tags) urls.add(tag.url);
    for (String url : urls) {
      if (url.isEmpty()) binding.show(url, null);
      else activity.questionImages.load(url, binding);
    }
  }

  private void retry(MainActivity activity) {
    for (String url : new LinkedHashSet<>(results.keySet())) {
      if (results.get(url) == null && !url.isEmpty()) {
        results.remove(url);
        activity.questionImages.load(url, this);
      }
    }
    render();
  }

  private QuestionText(TextView view, CharSequence source, List<ImageTags.Tag> tags, int indent) {
    this.view = view;
    this.source = source;
    this.tags = tags;
    this.indent = indent;
    available = view.getWidth() - view.getTotalPaddingLeft() - view.getTotalPaddingRight() - indent;
  }

  @Override public void show(String url, Bitmap bitmap) {
    if (view.getTag(R.id.question_images) != this) return;
    // A failed refresh must leave the image already displayed from disk intact.
    if (bitmap == null && results.get(url) != null) return;
    results.put(url, bitmap);
    render();
  }

  private void render() {
    SpannableStringBuilder text = new SpannableStringBuilder(source);
    for (int i = tags.size() - 1; i >= 0; i--) {
      ImageTags.Tag tag = tags.get(i);
      Bitmap bitmap = results.get(tag.url);
      if (bitmap == null || available < 1) {
        boolean failed = bitmap == null && results.containsKey(tag.url);
        String fallback = "[" + tag.alt + (failed ? "加载失败]" : "加载中…]");
        text.replace(tag.start, tag.end, fallback);
        if (failed && !tag.url.isEmpty())
          text.setSpan(new ImageViewer.Retry(), tag.start, tag.start + fallback.length(),
              Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        continue;
      }
      float density = view.getResources().getDisplayMetrics().density;
      float scale = Math.min(density, Math.min((float) available / bitmap.getWidth(),
          560 * density / bitmap.getHeight()));
      int width = Math.max(1, Math.round(bitmap.getWidth() * scale));
      int height = Math.max(1, Math.round(bitmap.getHeight() * scale));
      BitmapDrawable image = new BitmapDrawable(view.getResources(), bitmap);
      image.setFilterBitmap(true);
      image.setBounds(0, 0, width, height);
      boolean block = height > view.getTextSize() * 2;
      // The first three characters of an option are its letter badge and gap.
      boolean besideBadge = indent > 0 && tag.start == 3;
      boolean before = block && !besideBadge && tag.start > 0 && source.charAt(tag.start - 1) != '\n';
      boolean after = block && tag.end < source.length() && source.charAt(tag.end) != '\n'
          && (i + 1 == tags.size() || tags.get(i + 1).start != tag.end);
      text.replace(tag.start, tag.end, (before ? "\n" : "") + "\ufffc" + (after ? "\n" : ""));
      int start = tag.start + (before ? 1 : 0);
      text.setSpan(new ImageSpan(image), start, start + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }
    view.setText(text);
  }
}
