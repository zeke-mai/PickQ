package com.pickq;

import android.content.SharedPreferences;
import android.graphics.Bitmap;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import java.util.zip.*;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** A .pickq file is a versioned ZIP. Never extract an arbitrary entry path from a document. */
final class BackupArchive {
  private static final int BANK_LIMIT = 32 * 1024 * 1024;
  private static final int SETTINGS_LIMIT = 2 * 1024 * 1024;
  private static final long IMAGE_LIMIT = 2L * 1024 * 1024 * 1024;
  private static final int COUNT_LIMIT = 20000;
  private static final String FORMAT = "PickQ";
  private static final Set<String> TOGGLES = new HashSet<>(Arrays.asList(
      "darkMode", "updates", "auto", "shuffle", "examShuffle", "judgmentShuffle", "examJudgmentShuffle"));

  private BackupArchive() {}

  /** Called on the UI thread. No references into live JSON are passed to the worker. */
  static final class Snapshot {
    final String banks;
    final Map<String, ?> settings;
    final QuestionImageStore store;

    Snapshot(MainActivity a) {
      banks = a.banks.toString();
      settings = a.prefs.getAll();
      store = a.questionImages.store;
    }

    int write(OutputStream output) throws IOException, JSONException {
      try (ZipOutputStream zip = new ZipOutputStream(new BufferedOutputStream(output))) {
        byte[] data = banks.getBytes(StandardCharsets.UTF_8);
        require(data.length <= BANK_LIMIT, "题库数据超过 32 MB");
        JSONArray contents = new JSONArray(banks);
        int questions = validate(contents);
        byte[] prefs = new JSONObject(settings).toString().getBytes(StandardCharsets.UTF_8);
        require(prefs.length <= SETTINGS_LIMIT, "设置数据超过 2 MB");
        settings(new JSONObject(new String(prefs, StandardCharsets.UTF_8)));
        entry(zip, "banks.json", data);
        entry(zip, "settings.json", prefs);
        Set<String> names = imageNames(contents, store);
        long size = 0;
        int count = 0;
        for (String name : names) {
          File file = new File(store.directory, name);
          if (!file.isFile()) continue;
          Bitmap bitmap = QuestionImageStore.decode(file);
          if (bitmap == null) continue;
          bitmap.recycle();
          require(++count <= COUNT_LIMIT, "缓存图片超过 2 万张");
          zip.putNextEntry(new ZipEntry("images/" + name));
          try (InputStream input = new FileInputStream(file)) {
            size += copy(input, zip, QuestionImageStore.MAX_BYTES);
          }
          require(size <= IMAGE_LIMIT, "缓存图片超过 2 GB");
          zip.closeEntry();
        }
        JSONObject info = new JSONObject().put("format", FORMAT).put("version", 1)
            .put("app", BuildConfig.VERSION_NAME).put("created", System.currentTimeMillis())
            .put("banks", contents.length()).put("questions", questions).put("images", count);
        entry(zip, "manifest.json", info.toString().getBytes(StandardCharsets.UTF_8));
        return count;
      }
    }
  }

  private static void entry(ZipOutputStream zip, String name, byte[] data) throws IOException {
    zip.putNextEntry(new ZipEntry(name));
    zip.write(data);
    zip.closeEntry();
  }

  private static Set<String> imageNames(JSONArray banks, QuestionImageStore store) {
    Set<String> names = new LinkedHashSet<>();
    for (int i = 0; i < banks.length(); i++)
      for (String url : OfflineImages.links(banks.optJSONObject(i)).keySet())
        names.add(store.file(url).getName());
    return names;
  }

  static final class Prepared implements AutoCloseable {
    final JSONArray banks;
    final Map<String, Object> settings;
    final File images;
    final int questionCount, imageCount;

    Prepared(JSONArray banks, Map<String, Object> settings, File images, int questions, int count) {
      this.banks = banks;
      this.settings = settings;
      this.images = images;
      this.questionCount = questions;
      this.imageCount = count;
    }

    @Override public void close() {
      clean(images);
    }
  }

  static Prepared read(InputStream source, File parent, QuestionImageStore store)
      throws IOException, JSONException {
    File input = File.createTempFile("pickq-import-", ".zip", parent);
    try {
      try (OutputStream out = new FileOutputStream(input)) {
        copy(source, out, IMAGE_LIMIT + BANK_LIMIT + SETTINGS_LIMIT + 16 * 1024 * 1024);
      }
      return inspect(input, parent, store);
    } finally {
      input.delete();
    }
  }

  static Prepared inspect(File input, File parent, QuestionImageStore store)
      throws IOException, JSONException {
    File staging = Files.createTempDirectory(parent.toPath(), "pickq-restore-").toFile();
    boolean valid = false;
    try (ZipFile zip = new ZipFile(input)) {
      require(zip.size() >= 3 && zip.size() <= COUNT_LIMIT + 3, "备份文件数量异常");
      JSONObject manifest = new JSONObject(json(zip, "manifest.json", 8192));
      require(FORMAT.equals(manifest.optString("format")) && manifest.optInt("version") == 1,
          "不支持的备份格式或版本");
      JSONArray banks = new JSONArray(json(zip, "banks.json", BANK_LIMIT));
      int questions = validate(banks);
      Map<String, Object> prefs = settings(new JSONObject(json(zip, "settings.json", SETTINGS_LIMIT)));
      require(banks.length() == manifest.getInt("banks") && questions == manifest.getInt("questions"),
          "题库或题目数量不一致");
      Set<String> allowed = imageNames(banks, store);
      Set<String> seen = new HashSet<>();
      int count = 0;
      long total = 0;
      Enumeration<? extends ZipEntry> entries = zip.entries();
      while (entries.hasMoreElements()) {
        ZipEntry e = entries.nextElement();
        String name = e.getName();
        require(seen.add(name), "备份包含重复文件");
        if (name.equals("manifest.json") || name.equals("banks.json") || name.equals("settings.json")) continue;
        require(name.startsWith("images/") && allowed.remove(name.substring(7)), "备份包含未知文件");
        File image = new File(staging, name.substring(7));
        try (OutputStream out = new FileOutputStream(image)) {
          total += extract(zip, e, out, QuestionImageStore.MAX_BYTES);
        }
        require(total <= IMAGE_LIMIT, "缓存图片超过 2 GB");
        Bitmap bitmap = QuestionImageStore.decode(image);
        require(bitmap != null, "备份中包含损坏的图片");
        bitmap.recycle();
        count++;
      }
      require(count == manifest.getInt("images"), "备份图片不完整");
      valid = true;
      return new Prepared(banks, prefs, staging, questions, count);
    } finally {
      if (!valid) clean(staging);
    }
  }

  private static String json(ZipFile zip, String name, int limit) throws IOException {
    ZipEntry entry = zip.getEntry(name);
    require(entry != null, "备份缺少 " + name);
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    extract(zip, entry, out, limit);
    return StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(out.toByteArray())).toString();
  }

  private static long extract(ZipFile zip, ZipEntry entry, OutputStream out, int limit) throws IOException {
    require(entry.getSize() >= 0 && entry.getSize() <= limit, "备份条目过大");
    try (CheckedInputStream in = new CheckedInputStream(zip.getInputStream(entry), new CRC32())) {
      long size = copy(in, out, limit);
      require(size == entry.getSize() && in.getChecksum().getValue() == entry.getCrc(), "备份校验失败");
      return size;
    }
  }

  private static long copy(InputStream in, OutputStream out, long limit) throws IOException {
    byte[] bytes = new byte[32768];
    long total = 0;
    int n;
    while ((n = in.read(bytes)) != -1) {
      total += n;
      require(total <= limit, "文件大小超出备份限制");
      out.write(bytes, 0, n);
    }
    return total;
  }

  private static int validate(JSONArray banks) throws JSONException, IOException {
    int count = 0;
    Set<String> ids = new HashSet<>();
    for (int i = 0; i < banks.length(); i++) {
      JSONObject bank = banks.getJSONObject(i);
      require(!bank.optString("id").isEmpty() && ids.add(bank.optString("id"))
          && !bank.optString("name").trim().isEmpty(), "题库名字或标识异常");
      JSONArray questions = bank.getJSONArray("questions");
      Set<String> qids = new HashSet<>();
      for (int j = 0; j < questions.length(); j++) {
        JSONObject q = questions.getJSONObject(j);
        require(!q.optString("id").isEmpty() && qids.add(q.optString("id"))
            && !q.optString("type").isEmpty() && q.has("title"), "题目信息异常");
        if (q.optString("type").contains("选") || q.optString("type").equals("判断题")
            || q.optString("type").equals("排序题")) q.getJSONObject("options");
      }
      count += questions.length();
      if (bank.has("examHistory")) {
        JSONArray history = bank.getJSONArray("examHistory");
        for (int h = 0; h < history.length(); h++) history.getJSONObject(h);
      }
      if (bank.has("studyRounds")) {
        JSONObject rounds = bank.getJSONObject("studyRounds");
        for (String mode : StudySession.MODES) {
          if (!rounds.has(mode)) continue;
          JSONObject round = rounds.getJSONObject(mode);
          round.getJSONArray("ids");
          round.getJSONObject("results");
        }
      }
    }
    return count;
  }

  // The key determines the storage type. Even a small random seed must be written as a long.
  private static Map<String, Object> settings(JSONObject prefs) throws JSONException, IOException {
    Map<String, Object> result = new HashMap<>();
    Iterator<String> keys = prefs.keys();
    while (keys.hasNext()) {
      String key = keys.next();
      Object value = prefs.get(key);
      if (TOGGLES.contains(key)) {
        require(value instanceof Boolean, "设置项类型异常");
      } else if (key.equals("folders") || key.equals("themePalette") || key.equals("repo") || key.equals("reading")
          || ((key.startsWith("position:") || key.startsWith("randomPosition:")) && key.endsWith(":question"))) {
        require(value instanceof String, "设置项不是文本");
        if (key.equals("folders")) new JSONArray((String) value);
      } else if (key.startsWith("randomSeed:")) {
        require(value instanceof Long || value instanceof Integer, "随机种子异常");
        value = ((Number) value).longValue();
      } else if (key.startsWith("position:") || key.startsWith("randomPosition:")) {
        require(value instanceof Integer && (int) value >= 0, "题目位置异常");
      } else continue;
      result.put(key, value);
    }
    return result;
  }

  static boolean replace(SharedPreferences prefs, Map<String, ?> values) {
    SharedPreferences.Editor edit = prefs.edit().clear();
    for (Map.Entry<String, ?> entry : values.entrySet()) {
      String key = entry.getKey();
      Object value = entry.getValue();
      if (value instanceof Boolean b) edit.putBoolean(key, b);
      else if (value instanceof Integer i) edit.putInt(key, i);
      else if (value instanceof Long l) edit.putLong(key, l);
      else if (value instanceof String s) edit.putString(key, s);
    }
    return edit.commit();
  }

  static void clean(File directory) {
    File[] files = directory.listFiles();
    if (files != null) for (File file : files) if (file.isFile()) file.delete();
    directory.delete();
  }

  private static void require(boolean valid, String message) throws IOException {
    if (!valid) throw new IOException(message);
  }
}
