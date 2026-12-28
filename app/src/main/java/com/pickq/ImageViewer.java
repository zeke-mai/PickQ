package com.pickq;

import android.annotation.SuppressLint;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.drawable.BitmapDrawable;
import android.text.Layout;
import android.text.Spanned;
import android.text.style.ImageSpan;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.Window;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;

/** Only the image itself consumes a tap. A swipe still belongs to the practice pager. */
final class ImageViewer {
  static final class Retry {}

  @SuppressLint("ClickableViewAccessibility") // Leave the host's existing click action intact.
  static void unbind(TextView text) {
    text.setOnTouchListener(null);
    text.setOnLongClickListener(null);
    text.setLongClickable(false);
  }

  @SuppressLint("ClickableViewAccessibility")
  static void bind(MainActivity activity, TextView text, Runnable retry) {
    text.setOnLongClickListener(v -> {
      if (!(text.getText() instanceof Spanned s)) return false;
      ImageSpan[] spans = s.getSpans(0, s.length(), ImageSpan.class);
      if (spans.length == 0) return false;
      open(activity, spans[0]);
      return true;
    });
    text.setOnTouchListener(new View.OnTouchListener() {
      Object down;
      float x, y;
      boolean moved;
      final int slop = ViewConfiguration.get(activity).getScaledTouchSlop();

      @Override public boolean onTouch(View v, MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
          x = event.getX();
          y = event.getY();
          moved = false;
          down = hit(text, x, y);
        }
        if (down == null) return false;
        if (Math.hypot(event.getX() - x, event.getY() - y) > slop) moved = true;
        if (action == MotionEvent.ACTION_UP && !moved && down == hit(text, event.getX(), event.getY())) {
          if (down instanceof ImageSpan image) open(activity, image);
          else retry.run();
        }
        if (action == MotionEvent.ACTION_CANCEL || action == MotionEvent.ACTION_UP) down = null;
        return true;
      }
    });
  }

  static Object hit(TextView text, float x, float y) {
    Layout layout = text.getLayout();
    if (layout == null || !(text.getText() instanceof Spanned s)) return null;
    x += text.getScrollX() - text.getTotalPaddingLeft();
    y += text.getScrollY() - text.getTotalPaddingTop();
    if (x < 0 || y < 0 || y >= layout.getHeight()) return null;
    int line = layout.getLineForVertical((int) y);
    for (ImageSpan image : s.getSpans(layout.getLineStart(line), layout.getLineEnd(line), ImageSpan.class)) {
      int start = s.getSpanStart(image);
      float left = layout.getPrimaryHorizontal(start);
      float bottom = layout.getLineBottom(line);
      if (x >= left && x <= left + image.getDrawable().getBounds().width()
          && y >= bottom - image.getDrawable().getBounds().height()) return image;
    }
    if (x < layout.getLineLeft(line) || x > layout.getLineRight(line)) return null;
    int pos = layout.getOffsetForHorizontal(line, x);
    Retry[] failed = s.getSpans(pos, pos, Retry.class);
    return failed.length == 0 ? null : failed[0];
  }

  static void open(MainActivity activity, ImageSpan span) {
    if (!(span.getDrawable() instanceof BitmapDrawable image)) return;
    Dialog dialog = new Dialog(activity, android.R.style.Theme_Material_NoActionBar);
    dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
    FrameLayout body = new FrameLayout(activity);
    body.setBackgroundColor(0xff111116);
    ZoomImage picture = new ZoomImage(activity);
    picture.setImageBitmap(image.getBitmap());
    body.addView(picture, new FrameLayout.LayoutParams(-1, -1));
    ImageButton close = MaterialComponents.iconButton(activity, R.drawable.ic_close, "关闭大图", dialog::dismiss);
    FrameLayout.LayoutParams corner = new FrameLayout.LayoutParams(activity.dp(48), activity.dp(48),
        Gravity.TOP | Gravity.END);
    corner.setMarginEnd(activity.dp(12));
    corner.topMargin = activity.dp(12);
    body.addView(close, corner);
    TextView hint = MaterialComponents.text(activity, "双指或双击缩放 · 拖动查看", 13, Color.WHITE);
    hint.setGravity(Gravity.CENTER);
    hint.setBackground(ExpressiveTheme.surface(activity, 0xb3262630, 18));
    hint.setPadding(activity.dp(14), activity.dp(8), activity.dp(14), activity.dp(8));
    FrameLayout.LayoutParams bottom = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
    bottom.bottomMargin = activity.dp(20);
    body.addView(hint, bottom);
    dialog.setContentView(body);
    dialog.show();
    dialog.getWindow().setLayout(-1, -1);
  }

  static final class ZoomImage extends ImageView {
    private final ScaleGestureDetector pinch;
    private final GestureDetector gestures;
    private final Matrix transform = new Matrix();
    private float fit = 1, zoom = 1, dx, dy;

    public ZoomImage(android.content.Context activity) {
      super(activity);
      setScaleType(ScaleType.MATRIX);
      setClickable(true);
      setContentDescription("题目图片，双击缩放");
      pinch = new ScaleGestureDetector(activity, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
        @Override public boolean onScale(ScaleGestureDetector detector) {
          scaleTo(zoom * detector.getScaleFactor(), detector.getFocusX(), detector.getFocusY());
          return true;
        }
      });
      pinch.setQuickScaleEnabled(false);
      gestures = new GestureDetector(activity, new GestureDetector.SimpleOnGestureListener() {
        @Override public boolean onDown(MotionEvent e) { return true; }
        @Override public boolean onDoubleTap(MotionEvent e) {
          scaleTo(zoom > 1 ? 1 : 2.5f, e.getX(), e.getY());
          return true;
        }
        @Override public boolean onScroll(MotionEvent start, MotionEvent e, float x, float y) {
          if (!pinch.isInProgress()) {
            dx -= x;
            dy -= y;
            update();
          }
          return true;
        }
      });
    }

    @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
      super.onSizeChanged(w, h, oldW, oldH);
      fit = Math.min((float) w / getDrawable().getIntrinsicWidth(), (float) h / getDrawable().getIntrinsicHeight());
      zoom = 1;
      dx = dy = 0;
      update();
    }

    void scaleTo(float value, float x, float y) {
      float next = Math.max(1, Math.min(8, value));
      float ratio = next / zoom;
      dx = dx * ratio + (x - getWidth() / 2f) * (1 - ratio);
      dy = dy * ratio + (y - getHeight() / 2f) * (1 - ratio);
      zoom = next;
      update();
    }

    private void update() {
      float x = (getWidth() - getDrawable().getIntrinsicWidth() * fit * zoom) / 2;
      float y = (getHeight() - getDrawable().getIntrinsicHeight() * fit * zoom) / 2;
      dx = x >= 0 ? 0 : Math.max(x, Math.min(-x, dx));
      dy = y >= 0 ? 0 : Math.max(y, Math.min(-y, dy));
      transform.setScale(fit * zoom, fit * zoom);
      transform.postTranslate(x + dx, y + dy);
      setImageMatrix(transform);
    }

    // Double taps preserve their focus point. Accessibility clicks zoom at the center.
    @SuppressLint("ClickableViewAccessibility")
    @Override public boolean onTouchEvent(MotionEvent event) {
      pinch.onTouchEvent(event);
      gestures.onTouchEvent(event);
      return true;
    }

    @Override public boolean performClick() {
      super.performClick();
      scaleTo(zoom > 1 ? 1 : 2.5f, getWidth() / 2f, getHeight() / 2f);
      return true;
    }
  }
}
