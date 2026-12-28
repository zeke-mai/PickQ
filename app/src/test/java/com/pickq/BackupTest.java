package com.pickq;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.Uri;
import android.os.Looper;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.concurrent.TimeUnit;
import java.util.zip.*;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowAlertDialog;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class BackupTest {
  private static final String URL = "https://example.invalid/figure";
  private MainActivity a;
  private ActivityController<MainActivity> controller;
  private QuestionImageStore store;

  @Before public void setup() throws Exception {
    RuntimeEnvironment.getApplication().getSharedPreferences("settings", 0)
        .edit().clear().putBoolean("updates", false).commit();
    controller = Robolectric.buildActivity(MainActivity.class).setup().visible();
    a = controller.get();
    a.prefs.edit().putString("folders", "[\"数学\",\"空目录\"]").putBoolean("darkMode", true)
        .putString("themePalette", "LAVENDER").putLong("randomSeed:b", 4L)
        .putLong("randomSeed:b2", Long.MIN_VALUE + 577).putInt("position:b", 0)
        .putString("position:b:question", "q").putBoolean("shuffle", true).commit();
    JSONObject q = new JSONObject().put("id", "q").put("title", "如图<img href='" + URL + "'>")
        .put("type", "简答题").put("note", "私人笔记").put("starred", true).put("mark", "重点")
        .put("response", "已作答").put("wrong", 4).put("reviewDue", 12345L).put("reviewStage", 2);
    a.bank = new JSONObject().put("name", "微积分").put("folder", "数学").put("id", "b")
        .put("questions", new JSONArray().put(q)).put("examHistory", new JSONArray().put(
            new JSONObject().put("score", "93").put("total", "100")));
    a.banks = new JSONArray().put(a.bank).put(new JSONObject().put("name", "物理").put("id", "b2")
        .put("questions", new JSONArray().put(new JSONObject(q.toString()).put("id", "q2").put("cut", true))));
    store = new QuestionImageStore(new File(a.getNoBackupFilesDir(), "question-images"), (url, target) -> {
      Bitmap bitmap = Bitmap.createBitmap(40, 20, Bitmap.Config.ARGB_8888);
      bitmap.eraseColor(Color.GREEN);
      try (OutputStream out = new FileOutputStream(target)) {
        assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, out));
      }
      bitmap.recycle();
    });
    a.questionImages = new QuestionImages(store, Runnable::run, runnable -> {});
    store.refresh(URL).recycle();
    StudySession.start(a, "专项练习", StudyPlan.active(a.bank));
    a.put(a.session.results, "q", new JSONObject().put("right", true).put("response", "本轮回答"));
    a.home();
    a.save();
  }

  @After public void cleanup() {
    controller.pause().stop().destroy();
  }

  private byte[] backup() throws Exception {
    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    assertEquals(1, new BackupArchive.Snapshot(a).write(bytes));
    return bytes.toByteArray();
  }

  private BackupArchive.Prepared stage(byte[] bytes) throws Exception {
    return BackupArchive.read(new ByteArrayInputStream(bytes), a.getNoBackupFilesDir(), store);
  }

  private void waitForWorker() throws Exception {
    shadowOf(Looper.getMainLooper()).idle();
    a.storageWorker.submit(() -> {}).get(20, TimeUnit.SECONDS);
    shadowOf(Looper.getMainLooper()).idle();
  }

  @Test public void pickerRoundTripRestoresEveryBankAndImageAndCanUndo() throws Exception {
    String expected = a.banks.toString();
    a.backup.choose(true);
    Intent pick = shadowOf(a).getNextStartedActivityForResult().intent;
    assertEquals(Intent.ACTION_CREATE_DOCUMENT, pick.getAction());
    assertTrue(pick.getStringExtra(Intent.EXTRA_TITLE).endsWith(".pickq"));
    File file = new File(a.getCacheDir(), "pickq-test.pickq");
    Intent selected = new Intent().setData(Uri.fromFile(file));
    a.onActivityResult(BackupUi.EXPORT, MainActivity.RESULT_OK, selected);
    waitForWorker();
    assertTrue(file.length() > 0);
    a.banks = new JSONArray();
    a.prefs.edit().clear().putBoolean("updates", false).putString("folders", "[\"现有目录\"]").commit();
    Files.delete(store.file(URL).toPath());
    assertTrue(a.save());
    a.onActivityResult(BackupUi.IMPORT, MainActivity.RESULT_OK, selected);
    waitForWorker();
    AlertDialog confirm = ShadowAlertDialog.getLatestAlertDialog();
    assertTrue(a.banks.length() == 0);
    assertFalse(a.backup.previous().exists());
    assertEquals("备份并恢复", confirm.getButton(AlertDialog.BUTTON_POSITIVE).getText().toString());
    confirm.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
    waitForWorker();
    assertEquals(expected, a.banks.toString());
    assertEquals(expected, new String(Files.readAllBytes(new File(a.getFilesDir(), "banks.json").toPath()),
        StandardCharsets.UTF_8));
    assertTrue(a.darkMode);
    assertTrue(a.prefs.getBoolean("shuffle", false));
    assertEquals(4L, a.prefs.getLong("randomSeed:b", 0));
    assertEquals(Long.MIN_VALUE + 577, a.prefs.getLong("randomSeed:b2", 0));
    assertEquals("q", a.prefs.getString("position:b:question", ""));
    assertEquals(0, a.prefs.getInt("position:b", -1));
    assertTrue(a.folderNames().contains("空目录"));
    assertEquals(Color.GREEN, store.read(URL).getPixel(0, 0));
    a.bank = a.banks.getJSONObject(0);
    StudySession.resume(a, "专项练习");
    assertEquals("本轮回答", a.answer(a.questions.get(0)));
    a.home();
    try (BackupArchive.Prepared undo = BackupArchive.inspect(a.backup.previous(), a.getNoBackupFilesDir(), store)) {
      assertEquals(0, undo.imageCount);
      a.backup.install(undo);
      a.restored();
    }
    assertEquals(0, a.banks.length());
    assertFalse(a.darkMode);
    assertTrue(a.folderNames().contains("现有目录"));
    assertNull(store.read(URL));
  }

  @Test public void malformedOrUnrecognizedDataNeverReplacesFilesOrPreferences() throws Exception {
    String before = a.banks.toString();
    byte[] valid = backup();
    assertThrows(IOException.class, () -> stage(Arrays.copyOf(valid, valid.length - 32)));
    assertThrows(IOException.class, () -> stage(replace(valid, "settings.json", "{\"darkMode\":\"false\"}")));
    assertThrows(IOException.class, () -> stage(replace(valid, "manifest.json", "{\"format\":\"PickQ\",\"version\":9}")));
    assertThrows(IOException.class, () -> stage(replace(valid, "banks.json", "[]")));
    assertThrows(IOException.class, () -> stage(replace(valid, "images/" + store.file(URL).getName(), "bad")));
    assertThrows(IOException.class, () -> stage(replace(valid, "unexpected", "data")));
    assertEquals(before, a.banks.toString());
    assertTrue(a.prefs.getBoolean("darkMode", false));
    assertEquals(Color.GREEN, store.read(URL).getPixel(0, 0));
    assertFalse(a.backup.previous().exists());
  }

  @Test public void saveFailureRollsBackSettingsBankAndImages() throws Exception {
    try (BackupArchive.Prepared imported = stage(backup())) {
      a.banks = new JSONArray();
      a.prefs.edit().putBoolean("darkMode", false).commit();
      Files.delete(store.file(URL).toPath());
      assertTrue(a.save());
      File blocker = new File(a.getFilesDir(), "banks.tmp");
      assertTrue(blocker.mkdir());
      assertThrows(IOException.class, () -> a.backup.install(imported));
      assertTrue(blocker.delete());
      assertEquals(0, a.banks.length());
      assertFalse(a.prefs.getBoolean("darkMode", true));
      assertFalse(store.file(URL).isFile());
    }
  }

  private byte[] replace(byte[] source, String key, String value) throws Exception {
    ByteArrayOutputStream data = new ByteArrayOutputStream();
    try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(source));
        ZipOutputStream zip = new ZipOutputStream(data)) {
      ZipEntry file;
      while ((file = in.getNextEntry()) != null) {
        if (file.getName().equals(key)) continue;
        zip.putNextEntry(new ZipEntry(file.getName()));
        zip.write(in.readAllBytes());
        zip.closeEntry();
      }
      zip.putNextEntry(new ZipEntry(key));
      zip.write(value.getBytes(StandardCharsets.UTF_8));
      zip.closeEntry();
    }
    return data.toByteArray();
  }
}
