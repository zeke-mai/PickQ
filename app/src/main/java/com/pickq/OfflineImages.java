package com.pickq;

import static com.pickq.MaterialComponents.*;
import android.app.AlertDialog;
import android.graphics.Bitmap;
import android.text.format.Formatter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;
import org.json.JSONArray;
import org.json.JSONObject;

/** One explicitly requested bank at a time. Completed files survive cancellation. */
final class OfflineImages {
  private final MainActivity activity;
  private final QuestionImageStore store;
  private final Executor worker;
  private final TextView summary, detail;
  private final Button fetch, clear;
  private final ProgressBar progress;
  private final AlertDialog dialog;
  private volatile boolean stop;
  private boolean running;
  private Map<String, Integer> links;

  static Map<String, Integer> links(JSONObject bank) {
    Map<String, Integer> urls = new LinkedHashMap<>();
    JSONArray questions = bank.optJSONArray("questions");
    for (int i = 0; questions != null && i < questions.length(); i++) {
      JSONObject question = questions.optJSONObject(i);
      collect(urls, question.optString("title"), i + 1);
      collect(urls, question.optString("answer"), i + 1);
      collect(urls, question.optString("explanation"), i + 1);
      JSONObject options = question.optJSONObject("options");
      for (char key = 'A'; options != null && key <= 'H'; key++)
        collect(urls, options.optString("" + key), i + 1);
    }
    return urls;
  }

  private static void collect(Map<String, Integer> urls, String source, int number) {
    if (!source.contains("<") && !source.contains("&")) return;
    for (ImageTags.Tag tag : ImageTags.find(source))
      if (!tag.url.isEmpty()) urls.putIfAbsent(tag.url, number);
  }

  OfflineImages(MainActivity activity) {
    this(activity, task -> new Thread(task, "pickq-offline-images").start());
  }

  OfflineImages(MainActivity activity, Executor worker) {
    this.activity = activity;
    this.worker = worker;
    store = activity.questionImages.store;
    LinearLayout box = activity.settingsContent();
    dialog = activity.settingsDialog("题库图片", box, "关闭", null);
    summary = text(activity, "正在检查本地图片…", 17, activity.palette.onSurface);
    ExpressiveTheme.emphasize(summary, 650);
    box.addView(summary);
    progress = new ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal);
    progress.setIndeterminate(true);
    box.addView(progress, rowLayout(activity, 12));
    detail = text(activity, "", 14, activity.palette.onSurfaceVariant);
    box.addView(detail, rowLayout(activity, 12));
    fetch = activity.button("下载全部图片", this::toggleDownload);
    primary(activity, fetch);
    box.addView(fetch, rowLayout(activity, 16));
    clear = activity.button("清理本题库图片缓存", () -> new AlertDialog.Builder(activity)
        .setTitle("清理图片缓存？")
        .setMessage("仅删除本题库独用的图片。链接失效后可能无法再次下载，建议先做完整备份。")
        .setPositiveButton("清理", (d, w) -> clearExclusive())
        .setNegativeButton("取消", null).show());
    box.addView(clear, rowLayout(activity, 8));
    box.addView(text(activity, "按链接去重，只下载缺少的图片。可随时停止，下次继续。请留意移动数据用量。",
        13, activity.palette.onSurfaceVariant), rowLayout(activity, 12));
    dialog.setOnDismissListener(d -> stop = true);
  }

  void show() {
    dialog.show();
    check(false);
  }

  private void toggleDownload() {
    if (running) {
      stop = true;
      fetch.setEnabled(false);
    } else check(true);
  }

  private void check(boolean download) {
    running = download;
    stop = false;
    fetch.setText(download ? "停止下载" : "正在检查…");
    fetch.setEnabled(download);
    clear.setEnabled(false);
    detail.setText("");
    progress.setIndeterminate(!download);
    JSONObject bank = activity.bank;
    worker.execute(() -> {
      if (links == null) links = links(bank);
      int total = links.size(), saved = 0, failures = 0;
      long bytes = 0;
      List<Integer> failed = new ArrayList<>();
      for (Map.Entry<String, Integer> item : links.entrySet()) {
        if (stop || activity.isDestroyed()) break;
        String url = item.getKey();
        try {
          Bitmap bitmap = store.read(url);
          if (bitmap == null && download) bitmap = store.refresh(url);
          if (bitmap != null) {
            bitmap.recycle();
            bytes += store.file(url).length();
            saved++;
          }
        } catch (IOException | RuntimeException error) {
          if (download) {
            failures++;
            if (failed.size() < 8 && !failed.contains(item.getValue())) failed.add(item.getValue());
          }
        }
        if (download) {
          int ready = saved, missed = failures;
          activity.runOnUiThread(() -> {
            if (!dialog.isShowing()) return;
            summary.setText(activity.getString(R.string.image_count, ready, total));
            progress.setProgress(ready + missed);
          });
        }
      }
      int count = saved, errors = failures;
      long size = bytes;
      activity.runOnUiThread(() -> {
        if (activity.isDestroyed() || !dialog.isShowing()) return;
        running = false;
        if (stop) {
          check(false);
          return;
        }
        progress.setIndeterminate(false);
        progress.setMax(Math.max(1, total));
        progress.setProgress(count);
        summary.setText(total == 0 ? "此题库没有图片链接" : activity.getString(R.string.image_count, count, total));
        String report = "占用空间 " + Formatter.formatFileSize(activity, size);
        if (errors > 0) report += "\n下载失败 " + errors + " 张，涉及题号 " + failed;
        if (count == total && total > 0) report += "\n所有图片均可离线查看";
        detail.setText(report);
        fetch.setText(errors > 0 ? "重试失败图片" : count == total && total > 0 ? "已全部下载" : "下载全部图片");
        fetch.setEnabled(count < total);
        clear.setEnabled(count > 0);
      });
    });
  }

  private void clearExclusive() {
    activity.questionImages.invalidate();
    fetch.setEnabled(false);
    clear.setEnabled(false);
    List<JSONObject> other = activity.sortedBanks();
    other.remove(activity.bank);
    worker.execute(() -> {
      Map<String, Integer> unique = new LinkedHashMap<>(links);
      for (JSONObject bank : other) unique.keySet().removeAll(links(bank).keySet());
      int deleted = 0;
      for (String url : unique.keySet()) {
        if (stop) break;
        try {
          if (Files.deleteIfExists(store.file(url).toPath())) deleted++;
        } catch (IOException ignored) {
          // Rescan below to reflect any files that could not be removed.
        }
      }
      int count = deleted;
      activity.runOnUiThread(() -> {
        if (!dialog.isShowing() || activity.isDestroyed()) return;
        activity.toast("已清理 " + count + " 张，其他题库共用的图片已保留");
        check(false);
      });
    });
  }
}
