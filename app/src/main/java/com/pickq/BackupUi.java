package com.pickq;

import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import java.io.*;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import org.json.JSONArray;

/** Document picker, validation preview and one local undo point. */
final class BackupUi {
  static final int EXPORT = 6, IMPORT = 7;
  private final MainActivity a;
  private AlertDialog progress, preview;

  BackupUi(MainActivity activity) {
    a = activity;
  }

  File previous() {
    return new File(a.getNoBackupFilesDir(), "previous.pickq");
  }

  void show() {
    LinearLayout box = a.settingsContent();
    AlertDialog dialog = a.settingsDialog("备份与恢复", box, "关闭", null);
    box.addView(MaterialComponents.text(a, "备份全部题库、文件夹、作答与复习进度、收藏、标记、笔记、考试记录、设置和已保存的题目图片。",
        15, a.palette.onSurface));
    MaterialComponents.caption(a, box, "完整备份 · .pickq");
    a.settingsAction(box, dialog, R.drawable.ic_backup, "导出完整备份", false, () -> choose(true));
    a.settingsAction(box, dialog, R.drawable.ic_folder_open, "从备份恢复", false, () -> choose(false));
    if (previous().isFile()) {
      a.settingsAction(box, dialog, R.drawable.ic_history, "恢复上次替换前的数据", false, () -> prepare(null));
    }
    box.addView(MaterialComponents.text(a, "备份文件未加密，请妥善保管。仅恢复可信的文件。恢复前会在本机保留一个回退副本，卸载应用会删除该副本。",
        13, a.palette.onSurfaceVariant), MaterialComponents.rowLayout(a, 12));
    dialog.show();
  }

  void choose(boolean export) {
    Intent intent = new Intent(export ? Intent.ACTION_CREATE_DOCUMENT : Intent.ACTION_OPEN_DOCUMENT)
        .addCategory(Intent.CATEGORY_OPENABLE).setType(export ? "application/octet-stream" : "*/*");
    if (export) intent.putExtra(Intent.EXTRA_TITLE, "PickQ-"
        + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")) + ".pickq");
    try {
      a.startActivityForResult(intent, export ? EXPORT : IMPORT);
    } catch (ActivityNotFoundException unavailable) {
      a.toast("未找到系统文件选择器");
    }
  }

  void complete(int request, Uri uri) {
    if (uri == null) return;
    if (request == IMPORT) prepare(uri);
    else {
      BackupArchive.Snapshot snapshot = new BackupArchive.Snapshot(a);
      run("正在导出备份…", () -> {
        try (OutputStream output = a.getContentResolver().openOutputStream(uri, "wt")) {
          if (output == null) throw new IOException("无法写入所选位置");
          int images = snapshot.write(output);
          return () -> a.toast("已导出完整备份，包含 " + images + " 张图片");
        }
      }, null);
    }
  }

  private void prepare(Uri uri) {
    File parent = a.getNoBackupFilesDir();
    QuestionImageStore store = a.questionImages.store;
    run("正在校验备份…", () -> {
      BackupArchive.Prepared prepared;
      if (uri == null) prepared = BackupArchive.inspect(previous(), parent, store);
      else try (InputStream input = a.getContentResolver().openInputStream(uri)) {
        if (input == null) throw new IOException("无法读取备份文件");
        prepared = BackupArchive.read(input, parent, store);
      }
      return () -> {
        if (a.isDestroyed() || a.isFinishing()) prepared.close();
        else confirm(prepared);
      };
    }, null);
  }

  private void confirm(BackupArchive.Prepared data) {
    String details = data.banks.length() + " 个题库  ·  " + data.questionCount + " 题  ·  "
        + data.imageCount + " 张图片";
    preview = new AlertDialog.Builder(a).setTitle("确认恢复备份？")
        .setMessage(details + "\n\n将替换当前全部题库、记录、图片和设置。操作前会自动备份当前数据，可在此处回退。")
        .setNegativeButton("取消", null)
        .setPositiveButton("备份并恢复", (d, w) -> {
          preview.setOnDismissListener(null);
          preview = null;
          BackupArchive.Snapshot current = new BackupArchive.Snapshot(a);
          run("正在备份当前数据…", () -> {
            savePrevious(current);
            return () -> {
              try (data) {
                if (a.isDestroyed() || a.isFinishing()) return;
                install(data);
                a.restored();
                a.toast("已恢复 " + details);
              } catch (IOException | RuntimeException error) {
                failed(error);
              }
            };
          }, data);
        }).create();
    preview.setOnDismissListener(d -> {
      data.close();
      preview = null;
    });
    preview.show();
  }

  void savePrevious(BackupArchive.Snapshot current) throws IOException, org.json.JSONException {
    File temp = File.createTempFile("pickq-before-", ".tmp", a.getNoBackupFilesDir());
    try {
      try (OutputStream output = new FileOutputStream(temp)) {
        current.write(output);
      }
      Files.move(temp.toPath(), previous().toPath(), StandardCopyOption.ATOMIC_MOVE,
          StandardCopyOption.REPLACE_EXISTING);
    } finally {
      temp.delete();
    }
  }

  /** Only directory renames and the regular atomic save run on the main thread. */
  void install(BackupArchive.Prepared data) throws IOException {
    JSONArray before = a.banks;
    Map<String, ?> prefs = a.prefs.getAll();
    QuestionImageStore store = a.questionImages.store;
    File live = store.directory;
    File prior = new File(data.images.getParentFile(), data.images.getName() + "-prior");
    synchronized (store) {
      a.questionImages.invalidate();
      boolean moved = false, installed = false;
      try {
        if (live.exists()) {
          Files.move(live.toPath(), prior.toPath(), StandardCopyOption.ATOMIC_MOVE);
          moved = true;
        }
        Files.move(data.images.toPath(), live.toPath(), StandardCopyOption.ATOMIC_MOVE);
        installed = true;
        a.banks = data.banks;
        if (!BackupArchive.replace(a.prefs, data.settings) || !a.save())
          throw new IOException("保存失败，请检查可用空间");
      } catch (IOException | RuntimeException error) {
        a.banks = before;
        BackupArchive.replace(a.prefs, prefs);
        if (installed) Files.move(live.toPath(), data.images.toPath(), StandardCopyOption.ATOMIC_MOVE);
        if (moved) Files.move(prior.toPath(), live.toPath(), StandardCopyOption.ATOMIC_MOVE);
        throw error;
      }
    }
    if (prior.isDirectory()) a.storageWorker.execute(() -> BackupArchive.clean(prior));
  }

  private interface Work {
    Runnable perform() throws Exception;
  }

  private void run(String message, Work work, BackupArchive.Prepared cleanup) {
    LinearLayout box = a.settingsContent();
    box.addView(new ProgressBar(a));
    progress = new AlertDialog.Builder(a).setTitle(message).setView(box).setCancelable(false).show();
    a.storageWorker.execute(() -> {
      try {
        Runnable finish = work.perform();
        a.runOnUiThread(() -> {
          dismissProgress();
          finish.run();
        });
      } catch (Exception error) {
        if (cleanup != null) cleanup.close();
        a.runOnUiThread(() -> {
          dismissProgress();
          if (!a.isDestroyed()) failed(error);
        });
      }
    });
  }

  private void failed(Exception error) {
    new AlertDialog.Builder(a).setTitle("备份操作失败")
        .setMessage("请检查文件格式与剩余空间。\n" + error.getMessage()).setPositiveButton("知道了", null).show();
  }

  private void dismissProgress() {
    if (progress != null) progress.dismiss();
    progress = null;
  }

  void close() {
    dismissProgress();
    if (preview != null) preview.dismiss();
  }
}
