package com.pickq;

import android.annotation.SuppressLint;
import android.graphics.Color;
import android.net.Uri;
import android.text.TextUtils;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;

final class ExplanationMathView extends WebView {
  private static final String HOST = "pickq-formulas.invalid";
  private static final String PAGE_URL = "https://" + HOST + "/explanation.html";

  static boolean hasFormula(String text) {
    int start = text.indexOf("$$");
    return start >= 0 && text.indexOf("$$", start + 2) >= 0;
  }

  @SuppressLint("SetJavaScriptEnabled") // Only bundled scripts run. Workbook content is escaped text.
  ExplanationMathView(MainActivity activity, String text) {
    super(activity);
    setBackgroundColor(Color.TRANSPARENT);
    setVerticalScrollBarEnabled(false);
    getSettings().setAllowFileAccess(false);
    getSettings().setAllowContentAccess(false);
    getSettings().setJavaScriptEnabled(true);
    byte[] html = document(text, activity.palette.onSurface, activity.reading).getBytes(StandardCharsets.UTF_8);
    setWebViewClient(new WebViewClient() {
      @Override
      public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
        return true;
      }

      @Override
      public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
        Uri uri = request.getUrl();
        if (request.isForMainFrame() && PAGE_URL.equals(uri.toString())) {
          // Each question has its own document, even though the local URL is shared.
          return new WebResourceResponse("text/html", "UTF-8", 200, "OK",
              Collections.singletonMap("Cache-Control", "no-store"), new ByteArrayInputStream(html));
        }
        String path = uri.getPath();
        if ("https".equals(uri.getScheme()) && HOST.equals(uri.getHost()) && path != null) {
          String mime = assetMimeType(path);
          if (mime != null) {
            try {
              return new WebResourceResponse(mime, null, activity.getAssets().open("math" + path));
            } catch (IOException ignored) {
              // The original equation remains visible if a bundled asset cannot load.
            }
          }
        }
        return new WebResourceResponse("text/plain", "UTF-8", 404, "Not Found",
            Collections.emptyMap(), null);
      }

      @Override
      public void onPageFinished(WebView view, String url) {
        view.requestLayout();
      }
    });
    loadUrl(PAGE_URL);
  }

  private static String assetMimeType(String path) {
    if (path.equals("/katex.min.css")) return "text/css";
    if (path.equals("/katex.min.js") || path.equals("/auto-render.min.js") || path.equals("/render.js"))
      return "application/javascript";
    if (path.matches("/fonts/KaTeX_[A-Za-z0-9-]+\\.woff2")) return "font/woff2";
    return null;
  }

  private static String document(String text, int ink, Reading reading) {
    return """
        <!doctype html><html lang="zh-CN"><head><meta charset="utf-8">
        <meta name="viewport" content="width=device-width, initial-scale=1">
        <meta http-equiv="Content-Security-Policy"
              content="default-src 'none'; script-src 'self'; font-src 'self'; style-src 'self' 'unsafe-inline'">
        <link rel="stylesheet" href="katex.min.css">
        <style>
          body { margin: 0; color: #%s; font: 16px/1.5 sans-serif; }
          main { white-space: pre-wrap; overflow-wrap: anywhere; }
          .katex-display {
            display: flex;
            overflow-x: auto;
            overflow-y: hidden;
            padding: 2px 0;
          }
          .katex-display > .katex {
            flex: 0 0 auto;
            margin: 0 auto;
            white-space: nowrap;
            overflow-wrap: normal;
            word-break: normal;
          }
        </style>
        <script defer src="katex.min.js"></script>
        <script defer src="auto-render.min.js"></script>
        <script defer src="render.js"></script>
        </head><body><main>""".replace("%s", Integer.toHexString(ink & 0x00ffffff))
        .replace("16px/1.5 sans-serif", (16 + reading.offset()) + "px/" + (1.5f + reading.spacing()) + " " + reading.family())
        + TextUtils.htmlEncode(text) + "</main></body></html>";
  }

  @Override
  protected void onDetachedFromWindow() {
    super.onDetachedFromWindow();
    destroy();
  }
}
