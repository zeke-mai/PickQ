package com.pickq;

import static com.pickq.ExpressiveTheme.*;

import android.app.*;
import android.content.*;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import org.json.*;

public class MainActivity extends Activity {
  JSONArray banks = new JSONArray();
  JSONObject bank;
  ArrayList<JSONObject> questions = new ArrayList<>();
  Map<String, String> examAnswers = new HashMap<>();
  final ExamFlow examFlow = new ExamFlow(this);
  final BankExport bankExport = new BankExport(this);
  final CutQuestions cutQuestions = new CutQuestions(this);
  final QuestionTools questionTools = new QuestionTools(this);
  final DuplicateQuestions duplicateQuestions = new DuplicateQuestions(this);
  final ExplanationImport explanationImport = new ExplanationImport(this);
  Map<String, List<String>> orders = new HashMap<>();
  int index = 0;
  boolean exam = false, review = false;
  String screen = "home";
  LinearLayout root, body, bar;
  boolean downloading;
  FrameLayout practiceViewport;
  final Map<Integer, PracticePage> practicePages = new HashMap<>();
  final Map<String, String> pendingAnswers = new HashMap<>();
  boolean turning, dragging;
  int pageRevision;
  boolean practiceExam, practiceReview;
  JSONObject practiceBank;
  final Handler ui = new Handler(Looper.getMainLooper());
  final Object storageLock = new Object();
  final java.util.concurrent.atomic.AtomicLong storageVersion =
      new java.util.concurrent.atomic.AtomicLong();
  final java.util.concurrent.ExecutorService storageWorker =
      java.util.concurrent.Executors.newSingleThreadExecutor();
  boolean pendingSave;

  android.content.SharedPreferences prefs;
  String draft = "";

  TextView progressLabel;
  LinearLayout resultBar;
  LinearLayout resultStats;
  Dialog questionOverview;
  long importGeneration;
  Uri pendingImportUri;
  ProgressDialog importProgress;
  ImportReview.Report previewReport;
  EditText importName;
  CheckBox skipImportDuplicates, onlyImportIssues;
  Button importConfirm;
  ListView importList;

  void put(JSONObject o, String k, Object v) {
    try {
      o.put(k, v);
    } catch (Exception e) {
      throw new RuntimeException(e);
    }
  }

  String id(JSONObject q) {
    return q.optString("id");
  }

  String answer(JSONObject q) {
    return exam ? examAnswers.getOrDefault(id(q), "") : q.optString(responseKey());
  }

  String responseKey() {
    if (mistakePractice) return "mistakeResponse";
    return randomPractice ? "randomResponse" : "response";
  }

  String rightKey() {
    if (mistakePractice) return "mistakeRight";
    return randomPractice ? "randomRight" : "right";
  }

  Palette palette = Palette.LAVENDER;

  public void onCreate(Bundle b) {
    super.onCreate(b);
    prefs = getSharedPreferences("settings", 0);
    applyPalette(Palette.read(prefs.getString("themePalette", "")));
    try {
      File f = new File(getFilesDir(), "banks.json");
      if (f.exists())
        banks =
            new JSONArray(
                new String(
                    java.nio.file.Files.readAllBytes(f.toPath()),
                    java.nio.charset.StandardCharsets.UTF_8));
    } catch (Exception e) {
      toast("题库读取失败：" + e.getMessage());
    }
    boolean migrated = false;
    for (int i = 0; i < banks.length(); i++)
      if (!banks.optJSONObject(i).has("id")) {
        put(banks.optJSONObject(i), "id", UUID.randomUUID().toString());
        migrated = true;
      }
    if (migrated) save();
    bankExport.restore(b);
    explanationImport.restore(b);
    home();
    if (b != null && b.containsKey("pendingImportUri"))
      requestImport(Uri.parse(b.getString("pendingImportUri")));
    else if (!handleIncomingIntent(getIntent())) checkUpdate(false);
  }

  boolean save() {
    pendingSave = false;
    ui.removeCallbacks(deferredSave);
    return writeSnapshot(banks.toString(), storageVersion.incrementAndGet());
  }

  boolean writeSnapshot(String data, long version) {
    synchronized (storageLock) {
      if (version != storageVersion.get()) return true;
      try {
        File temp = new File(getFilesDir(), "banks.tmp");
        try (FileOutputStream out = new FileOutputStream(temp)) {
          out.write(data.getBytes(java.nio.charset.StandardCharsets.UTF_8));
          out.getFD().sync();
        }
        java.nio.file.Files.move(temp.toPath(), new File(getFilesDir(), "banks.json").toPath(),
            java.nio.file.StandardCopyOption.ATOMIC_MOVE,
            java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        return true;
      } catch (Exception e) {
        ui.post(() -> toast("保存失败：" + e.getMessage()));
        return false;
      }
    }
  }

  final Runnable deferredSave =
      new Runnable() {
        public void run() {
          if (turning || dragging) {
            ui.postDelayed(this, 350);
            return;
          }
          // Snapshot JSON only while idle; the worker never reads mutable UI state.
          pendingSave = false;
          String snapshot = banks.toString();
          long version = storageVersion.incrementAndGet();
          storageWorker.execute(() -> writeSnapshot(snapshot, version));
        }
      };

  void saveWhenIdle() {
    pendingSave = true;
    ui.removeCallbacks(deferredSave);
    ui.postDelayed(deferredSave, 350);
  }

  @Override
  protected void onPause() {
    super.onPause();
    if (pendingSave || screen.equals("practice")) save();
  }

  @Override
  protected void onDestroy() {
    importGeneration++;
    if (importProgress != null) importProgress.dismiss();
    screen = "closed";
    pageRevision++;
    practiceViewport = null;
    practicePages.clear();
    ui.removeCallbacksAndMessages(null);
    storageWorker.shutdown();
    super.onDestroy();
  }

  int dp(int n) {
    return (int) (n * getResources().getDisplayMetrics().density);
  }

  void toast(String s) {
    Toast.makeText(this, s, Toast.LENGTH_LONG).show();
  }

  TextView label(String s, int size) {
    TextView t = new TextView(this);
    t.setText(s);
    t.setTextSize(size);
    t.setLineSpacing(dp(2), 1.10f);
    if (size >= 18) emphasize(t, 650);
    t.setTextColor(ON_SURFACE);
    t.setPadding(dp(12), dp(12), dp(12), dp(12));
    return t;
  }

  GradientDrawable bg(int c) {
    return surface(this, c, 20);
  }

  Button button(String s, Runnable r) {
    Button b = new Button(this);
    b.setText(s);
    b.setAllCaps(false);
    b.setTextSize(15);
    b.setTextColor(ON_SECONDARY_CONTAINER);
    emphasize(b, 550);
    b.setStateListAnimator(null);
    b.setMinWidth(dp(48));
    b.setMinimumWidth(dp(48));
    b.setMinHeight(dp(48));
    b.setMinimumHeight(dp(48));
    b.setPadding(dp(16), dp(10), dp(16), dp(10));
    b.setBackground(clickable(this, outlined(this, palette.surface, 24, false)));
    LinearLayout.LayoutParams layout = new LinearLayout.LayoutParams(-2, -2);
    layout.setMarginStart(dp(6));
    layout.setMarginEnd(dp(2));
    b.setLayoutParams(layout);
    b.setOnClickListener(v -> r.run());
    return b;
  }

  void stylePrimary(Button button) {
    int[][] states = {{-android.R.attr.state_enabled}, {}};
    button.setTextColor(new android.content.res.ColorStateList(
        states, new int[] {ON_SURFACE_VARIANT, ON_PRIMARY}));
    android.graphics.drawable.StateListDrawable shape = new android.graphics.drawable.StateListDrawable();
    shape.addState(states[0], surface(this, palette.surfaceContainer, 24));
    shape.addState(states[1], clickable(this, surface(this, palette.primary, 24)));
    button.setBackground(shape);
  }

  void shell(String title) {
    if (questionOverview != null) questionOverview.dismiss();
    pageRevision++;
    practiceViewport = null;
    practicePages.clear();
    turning = false;
    dragging = false;
    resultBar = null;
    resultStats = null;
    root = new LinearLayout(this);
    root.setOrientation(LinearLayout.VERTICAL);
    root.setPadding(dp(16), 0, dp(16), dp(8));
    root.setBackgroundColor(palette.surface);
    setContentView(root);
    bar = new LinearLayout(this);
    bar.setGravity(Gravity.CENTER_VERTICAL);
    bar.setMinimumHeight(dp(64));
    TextView t = label(title, 22);
    if (!title.isEmpty()) MaterialComponents.markHeading(t);
    t.setPaddingRelative(dp(8), dp(8), dp(8), dp(8));
    t.setMaxLines(2);
    t.setEllipsize(android.text.TextUtils.TruncateAt.END);
    bar.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
    root.addView(bar);
    ScrollView scroll = new SwipeScroll();
    body = new LinearLayout(this);
    body.setOrientation(LinearLayout.VERTICAL);
    scroll.setFillViewport(true);
    scroll.setVerticalScrollBarEnabled(false);
    scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
    scroll.addView(body);
    root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
  }

  void addBack(String description, Runnable navigate) {
    bar.addView(MaterialComponents.iconButton(this, R.drawable.ic_arrow_back, description, navigate), 0);
  }

  private void addSettings(String description, Runnable action) {
    ImageButton menu = MaterialComponents.iconButton(this, R.drawable.ic_more_vert, description, action);
    menu.setId(R.id.page_settings);
    bar.addView(menu);
  }

  void home() {
    screen = "home";
    shell("我的题库");
    addSettings("总设置", this::settings);
    MaterialComponents.section(this, "文件夹", button("新建文件夹", () -> createFolder(null)));
    List<String> folders = folderNames();
    List<JSONObject> items = sortedBanks();
    for (int i = 0; i < folders.size(); i++) {
      String name = folders.get(i);
      int countInFolder = 0;
      for (JSONObject item : items) if (name.equals(item.optString("folder"))) countInFolder++;
      MaterialComponents.listItem(this, name, countInFolder + " 个题库", R.drawable.ic_folder,
          palette.surfaceContainer, ON_SURFACE, i == 0, i == folders.size() - 1,
          () -> folderPage(name));
    }
    MaterialComponents.section(this, "未分组题库", null);
    List<JSONObject> ungrouped = new ArrayList<>();
    for (JSONObject item : items) if (item.optString("folder").isEmpty()) ungrouped.add(item);
    bankList(ungrouped);
    if (banks.length() == 0) body.addView(label("暂无题库", 15));
    cloudCard();
    addImportFab();
  }

  private void addImportFab() {
    ScrollView list = (ScrollView) body.getParent();
    root.removeView(list);
    FrameLayout layer = new FrameLayout(this);
    root.addView(layer, new LinearLayout.LayoutParams(-1, 0, 1));
    list.setPadding(0, 0, 0, dp(80));
    list.setClipToPadding(false);
    layer.addView(list, new FrameLayout.LayoutParams(-1, -1));

    ImageButton add = new ImageButton(this);
    add.setImageResource(R.drawable.ic_add);
    add.setImageTintList(android.content.res.ColorStateList.valueOf(palette.onPrimaryContainer));
    add.setScaleType(ImageView.ScaleType.CENTER);
    add.setPadding(0, 0, 0, 0);
    add.setBackground(clickable(this, surface(this, palette.primaryContainer, 16)));
    add.setStateListAnimator(null);
    add.setElevation(dp(6));
    add.setContentDescription("导入题库");
    add.setOnClickListener(v -> chooseQuestionFile());
    FrameLayout.LayoutParams placement =
        new FrameLayout.LayoutParams(dp(56), dp(56), Gravity.BOTTOM | Gravity.END);
    placement.setMarginEnd(dp(4));
    placement.bottomMargin = dp(8);
    layer.addView(add, placement);
  }

  private void chooseQuestionFile() {
    Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
    intent.setType("*/*");
    intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[] {
      "application/vnd.ms-excel", SharedWorkbookProvider.MIME, "application/octet-stream"
    });
    intent.addCategory(Intent.CATEGORY_OPENABLE);
    startActivityForResult(intent, 1);
  }

  ArrayList<JSONObject> sortedBanks() {
    ArrayList<JSONObject> list = new ArrayList<>();
    for (int i = 0; i < banks.length(); i++) list.add(banks.optJSONObject(i));
    list.sort((a, b) -> Long.compare(b.optLong("visited"), a.optLong("visited")));
    return list;
  }

  private void bankList(List<JSONObject> items) {
    for (int i = 0; i < items.size(); i++) {
      JSONObject item = items.get(i);
      MaterialComponents.listItem(this,
          item.optString("name"),
          item.optJSONArray("questions").length()
              + " 题 · 导入于 "
              + android.text.format.DateFormat.format("yyyy-MM-dd HH:mm", item.optLong("imported")),
          R.drawable.ic_library, palette.surfaceLow, ON_SURFACE, i == 0, i == items.size() - 1,
          () -> {
            bank = item;
            put(bank, "visited", System.currentTimeMillis());
            save();
            bankPage();
          });
    }
  }

  List<String> folderNames() {
    LinkedHashSet<String> names = new LinkedHashSet<>();
    try {
      JSONArray stored = new JSONArray(prefs.getString("folders", "[]"));
      for (int i = 0; i < stored.length(); i++)
        if (!stored.optString(i).isEmpty()) names.add(stored.optString(i));
    } catch (JSONException ignored) {
    }
    for (JSONObject item : sortedBanks())
      if (!item.optString("folder").isEmpty()) names.add(item.optString("folder"));
    return new ArrayList<>(names);
  }

  void folderPage(String name) {
    screen = "folder";
    shell(name);
    addBack("返回主界面", this::home);
    addSettings("文件夹设置", () -> {
      LinearLayout box = settingsContent();
      AlertDialog dialog = settingsDialog("文件夹设置", box, "关闭", null);
      settingsAction(box, dialog, "删除文件夹", true, () -> deleteFolder(name));
      dialog.show();
    });
    List<JSONObject> items = new ArrayList<>();
    for (JSONObject item : sortedBanks())
      if (name.equals(item.optString("folder"))) items.add(item);
    bankList(items);
    if (items.isEmpty()) body.addView(label("文件夹还是空的，可在题库设置中将题库移入。", 15));
  }

  void deleteFolder(String name) {
    int count = 0;
    for (JSONObject item : sortedBanks()) if (name.equals(item.optString("folder"))) count++;
    new AlertDialog.Builder(this)
        .setTitle("删除文件夹")
        .setMessage("确定删除“" + name + "”？其中 " + count + " 个题库将移回主界面的未分组题库，题目、练习进度和错题记录都会保留。")
        .setNegativeButton("取消", null)
        .setPositiveButton(
            "删除",
            (d, w) -> {
              List<String> folders = folderNames();
              folders.remove(name);
              ArrayList<JSONObject> moved = new ArrayList<>();
              for (JSONObject item : sortedBanks())
                if (name.equals(item.optString("folder"))) {
                  moved.add(item);
                  put(item, "folder", "");
                }
              if (!save()) {
                for (JSONObject item : moved) put(item, "folder", name);
                return;
              }
              prefs.edit().putString("folders", new JSONArray(folders).toString()).apply();
              home();
              toast("文件夹已删除，题库已保留");
            })
        .show();
  }

  void createFolder(JSONObject toMove) {
    EditText input = new EditText(this);
    input.setSingleLine();
    input.setHint("文件夹名字");
    AlertDialog dialog =
        new AlertDialog.Builder(this)
            .setTitle("新建文件夹")
            .setView(input)
            .setPositiveButton("创建", null)
            .setNegativeButton("取消", null)
            .create();
    dialog.setOnShowListener(
        v ->
            dialog
                .getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(
                    w -> {
                      String name = input.getText().toString().trim();
                      if (name.isEmpty()) {
                        input.setError("请输入文件夹名字");
                        return;
                      }
                      if (name.length() > 60) {
                        input.setError("名字最多 60 个字符");
                        return;
                      }
                      List<String> names = folderNames();
                      if (names.contains(name)) {
                        input.setError("已存在同名文件夹");
                        return;
                      }
                      names.add(name);
                      prefs.edit().putString("folders", new JSONArray(names).toString()).apply();
                      if (toMove != null) {
                        put(toMove, "folder", name);
                        save();
                        bankPage();
                      } else home();
                      dialog.dismiss();
                    }));
    dialog.show();
  }

  void bankSettings() {
    LinearLayout box = settingsContent();
    AlertDialog dialog = settingsDialog("题库设置", box, "关闭", null);
    settingsAction(box, dialog, "编辑题库名字", false, this::renameBank);
    settingsAction(box, dialog, "移动至文件夹", false, this::moveBank);
    settingsAction(box, dialog, "合并题库", false, this::chooseBankToMerge);
    settingsAction(box, dialog, "导出题库", false, () -> bankExport.showOptions(bank));
    settingsAction(box, dialog, "导入解析", false, () -> explanationImport.chooseFile(bank));
    settingsAction(box, dialog, "检查重复题", false, duplicateQuestions::show);
    settingsAction(box, dialog, "删除题库", true, this::deleteBank);
    dialog.show();
  }

  void chooseBankToMerge() {
    JSONObject first = bank;
    List<JSONObject> candidates = sortedBanks();
    candidates.remove(first);
    if (candidates.isEmpty()) {
      toast("至少需要两个题库才能合并");
      return;
    }
    String[] labels = new String[candidates.size()];
    for (int i = 0; i < candidates.size(); i++) {
      JSONObject candidate = candidates.get(i);
      String folder = candidate.optString("folder");
      labels[i] = candidate.optString("name") + " · "
          + candidate.optJSONArray("questions").length() + " 题"
          + (folder.isEmpty() ? "" : " · " + folder);
    }
    new AlertDialog.Builder(this)
        .setTitle("选择要合并的题库")
        .setItems(labels, (dialog, which) -> confirmBankMerge(first, candidates.get(which)))
        .setNegativeButton("取消", null)
        .show();
  }

  void confirmBankMerge(JSONObject first, JSONObject second) {
    LinearLayout box = settingsContent();
    int count = first.optJSONArray("questions").length() + second.optJSONArray("questions").length();
    box.addView(label("创建包含 " + count + " 题的新题库，保留两个原题库。", 15));
    EditText name = new EditText(this);
    name.setSingleLine(true);
    name.setHint("新题库名字");
    String suggested = first.optString("name") + " + " + second.optString("name");
    name.setText(suggested.length() <= 100 ? suggested : "合并题库");
    name.setSelectAllOnFocus(true);
    box.addView(name);
    AlertDialog dialog = settingsDialog("合并题库", box, "合并", null);
    dialog.setButton(AlertDialog.BUTTON_NEGATIVE, "取消", (DialogInterface.OnClickListener) null);
    dialog.setOnShowListener(
        v -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(
            w -> {
              String title = name.getText().toString().trim();
              if (title.isEmpty() || title.length() > 100) {
                name.setError("请填写 1–100 个字符的题库名字");
                return;
              }
              if (mergeBanks(first, second, title)) dialog.dismiss();
            }));
    dialog.show();
  }

  boolean mergeBanks(JSONObject first, JSONObject second, String title) {
    JSONArray combined = new JSONArray();
    try {
      for (JSONObject source : Arrays.asList(first, second)) {
        JSONArray entries = source.getJSONArray("questions");
        for (int i = 0; i < entries.length(); i++) {
          JSONObject copy = new JSONObject(entries.getJSONObject(i).toString());
          copy.put("id", UUID.randomUUID().toString());
          combined.put(copy);
        }
      }
    } catch (JSONException e) {
      toast("合并失败：题库数据不完整");
      return false;
    }
    JSONObject merged = new JSONObject();
    put(merged, "id", UUID.randomUUID().toString());
    put(merged, "name", title);
    put(merged, "folder", first.optString("folder"));
    put(merged, "questions", combined);
    long now = System.currentTimeMillis();
    put(merged, "imported", now);
    put(merged, "visited", now);
    JSONArray previous = banks, updated = new JSONArray();
    for (int i = 0; i < previous.length(); i++) updated.put(previous.optJSONObject(i));
    updated.put(merged);
    banks = updated;
    if (!save()) {
      banks = previous;
      return false;
    }
    bank = merged;
    bankPage();
    toast("已合并 " + combined.length() + " 题");
    return true;
  }

  void deleteBank() {
    JSONObject target = bank;
    new AlertDialog.Builder(this)
        .setTitle("删除题库")
        .setMessage(
            "确定删除“"
                + target.optString("name")
                + "”？共 "
                + target.optJSONArray("questions").length()
                + " 题，其作答、练习进度和错题记录将一并删除，无法恢复。原始 Excel 文件不会删除。")
        .setNegativeButton("取消", null)
        .setPositiveButton(
            "删除",
            (d, w) -> {
              JSONArray remaining = new JSONArray();
              for (int i = 0; i < banks.length(); i++)
                if (banks.optJSONObject(i) != target) remaining.put(banks.optJSONObject(i));
              JSONArray previous = banks;
              banks = remaining;
              if (!save()) {
                banks = previous;
                return;
              }
              bank = null;
              questions.clear();
              examAnswers.clear();
              orders.clear();
              examFlow.reset();
              exam = false;
              review = false;
              home();
              toast("题库已删除");
            })
        .show();
  }

  void renameBank() {
    EditText input = new EditText(this);
    input.setSingleLine();
    input.setText(bank.optString("name"));
    input.setSelectAllOnFocus(true);
    AlertDialog dialog =
        new AlertDialog.Builder(this)
            .setTitle("编辑题库名字")
            .setView(input)
            .setPositiveButton("保存", null)
            .setNegativeButton("取消", null)
            .create();
    dialog.setOnShowListener(
        v ->
            dialog
                .getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(
                    w -> {
                      String name = input.getText().toString().trim();
                      if (name.isEmpty()) {
                        input.setError("题库名字不能为空");
                        return;
                      }
                      if (name.length() > 100) {
                        input.setError("名字最多 100 个字符");
                        return;
                      }
                      put(bank, "name", name);
                      save();
                      dialog.dismiss();
                      bankPage();
                    }));
    dialog.show();
  }

  void moveBank() {
    List<String> folders = folderNames();
    ArrayList<String> choices = new ArrayList<>();
    choices.add("未分组（主界面）");
    for (String folder : folders) choices.add("▤  " + folder);
    choices.add("＋ 新建文件夹并移入");
    String current = bank.optString("folder");
    int selected = current.isEmpty() ? 0 : folders.indexOf(current) + 1;
    new AlertDialog.Builder(this)
        .setTitle("移动至文件夹")
        .setSingleChoiceItems(
            choices.toArray(new String[0]),
            selected,
            (d, which) -> {
              d.dismiss();
              if (which == choices.size() - 1) {
                createFolder(bank);
                return;
              }
              put(bank, "folder", which == 0 ? "" : folders.get(which - 1));
              save();
              bankPage();
            })
        .setNegativeButton("取消", null)
        .show();
  }

  void cloudCard() {
    MaterialComponents.listItem(this,
        "云端题库", null, 0, palette.surfaceContainer, ON_SURFACE, true, true,
        () ->
            new AlertDialog.Builder(this)
                .setTitle("云端题库")
                .setMessage("此功能为预留，当前版本尚未接入云端服务。")
                .setPositiveButton("刷新（暂不可用）", (d, w) -> toast("云端题库尚未开放"))
                .show());
  }

  protected void onActivityResult(int r, int c, Intent data) {
    super.onActivityResult(r, c, data);
    if (r == ExplanationImport.REQUEST) {
      explanationImport.complete(c == RESULT_OK && data != null ? data.getData() : null);
      return;
    }
    if (r == BankExport.REQUEST) {
      bankExport.complete(c == RESULT_OK && data != null ? data.getData() : null);
      return;
    }
    if (r == 2) {
      if (getPackageManager().canRequestPackageInstalls()) installUpdate();
      return;
    }
    if (r == 3 && c == RESULT_OK && data != null) {
      importUpdate(data.getData());
      return;
    }
    if (r == 1 && c == RESULT_OK && data != null) requestImport(data.getData());
  }

  @Override
  protected void onNewIntent(Intent intent) {
    super.onNewIntent(intent);
    setIntent(intent);
    handleIncomingIntent(intent);
  }

  @Override
  protected void onSaveInstanceState(Bundle state) {
    bankExport.saveState(state);
    explanationImport.saveState(state);
    if (pendingImportUri != null) state.putString("pendingImportUri", pendingImportUri.toString());
    super.onSaveInstanceState(state);
  }

  static Uri incomingUri(Intent intent) {
    if (intent == null) return null;
    Uri uri = null;
    if (Intent.ACTION_VIEW.equals(intent.getAction())) uri = intent.getData();
    else if (Intent.ACTION_SEND.equals(intent.getAction())) {
      try {
        Object value = intent.getParcelableExtra(Intent.EXTRA_STREAM);
        if (value instanceof Uri) uri = (Uri) value;
      } catch (RuntimeException ignored) {
      }
      if (uri == null && intent.getClipData() != null && intent.getClipData().getItemCount() == 1)
        uri = intent.getClipData().getItemAt(0).getUri();
    }
    return uri != null && ("content".equals(uri.getScheme()) || "file".equals(uri.getScheme()))
        ? uri
        : null;
  }

  boolean handleIncomingIntent(Intent intent) {
    if (intent == null
        || (!Intent.ACTION_VIEW.equals(intent.getAction())
            && !Intent.ACTION_SEND.equals(intent.getAction()))) return false;
    Uri uri = incomingUri(intent);
    setIntent(new Intent(this, MainActivity.class));
    if (uri == null) toast("未收到可读取的文件，请在其他应用中选择一个 Excel 文件并打开或分享给 PickQ");
    else requestImport(uri);
    return true;
  }

  void requestImport(Uri uri) {
    if (uri == null) {
      toast("未收到题库文件");
      return;
    }
    if (screen.equals("practice") && exam && !review) {
      new AlertDialog.Builder(this)
          .setTitle("正在考试")
          .setMessage("退出当前未交卷考试并预览导入的文件？")
          .setPositiveButton(
              "退出并预览",
              (d, w) -> {
                exam = false;
                home();
                startImport(uri);
              })
          .setNegativeButton("继续考试", null)
          .show();
    } else startImport(uri);
  }

  void startImport(Uri uri) {
    long generation = ++importGeneration;
    pendingImportUri = uri;
    if (importProgress != null) importProgress.dismiss();
    ProgressDialog progress = new ProgressDialog(this);
    importProgress = progress;
    progress.setMessage("正在检查题目格式和重复题…");
    progress.setCancelable(true);
    progress.setOnCancelListener(
        d -> {
          if (generation == importGeneration) {
            importGeneration++;
            pendingImportUri = null;
          }
        });
    progress.show();
    new Thread(
            () -> {
              try {
                List<Map<String, String>> rows =
                    ExcelImporter.readForPreview(getContentResolver().openInputStream(uri));
                ImportReview.Report report = ImportReview.analyze(rows);
                String filename = "新题库";
                try (android.database.Cursor cursor =
                    getContentResolver().query(uri, null, null, null, null)) {
                  if (cursor != null && cursor.moveToFirst()) {
                    int column =
                        cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME);
                    if (column >= 0 && !cursor.isNull(column))
                      filename = cursor.getString(column).replaceFirst("(?i)\\.xlsx?$", "");
                  }
                } catch (RuntimeException ignored) {
                }
                String name = filename;
                runOnUiThread(
                    () -> {
                      if (generation != importGeneration || isFinishing() || isDestroyed()) return;
                      progress.dismiss();
                      importProgress = null;
                      showImportPreview(report, name);
                    });
              } catch (Exception error) {
                runOnUiThread(
                    () -> {
                      if (generation != importGeneration || isFinishing() || isDestroyed()) return;
                      progress.dismiss();
                      importProgress = null;
                      pendingImportUri = null;
                      toast("无法读取题库：" + error.getMessage());
                    });
              }
            },
            "pickq-import")
        .start();
  }

  void showImportPreview(ImportReview.Report report, String name) {
    previewReport = report;
    screen = "import";
    shell("导入预览");
    addBack("取消导入", this::cancelImport);
    root.removeViewAt(1);
    LinearLayout content = new LinearLayout(this);
    content.setOrientation(LinearLayout.VERTICAL);
    root.addView(content, 1, new LinearLayout.LayoutParams(-1, 0, 1));
    importName = new EditText(this);
    importName.setSingleLine();
    importName.setHint("题库名字");
    importName.setText(name);
    content.addView(importName);
    content.addView(
        label(
            "共 "
                + report.entries.size()
                + " 道 · 格式错误 "
                + report.errors
                + " · 重复 "
                + report.duplicates
                + " · 提示 "
                + report.warnings,
            14));
    TextView rules = label("点击题目可修改或排除；未修正的格式错误题不会导入。缺少标准答案的题将以人工判分方式导入。", 12);
    rules.setTextColor(ON_SURFACE_VARIANT);
    content.addView(rules);
    skipImportDuplicates = new CheckBox(this);
    skipImportDuplicates.setText("跳过当前文档内的完全重复题");
    skipImportDuplicates.setChecked(true);
    content.addView(skipImportDuplicates);
    onlyImportIssues = new CheckBox(this);
    onlyImportIssues.setText("只看错误、重复和需核对的题");
    content.addView(onlyImportIssues);
    importList = new ListView(this);
    importList.setDividerHeight(dp(1));
    content.addView(importList, new LinearLayout.LayoutParams(-1, 0, 1));
    LinearLayout footer = new LinearLayout(this);
    footer.setPadding(0, dp(8), 0, 0);
    root.addView(footer);
    footer.addView(button("取消", () -> cancelImport()));
    importConfirm = button("确认导入", () -> confirmImport());
    stylePrimary(importConfirm);
    footer.addView(importConfirm, new LinearLayout.LayoutParams(0, -2, 1));
    skipImportDuplicates.setOnCheckedChangeListener((v, checked) -> refreshImportPreview());
    onlyImportIssues.setOnCheckedChangeListener((v, checked) -> refreshImportPreview());
    refreshImportPreview();
  }

  void refreshImportPreview() {
    if (previewReport == null) return;
    List<ImportReview.Entry> visible = new ArrayList<>();
    for (ImportReview.Entry entry : previewReport.entries)
      if (!onlyImportIssues.isChecked()
          || "0".equals(entry.row.get("__include"))
          || !entry.valid()
          || !entry.duplicate.isEmpty()
          || !entry.warnings.isEmpty()) visible.add(entry);
    importList.setAdapter(
        new BaseAdapter() {
          public int getCount() {
            return visible.size();
          }

          public Object getItem(int i) {
            return visible.get(i);
          }

          public long getItemId(int i) {
            return i;
          }

          public View getView(int i, View recycled, ViewGroup parent) {
            TextView view = recycled instanceof TextView ? (TextView) recycled : label("", 14);
            ImportReview.Entry entry = visible.get(i);
            view.setMaxLines(4);
            view.setEllipsize(android.text.TextUtils.TruncateAt.END);
            String issue =
                !entry.errors.isEmpty()
                    ? entry.errors.get(0)
                    : !entry.duplicate.isEmpty()
                        ? entry.duplicate
                        : !entry.warnings.isEmpty() ? entry.warnings.get(0) : entry.row.get("题型");
            view.setText(
                ("0".equals(entry.row.get("__include")) ? "已排除 · " : "") + entry.status()
                    + " · "
                    + entry.location()
                    + "\n"
                    + (entry.row.getOrDefault("题干", "").isEmpty() ? "（缺少题干）" : entry.row.get("题干"))
                    + "\n"
                    + issue);
            view.setTextColor(
                !entry.valid() ? 0xffcb3344 : !entry.duplicate.isEmpty() ? 0xff9b6819 : ON_SURFACE);
            return view;
          }
        });
    importList.setOnItemClickListener(
        (parent, view, index, id) -> showImportEntry(visible.get(index)));
    int count = previewReport.selected(skipImportDuplicates.isChecked()).size();
    importConfirm.setText("确认导入 " + count + " 题");
    importConfirm.setEnabled(count > 0);
  }

  void showImportEntry(ImportReview.Entry entry) {
    StringBuilder detail =
        new StringBuilder(entry.location()).append("\n").append(entry.status()).append("\n");
    for (String issue : entry.errors) detail.append("错误：").append(issue).append("\n");
    if (!entry.duplicate.isEmpty()) detail.append(entry.duplicate).append("\n");
    for (String note : entry.warnings) detail.append("提示：").append(note).append("\n");
    detail
        .append("\n")
        .append(entry.row.get("题型"))
        .append("\n")
        .append(entry.row.getOrDefault("题干", ""));
    for (char c = 'A'; c <= 'H'; c++)
      if (!entry.row.getOrDefault("选项" + c, "").isEmpty())
        detail.append("\n").append(c).append(". ").append(entry.row.get("选项" + c));
    detail.append("\n\n标准答案：").append(entry.row.getOrDefault("正确答案", "（未提供）"));
    if (!entry.row.getOrDefault("解析", "").isEmpty())
      detail.append("\n解析：").append(entry.row.get("解析"));
    ScrollView scroll = new ScrollView(this);
    scroll.addView(label(detail.toString(), 16));
    new AlertDialog.Builder(this)
        .setTitle("题目检查详情")
        .setNeutralButton("修改", (d, w) -> editImportEntry(entry))
        .setNegativeButton(
            "0".equals(entry.row.get("__include")) ? "恢复导入" : "排除此题",
            (d, w) -> {
              entry.row.put("__include", "0".equals(entry.row.get("__include")) ? "1" : "0");
              refreshImportPreview();
            })
        .setView(scroll)
        .setPositiveButton("关闭", null)
        .show();
  }

  void editImportEntry(ImportReview.Entry entry) {
    LinearLayout fields = new LinearLayout(this);
    fields.setOrientation(LinearLayout.VERTICAL);
    Map<String, EditText> inputs = new LinkedHashMap<>();
    for (String key : Arrays.asList("题型", "题干", "选项A", "选项B", "选项C", "选项D", "选项E", "选项F", "选项G", "选项H", "正确答案", "解析", "章节", "难度")) {
      fields.addView(label(key, 14));
      EditText input = new EditText(this);
      input.setTag(key);
      input.setText(entry.row.getOrDefault(key, ""));
      fields.addView(input);
      inputs.put(key, input);
    }
    ScrollView scroll = new ScrollView(this);
    scroll.addView(fields);
    new AlertDialog.Builder(this).setTitle("修改导入题目").setView(scroll)
      .setNegativeButton("取消", null).setPositiveButton("保存并重新检查", (d, w) -> {
        for (Map.Entry<String, EditText> field : inputs.entrySet()) entry.row.put(field.getKey(), field.getValue().getText().toString());
        entry.row.remove("__error");
        entry.row.remove("__typeMissing");
        List<Map<String, String>> rows = new ArrayList<>();
        for (ImportReview.Entry item : previewReport.entries) rows.add(item.row);
        boolean skip = skipImportDuplicates.isChecked(), issues = onlyImportIssues.isChecked();
        showImportPreview(ImportReview.analyze(rows), importName.getText().toString());
        skipImportDuplicates.setChecked(skip);
        onlyImportIssues.setChecked(issues);
      }).show();
  }

  JSONObject importedQuestion(Map<String, String> row) {
    JSONObject q = new JSONObject(), options = new JSONObject();
    put(q, "id", UUID.randomUUID().toString());
    put(q, "title", row.getOrDefault("题干", ""));
    put(q, "type", row.getOrDefault("题型", "单选题"));
    for (char c = 'A'; c <= 'H'; c++)
      if (!row.getOrDefault("选项" + c, "").isEmpty()) put(options, "" + c, row.get("选项" + c));
    put(q, "options", options);
    put(q, "answer", row.getOrDefault("正确答案", ""));
    put(q, "explanation", row.getOrDefault("解析", ""));
    put(q, "chapter", row.getOrDefault("章节", ""));
    put(q, "difficulty", row.getOrDefault("难度", ""));
    return q;
  }

  void confirmImport() {
    if (previewReport == null) return;
    String name = importName.getText().toString().trim();
    if (name.isEmpty() || name.length() > 100) {
      importName.setError("请填写 1–100 个字符的题库名字");
      return;
    }
    List<ImportReview.Entry> selected = previewReport.selected(skipImportDuplicates.isChecked());
    if (selected.isEmpty()) {
      toast("没有可导入的题目");
      return;
    }
    JSONArray questions = new JSONArray();
    for (ImportReview.Entry entry : selected) questions.put(importedQuestion(entry.row));
    JSONObject library = new JSONObject();
    put(library, "id", UUID.randomUUID().toString());
    put(library, "name", name);
    put(library, "questions", questions);
    put(library, "imported", System.currentTimeMillis());
    put(library, "visited", System.currentTimeMillis());
    JSONArray previous = banks, updated = new JSONArray();
    for (int i = 0; i < banks.length(); i++) updated.put(banks.optJSONObject(i));
    updated.put(library);
    banks = updated;
    if (!save()) {
      banks = previous;
      return;
    }
    importGeneration++;
    pendingImportUri = null;
    previewReport = null;
    bank = null;
    exam = false;
    review = false;
    this.questions.clear();
    pendingAnswers.clear();
    orders.clear();
    examAnswers.clear();
    examFlow.reset();
    setIntent(new Intent(this, MainActivity.class));
    home();
    toast("已导入 " + questions.length() + " 题");
  }

  void cancelImport() {
    importGeneration++;
    pendingImportUri = null;
    previewReport = null;
    setIntent(new Intent(this, MainActivity.class));
    home();
  }

  void bankPage() {
    screen = "bank";
    shell(bank.optString("name"));
    addBack("返回主界面", this::home);
    addSettings("题库设置", this::bankSettings);
    MaterialComponents.section(this, "练习", null);
    bankAction("顺序练习", true, false, () -> startPractice(false));
    bankAction("随机练习", false, true, () -> startPractice(true));
    MaterialComponents.section(this, "考试", null);
    bankAction("模拟考试", true, false, examFlow::setup);
    bankAction("考试记录", false, true, examFlow::showHistory);
    MaterialComponents.section(this, "题目管理", null);
    bankAction("错题集", true, false, this::wrongPage);
    bankAction("斩题库", false, true, cutQuestions::show);
  }

  private void bankAction(String title, boolean first, boolean last, Runnable action) {
    MaterialComponents.listItem(this, title, null, 0, palette.surfaceLow, ON_SURFACE, first, last, action);
  }

  boolean randomPractice;
  boolean mistakePractice;
  String practicePositionKey;

  void loadPracticeQuestions() {
    questions.clear();
    JSONArray qs = bank.optJSONArray("questions");
    for (int i = 0; i < qs.length(); i++) questions.add(qs.optJSONObject(i));
  }

  void startPractice(boolean random) {
    mistakePractice = false;
    randomPractice = random;
    loadPracticeQuestions();
    exam = false;
    review = false;
    orders.clear();
    String bankId = bank.optString("id");
    practicePositionKey = (random ? "randomPosition:" : "position:") + bankId;
    if (random) {
      String seedKey = "randomSeed:" + bankId;
      if (!prefs.contains(seedKey)) prefs.edit().putLong(seedKey, new Random().nextLong()).apply();
      Collections.shuffle(questions, new Random(prefs.getLong(seedKey, 0)));
    }
    questions.removeIf(CutQuestions::contains);
    if (questions.isEmpty()) {
      toast("暂无可练习的题目，可去斩题库恢复");
      return;
    }
    int position = prefs.getInt(practicePositionKey, random ? 0 : bank.optInt("position"));
    String currentId = prefs.getString(practicePositionKey + ":question", "");
    for (int i = 0; i < questions.size(); i++) {
      if (id(questions.get(i)).equals(currentId)) {
        position = i;
        break;
      }
    }
    index = Math.max(0, Math.min(position, questions.size() - 1));
    pendingAnswers.clear();
    practice();
  }

  void reshufflePractice() {
    List<JSONObject> previous = new ArrayList<>(questions);
    Random random = new Random();
    long seed;
    do {
      seed = random.nextLong();
      loadPracticeQuestions();
      Collections.shuffle(questions, new Random(seed));
      questions.removeIf(CutQuestions::contains);
    } while (questions.size() > 1 && questions.equals(previous));
    for (JSONObject q : questions) {
      q.remove("randomResponse");
      q.remove("randomRight");
    }
    pendingAnswers.clear();
    save();
    index = 0;
    prefs.edit()
        .putLong("randomSeed:" + bank.optString("id"), seed)
        .putInt(practicePositionKey, index)
        .putString(practicePositionKey + ":question", id(questions.get(index)))
        .apply();
    practice();
  }

  void restartSequentialPractice() {
    List<Object> responses = new ArrayList<>();
    List<Object> outcomes = new ArrayList<>();
    Object oldPosition = bank.opt("position");
    for (JSONObject q : questions) {
      responses.add(q.remove("response"));
      outcomes.add(q.remove("right"));
    }
    put(bank, "position", 0);
    if (!save()) {
      put(bank, "position", oldPosition);
      for (int i = 0; i < questions.size(); i++) {
        put(questions.get(i), "response", responses.get(i));
        put(questions.get(i), "right", outcomes.get(i));
      }
      return;
    }
    prefs.edit().putInt(practicePositionKey, 0).remove(practicePositionKey + ":question").apply();
    startPractice(false);
  }

  void startMistakePractice(List<JSONObject> mistakes) {
    List<JSONObject> available = new ArrayList<>(mistakes);
    available.removeIf(CutQuestions::contains);
    if (available.isEmpty()) {
      toast("暂无可练习的错题");
      return;
    }
    questions.clear();
    questions.addAll(available);
    exam = false;
    review = false;
    randomPractice = false;
    mistakePractice = true;
    practicePositionKey = null;
    pendingAnswers.clear();
    orders.clear();
    index = 0;
    for (int i = 0; i < questions.size(); i++) {
      if (answer(questions.get(i)).isEmpty()) {
        index = i;
        break;
      }
    }
    practice();
  }

  void restartMistakePractice() {
    List<Object> answers = new ArrayList<>(), results = new ArrayList<>();
    for (JSONObject question : questions) {
      answers.add(question.remove(responseKey()));
      results.add(question.remove(rightKey()));
    }
    if (!save()) {
      for (int i = 0; i < questions.size(); i++) {
        put(questions.get(i), responseKey(), answers.get(i));
        put(questions.get(i), rightKey(), results.get(i));
      }
      return;
    }
    startMistakePractice(questions);
  }

  void wrongPage() {
    screen = "wrong";
    shell("错题集");
    addBack("返回题库", this::bankPage);
    List<JSONObject> mistakes = new ArrayList<>();
    JSONArray qs = bank.optJSONArray("questions");
    for (int i = 0; i < qs.length(); i++) {
      JSONObject q = qs.optJSONObject(i);
      if (q.optInt("wrong") > 0) mistakes.add(q);
    }
    mistakes.sort(Comparator.comparingInt((JSONObject q) -> q.optInt("wrong")).reversed());
    if (mistakes.stream().anyMatch(q -> !CutQuestions.contains(q)))
      bar.addView(button("练习错题", () -> startMistakePractice(mistakes)));
    if (mistakes.isEmpty()) body.addView(label("暂无错题", 15));
    for (JSONObject q : mistakes) {
      LinearLayout row = new LinearLayout(this);
      row.setGravity(Gravity.CENTER_VERTICAL);
      row.setMinimumHeight(dp(48));
      row.setBackground(new android.graphics.drawable.RippleDrawable(
          android.content.res.ColorStateList.valueOf(palette.ripple), bg(Color.WHITE), null));
      TextView title = label(q.optString("title"), 15);
      title.setSingleLine(true);
      title.setEllipsize(android.text.TextUtils.TruncateAt.END);
      row.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
      TextView count = label("错 " + q.optInt("wrong") + " 次", 13);
      count.setSingleLine(true);
      count.setTextColor(0xffa61d2d);
      row.addView(count);
      row.setFocusable(true);
      row.setOnClickListener(v -> showMistake(q));
      LinearLayout.LayoutParams layout = new LinearLayout.LayoutParams(-1, -2);
      layout.bottomMargin = dp(6);
      body.addView(row, layout);
    }
  }

  void showMistake(JSONObject q) {
    showMistake(q, "错题详情");
  }

  void showMistake(JSONObject q, String title) {
    LinearLayout box = settingsContent();
    box.addView(label(q.optString("title"), 17));
    JSONObject options = q.optJSONObject("options");
    if (options != null) {
      for (char letter = 'A'; letter <= 'H'; letter++) {
        String option = options.optString(String.valueOf(letter));
        if (!option.isEmpty()) {
          TextView row = label(letter + "  " + option, 15);
          row.setBackground(bg(palette.surfaceLow));
          LinearLayout.LayoutParams layout = new LinearLayout.LayoutParams(-1, -2);
          layout.bottomMargin = dp(6);
          box.addView(row, layout);
        }
      }
    }
    String reference = q.optString("answer");
    TextView answer = label("参考答案：" + (reference.isEmpty() ? "未提供" : reference), 16);
    answer.setTextColor(0xff14683c);
    box.addView(answer);
    settingsDialog(title, box, "关闭", null).show();
  }

  boolean choice(JSONObject q) {
    return q.optString("type").contains("选") || q.optString("type").equals("判断题");
  }

  boolean manual(JSONObject q) {
    return Arrays.asList("简答题", "计算题", "论述题").contains(q.optString("type"))
        || q.optString("answer").isEmpty();
  }

  String norm(String s) {
    return s.trim().replaceAll("\\s+", "").toUpperCase(Locale.ROOT);
  }

  boolean correct(JSONObject q, String a) {
    if (q.optString("type").equals("填空题"))
      return a.replaceAll("\\s+", "").equals(q.optString("answer").replaceAll("\\s+", ""));
    if (q.optString("type").contains("多选") || q.optString("type").contains("不定项")) {
      char[] x = norm(a).toCharArray(), y = norm(q.optString("answer")).toCharArray();
      Arrays.sort(x);
      Arrays.sort(y);
      return Arrays.equals(x, y);
    }
    return norm(a).equals(norm(q.optString("answer")));
  }

  void practice() {
    boolean reuse =
        screen.equals("practice")
            && practiceViewport != null
            && practiceExam == exam
            && practiceReview == review
            && practiceBank == bank;
    screen = "practice";
    if (!reuse) {
      shell("");
      addBack(mistakePractice && !exam ? "返回错题集" : "返回题库", this::onBackPressed);
      if (!exam) bar.addView(cutQuestions.toolbarAction(this::cutCurrentQuestion));
      addSettings("练习设置", this::practiceMenu);
      root.removeViewAt(1);
      practiceExam = exam;
      practiceReview = review;
      practiceBank = bank;
      practiceViewport =
          new FrameLayout(this) {
            @Override
            protected void onSizeChanged(int w, int h, int oldw, int oldh) {
              super.onSizeChanged(w, h, oldw, oldh);
              post(
                  () -> {
                    if (practiceViewport == this && !turning && !dragging) positionPages(0);
                  });
            }
          };
      practiceViewport.setClipChildren(true);
      root.addView(practiceViewport, 1, new LinearLayout.LayoutParams(-1, 0, 1));
      View divider = new View(this);
      divider.setBackgroundColor(palette.outlineVariant);
      root.addView(divider, new LinearLayout.LayoutParams(-1, dp(2)));
      resultBar = new PracticeFooter();
      resultBar.setGravity(Gravity.CENTER_VERTICAL);
      resultBar.setBackground(surface(this, palette.surfaceContainer, 28));
      resultBar.setPadding(dp(8), dp(10), dp(8), dp(10));
      resultBar.setMinimumHeight(dp(56));
      resultStats = new LinearLayout(this);
      resultStats.setGravity(Gravity.CENTER);
      resultBar.addView(resultStats, new LinearLayout.LayoutParams(0, -2, 1));
      root.addView(resultBar);
      updateProgress();
      if (exam && !review) {
        Button finish = button("交卷", () ->
            new AlertDialog.Builder(this)
                .setMessage("确认交卷？未答题按零分计。")
                .setPositiveButton("交卷", (d, w) -> examFlow.finish())
                .setNegativeButton("继续答题", null)
                .show());
        stylePrimary(finish);
        resultBar.addView(finish);
      }
    }
    pageRevision++;
    for (PracticePage page : practicePages.values()) {
      page.view.animate().withEndAction(null).cancel();
    }
    practicePages.clear();
    practiceViewport.removeAllViews();
    turning = false;
    dragging = false;
    showPracticePage();
    updateProgress();
  }

  final class PracticePage {
    final SwipeScroll view;

    PracticePage(SwipeScroll scroll) {
      view = scroll;
    }
  }

  PracticePage buildPracticePage(int pageIndex) {
    JSONObject q = questions.get(pageIndex);
    String previousDraft = draft;
    draft = pendingAnswers.getOrDefault(id(q), answer(q));
    SwipeScroll scroll = new SwipeScroll();
    scroll.setFillViewport(true);
    scroll.setVerticalScrollBarEnabled(false);
    scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
    LinearLayout body = new LinearLayout(this);
    body.setOrientation(LinearLayout.VERTICAL);
    scroll.addView(body);
    FrameLayout stage = new FrameLayout(this);
    LinearLayout front = new LinearLayout(this);
    front.setOrientation(LinearLayout.VERTICAL);
    front.setBackground(surface(this, SURFACE_LOWEST, 28));
    front.setPadding(dp(8), dp(8), dp(8), dp(8));
    TextView typeBadge = label(q.optString("type"), 13);
    typeBadge.setTextColor(palette.primary);
    typeBadge.setBackground(bg(palette.primaryContainer));
    typeBadge.setPadding(dp(8), dp(4), dp(8), dp(4));
    front.addView(typeBadge, new LinearLayout.LayoutParams(-2, -2));
    TextView questionTitle = label((pageIndex + 1) + ". " + q.optString("title"), 17);
    questionTitle.setPadding(dp(4), dp(6), dp(4), dp(6));
    front.addView(questionTitle);
    stage.addView(front, new FrameLayout.LayoutParams(-1, -2));
    body.addView(stage);
    LinearLayout actions = new LinearLayout(this);
    actions.setGravity(Gravity.CENTER_VERTICAL);
    body.addView(actions, new LinearLayout.LayoutParams(-1, -2));
    CheckBox selectAll = new CheckBox(this);
    String type = q.optString("type");
    boolean longAnswer = PracticeAnswerViews.longAnswer(type);
    boolean textComparison = longAnswer || type.equals("填空题");
    boolean showAnswers = (!exam && !answer(q).isEmpty()) || review;
    if (choice(q)) {
      JSONObject opts = q.optJSONObject("options");
      List<String> keys = orders.get(id(q));
      if (keys == null) {
        keys = new ArrayList<>();
        for (char a = 'A'; a <= 'H'; a++) if (opts.has("" + a)) keys.add("" + a);
        if (shuffleOptions(q)) Collections.shuffle(keys);
        orders.put(id(q), keys);
      }
      for (String k : keys) {
        Button b =
            button(
                k + "  " + opts.optString(k),
                () -> {
                  if (review || (!exam && !answer(q).isEmpty())) return;
                  if (multiple(q)) {
                    draft = draft.contains(k) ? draft.replace(k, "") : draft + k;
                  } else draft = k;
                  pendingAnswers.put(id(q), draft);
                  selectAll.setChecked(draft.length() == opts.length());
                  if (exam) {
                    examAnswers.put(id(q), draft);
                    updateProgress();
                  }
                  if (!multiple(q) && !exam) {
                    refreshOptions(front, q);
                    submit(q);
                  } else {
                    refreshOptions(front, q);
                    updateProgress();
                  }
                });
        b.setTag(k);
        b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams optionLayout = new LinearLayout.LayoutParams(-1, -2);
        optionLayout.topMargin = dp(8);
        front.addView(new OptionRow(b), optionLayout);
      }
      refreshOptions(front, q);
      if (multiple(q) && !review) {
        selectAll.setText("全选");
        selectAll.setChecked(draft.length() == opts.length());
        selectAll.setEnabled(exam || answer(q).isEmpty());
        actions.addView(selectAll);
        selectAll.setOnClickListener(v -> {
          StringBuilder all = new StringBuilder();
          for (char k = 'A'; k <= 'H'; k++) if (opts.has("" + k)) all.append(k);
          draft = selectAll.isChecked() ? all.toString() : "";
          pendingAnswers.put(id(q), draft);
          if (exam) examAnswers.put(id(q), draft);
          refreshOptions(front, q);
          updateProgress();
        });
      }
    } else if (!textComparison || !showAnswers) {
      EditText e = new EditText(this);
      if (longAnswer) PracticeAnswerViews.styleLongAnswerInput(this, e);
      else e.setHint(type.equals("填空题") ? "多个空用 | 分隔" : "输入答案；排序题填写原选项字母顺序");
      e.setText(draft);
      e.setEnabled(!review);
      if (type.equals("排序题")) {
        JSONObject opts = q.optJSONObject("options");
        for (char a = 'A'; a <= 'H'; a++)
          if (opts.has("" + a)) front.addView(label(a + "  " + opts.optString("" + a), 16));
      }
      e.addTextChangedListener(
          new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int c, int f) {}

            public void onTextChanged(CharSequence s, int a, int before, int count) {
              draft = s.toString();
              pendingAnswers.put(id(q), draft);
              if (exam) {
                examAnswers.put(id(q), draft);
                updateProgress();
              }
            }

            public void afterTextChanged(android.text.Editable s) {}
          });
      if (longAnswer) body.addView(e, body.indexOfChild(actions), PracticeAnswerViews.cardLayout(this));
      else front.addView(e);
    }
    if (!review && !(textComparison && showAnswers) && (!choice(q) || (!exam && multiple(q)))) {
      Button submit = button(exam ? "保存答案" : "提交答案", () -> submit(q));
      submit.setSingleLine(false);
      stylePrimary(submit);
      submit.setStateListAnimator(null);
      submit.setPadding(dp(12), dp(8), dp(12), dp(8));
      submit.setMinWidth(dp(108));
      submit.setMinimumWidth(dp(108));
      actions.setGravity(Gravity.CENTER);
      actions.setPadding(0, dp(8), 0, dp(8));
      if (multiple(q)) selectAll.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
      actions.addView(submit, new LinearLayout.LayoutParams(-2, -2));
      if (multiple(q)) actions.addView(new Space(this), new LinearLayout.LayoutParams(0, 1, 1));
    }
    if (showAnswers) {
      String reference = displayedChoice(q, q.optString("answer"));
      if (textComparison) {
        PracticeAnswerViews.addComparison(this, body, answer(q), reference);
      } else if (review) {
        body.addView(label("参考答案：" + reference, 16));
      } else {
        TextView referenceLine = label("参考答案：" + (reference.isEmpty() ? "未提供" : reference), 16);
        referenceLine.setTextColor(0xff14683c);
        referenceLine.setPadding(dp(12), dp(8), dp(12), dp(3));
        body.addView(referenceLine);
        TextView selectedLine = label("选择答案：" + displayedChoice(q, answer(q)), 16);
        selectedLine.setTextColor(0xffa61d2d);
        selectedLine.setPadding(dp(12), dp(3), dp(12), dp(8));
        body.addView(selectedLine);
      }
      PracticeAnswerViews.addExplanation(this, body, q.optString("explanation"));
    }

    draft = previousDraft;
    return new PracticePage(scroll);
  }

  void ensurePage(int pageIndex) {
    if (pageIndex < 0 || pageIndex >= questions.size() || practicePages.containsKey(pageIndex))
      return;
    PracticePage page = buildPracticePage(pageIndex);
    practicePages.put(pageIndex, page);
    practiceViewport.addView(page.view, new FrameLayout.LayoutParams(-1, -1));
    page.view.setTranslationX((pageIndex - index) * practiceViewport.getWidth());
    page.view.setImportantForAccessibility(
        pageIndex == index
            ? View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
            : View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
  }

  void showPracticePage() {
    draft = pendingAnswers.getOrDefault(id(questions.get(index)), answer(questions.get(index)));
    ensurePage(index);
    FrameLayout owner = practiceViewport;
    owner.post(
        () -> {
          if (practiceViewport != owner || !screen.equals("practice") || turning || dragging)
            return;
          // Prepare adjacent layouts outside the drag/settling frames; retain at most three.
          Iterator<Map.Entry<Integer, PracticePage>> iterator = practicePages.entrySet().iterator();
          while (iterator.hasNext()) {
            Map.Entry<Integer, PracticePage> entry = iterator.next();
            if (Math.abs(entry.getKey() - index) > 1) {
              owner.removeView(entry.getValue().view);
              iterator.remove();
            }
          }
          ensurePage(index - 1);
          ensurePage(index + 1);
          positionPages(0);
        });
  }

  void positionPages(float dx) {
    if (practiceViewport == null) return;
    int width = practiceViewport.getWidth();
    for (Map.Entry<Integer, PracticePage> entry : practicePages.entrySet()) {
      View view = entry.getValue().view;
      view.setTranslationX((entry.getKey() - index) * width + dx);
      view.setScaleX(1f);
      view.setVisibility(View.VISIBLE);
      view.setImportantForAccessibility(
          entry.getKey() == index
              ? View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
              : View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
    }
  }

  void dragPages(float dx) {
    if (practiceViewport == null) return;
    boolean edge = (dx > 0 && index == 0) || (dx < 0 && index == questions.size() - 1);
    if (!edge) {
      positionPages(dx);
      return;
    }
    for (Map.Entry<Integer, PracticePage> entry : practicePages.entrySet()) {
      View view = entry.getValue().view;
      if (entry.getKey() != index) {
        view.setVisibility(View.INVISIBLE);
        continue;
      }
      view.setTranslationX(0);
      view.setPivotX(dx > 0 ? 0 : view.getWidth());
      view.setScaleX(SwipePhysics.edgeScale(dx, Math.max(1, view.getWidth())));
    }
  }

  void rememberCurrentDraft() {
    String questionId = id(questions.get(index));
    pendingAnswers.put(questionId, draft);
    if (exam && !review) examAnswers.put(questionId, draft);
  }

  void jumpToQuestion(int position) {
    if (!screen.equals("practice") || position < 0 || position >= questions.size()
        || position == index) return;
    rememberCurrentDraft();
    index = position;
    savePracticePosition();
    practice();
  }

  void savePracticePosition() {
    if (exam || practicePositionKey == null) return;
    if (!randomPractice) put(bank, "position", index);
    prefs.edit().putInt(practicePositionKey, index)
        .putString(practicePositionKey + ":question", id(questions.get(index))).apply();
  }

  void cutCurrentQuestion() {
    if (exam || turning || dragging || !screen.equals("practice") || questions.isEmpty()) return;
    JSONObject question = questions.get(index);
    if (!cutQuestions.setCut(question, true)) return;
    pendingAnswers.remove(id(question));
    questions.remove(index);
    if (questions.isEmpty()) {
      if (mistakePractice) wrongPage();
      else {
        prefs.edit().putInt(practicePositionKey, 0).remove(practicePositionKey + ":question").apply();
        bankPage();
      }
    } else {
      index = Math.min(index, questions.size() - 1);
      savePracticePosition();
      practice();
    }
    toast("已加入斩题库");
  }

  void settlePages(int delta) {
    if (turning || practiceViewport == null) return;
    if (index + delta < 0 || index + delta >= questions.size()) delta = 0;
    rememberCurrentDraft();
    final int direction = delta;
    ensurePage(index + direction);
    final int from = index;
    final int revision = pageRevision;
    final FrameLayout owner = practiceViewport;
    final int width = owner.getWidth();
    turning = true;
    dragging = false;
    PracticePage current = practicePages.get(index);
    float distance = Math.abs(direction * width + current.view.getTranslationX());
    long duration = SwipePhysics.duration(distance, width);
    for (Map.Entry<Integer, PracticePage> entry : practicePages.entrySet()) {
      View view = entry.getValue().view;
      view.animate()
          .translationX((entry.getKey() - index - direction) * width)
          .scaleX(1f)
          .setDuration(duration)
          .setInterpolator(new android.view.animation.PathInterpolator(0.22f, 0f, 0.12f, 1f))
          .withLayer();
    }
    current
        .view
        .animate()
        .withEndAction(
            () -> {
              if (practiceViewport != owner
                  || revision != pageRevision
                  || !screen.equals("practice")) return;
              turning = false;
              index = from + direction;
              if (direction != 0) savePracticePosition();
              showPracticePage();
            });
  }

  boolean multiple(JSONObject q) {
    return q.optString("type").contains("多选") || q.optString("type").contains("不定项");
  }

  void submit(JSONObject q) {
    if (draft.trim().isEmpty()) {
      toast("请先作答");
      return;
    }
    if (exam) {
      examAnswers.put(id(q), draft);
      updateProgress();
    } else if (!answer(q).isEmpty()) return;
    else if (PracticeAnswerViews.longAnswer(q.optString("type"))) record(q, null);
    else if (manual(q)) {
      LinearLayout content = settingsContent();
      content.addView(label(q.optString("answer"), 16));
      PracticeAnswerViews.addExplanation(this, content, q.optString("explanation"));
      ScrollView scroll = new ScrollView(this);
      scroll.addView(content);
      new AlertDialog.Builder(this)
          .setTitle("参考答案")
          .setView(scroll)
          .setPositiveButton("我答对了", (d, w) -> record(q, true))
          .setNegativeButton("我答错了", (d, w) -> record(q, false))
          .show();
    } else record(q, correct(q, draft));
  }

  void updateProgress() {
    if (resultStats == null || !screen.equals("practice")) return;
    resultStats.removeAllViews();
    int done = 0, right = 0, graded = 0;
    for (JSONObject x : questions) {
      if (answer(x).isEmpty()) continue;
      done++;
      if (exam ? review : x.has(rightKey())) {
        graded++;
        if (x.optBoolean(exam ? "examRight" : rightKey())) right++;
      }
    }
    boolean hidden = exam && !review;
    TextView yes = label("  " + (hidden ? "—" : right), 14);
    yes.setPadding(dp(2), 0, dp(4), 0);
    yes.setCompoundDrawablesWithIntrinsicBounds(new ResultIcon(true), null, null, null);
    yes.setTextColor(0xff16834a);
    yes.setContentDescription(hidden ? "交卷后显示答对数量" : "答对 " + right + " 题");
    TextView no = label("  " + (hidden ? "—" : (graded - right)), 14);
    no.setPadding(dp(2), 0, dp(4), 0);
    no.setCompoundDrawablesWithIntrinsicBounds(new ResultIcon(false), null, null, null);
    no.setTextColor(0xffd33443);
    no.setContentDescription(hidden ? "交卷后显示答错数量" : "答错 " + (graded - right) + " 题");
    resultStats.addView(yes);
    resultStats.addView(no);
    progressLabel = label("已做 " + done + "/" + questions.size(), 14);
    progressLabel.setGravity(Gravity.CENTER);
    progressLabel.setPadding(dp(8), 0, dp(8), 0);
    progressLabel.setMinHeight(dp(48));
    progressLabel.setContentDescription(progressLabel.getText() + "，打开题号总览");
    progressLabel.setOnClickListener(v -> showQuestionOverview());
    resultStats.addView(progressLabel);
  }

  final class PracticeFooter extends LinearLayout {
    float downX, downY;
    boolean tracking;
    OverviewPanel draggedOverview;

    PracticeFooter() {
      super(MainActivity.this);
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
      int action = event.getActionMasked();
      if (action == MotionEvent.ACTION_DOWN) {
        downX = event.getRawX();
        downY = event.getRawY();
        tracking = true;
      }
      float rise = downY - event.getRawY();
      boolean upward = rise > Math.abs(event.getRawX() - downX);
      if (action == MotionEvent.ACTION_MOVE && tracking && draggedOverview == null
          && upward && rise > ViewConfiguration.get(MainActivity.this).getScaledTouchSlop()) {
        cancelFooterTouch(event);
        draggedOverview = openQuestionOverview(true);
      }
      if (draggedOverview != null) {
        if (action == MotionEvent.ACTION_MOVE) {
          draggedOverview.moveTo(overviewHeight() - rise);
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL
            || action == MotionEvent.ACTION_POINTER_DOWN) {
          OverviewPanel panel = draggedOverview;
          draggedOverview = null;
          tracking = false;
          if (panel.sheet == questionOverview) panel.settle(action == MotionEvent.ACTION_UP && rise >= dp(24));
        }
        return true;
      }
      if (action == MotionEvent.ACTION_UP && tracking) {
        tracking = false;
        if (rise >= dp(24) && upward) {
          cancelFooterTouch(event);
          showQuestionOverview();
          return true;
        }
      } else if (action == MotionEvent.ACTION_CANCEL || action == MotionEvent.ACTION_POINTER_DOWN) {
        tracking = false;
      }
      return super.dispatchTouchEvent(event) || action == MotionEvent.ACTION_DOWN;
    }

    void cancelFooterTouch(MotionEvent event) {
      MotionEvent cancel = MotionEvent.obtain(event);
      cancel.setAction(MotionEvent.ACTION_CANCEL);
      super.dispatchTouchEvent(cancel);
      cancel.recycle();
    }
  }

  void showQuestionOverview() {
    OverviewPanel panel = openQuestionOverview(false);
    if (panel != null) panel.settle(true);
  }

  int overviewHeight() {
    return dp(getResources().getConfiguration().screenHeightDp) / 2;
  }

  final class OverviewDialog extends Dialog {
    final OverviewPanel panel;

    OverviewDialog() {
      super(MainActivity.this);
      panel = new OverviewPanel(this);
    }

    @Override
    public void cancel() {
      if (isShowing()) panel.settle(false);
      else super.cancel();
    }
  }

  final class OverviewPanel extends LinearLayout {
    final Dialog sheet;
    final View background = root;
    final android.graphics.drawable.ColorDrawable shade = new android.graphics.drawable.ColorDrawable(Color.BLACK);
    GridView numbers;
    float downX, downY, initialOffset;
    boolean canPullDown, pullingDown, closing;

    OverviewPanel(Dialog sheet) {
      super(MainActivity.this);
      this.sheet = sheet;
      moveTo(overviewHeight());
      background.getOverlay().add(shade);
    }

    void updateShade() {
      shade.setBounds(0, 0, background.getWidth(), background.getHeight());
      float revealed = 1f - getTranslationY() / Math.max(1, overviewHeight());
      shade.setAlpha(Math.round(120 * Math.max(0f, Math.min(1f, revealed))));
    }

    void moveTo(float offset) {
      setTranslationY(Math.max(0, Math.min(overviewHeight(), offset)));
      updateShade();
    }

    void settle(boolean open) {
      if (closing) return;
      closing = !open;
      animate().cancel();
      if (open) {
        sheet.getWindow().clearFlags(
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE);
      }
      animate().translationY(open ? 0 : overviewHeight())
          .setDuration(open ? 220 : 160)
          .setInterpolator(new android.view.animation.DecelerateInterpolator())
          .setUpdateListener(animation -> updateShade())
          .withEndAction(open ? this::updateShade : sheet::dismiss)
          .start();
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
      if (closing) return true;
      int action = event.getActionMasked();
      if (action == MotionEvent.ACTION_DOWN) {
        downX = event.getRawX();
        downY = event.getRawY();
        canPullDown = event.getY() < numbers.getTop() || !numbers.canScrollVertically(-1);
      }
      float drop = event.getRawY() - downY;
      if (action == MotionEvent.ACTION_MOVE && canPullDown && !pullingDown) {
        float sideways = Math.abs(event.getRawX() - downX);
        int slop = ViewConfiguration.get(MainActivity.this).getScaledTouchSlop();
        if (drop > slop && drop > sideways) {
          animate().cancel();
          initialOffset = getTranslationY();
          pullingDown = true;
          MotionEvent cancel = MotionEvent.obtain(event);
          cancel.setAction(MotionEvent.ACTION_CANCEL);
          super.dispatchTouchEvent(cancel);
          cancel.recycle();
        } else if (drop < -slop || sideways > slop) canPullDown = false;
      }
      if (pullingDown) {
        if (action == MotionEvent.ACTION_MOVE) moveTo(initialOffset + Math.max(0, drop));
        else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL
            || action == MotionEvent.ACTION_POINTER_DOWN) {
          pullingDown = false;
          canPullDown = false;
          settle(action != MotionEvent.ACTION_UP || drop < dp(48));
        }
        return true;
      }
      if (action == MotionEvent.ACTION_CANCEL || action == MotionEvent.ACTION_POINTER_DOWN) canPullDown = false;
      return super.dispatchTouchEvent(event) || action == MotionEvent.ACTION_DOWN;
    }
  }

  OverviewPanel openQuestionOverview(boolean dragging) {
    if (!screen.equals("practice") || questions.isEmpty() || questionOverview != null) return null;
    OverviewDialog sheet = new OverviewDialog();
    sheet.requestWindowFeature(Window.FEATURE_NO_TITLE);
    sheet.setCanceledOnTouchOutside(true);
    OverviewPanel content = sheet.panel;
    content.setOrientation(LinearLayout.VERTICAL);
    content.setPadding(dp(12), dp(8), dp(12), dp(8));
    content.setBackground(MaterialComponents.groupedSurface(this, palette.surfaceLow, 28, true, false));
    View handle = new View(this);
    handle.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    handle.setBackground(surface(this, palette.outline, 2));
    LinearLayout.LayoutParams handleLayout = new LinearLayout.LayoutParams(dp(32), dp(4));
    handleLayout.gravity = Gravity.CENTER_HORIZONTAL;
    handleLayout.topMargin = dp(6);
    handleLayout.bottomMargin = dp(6);
    content.addView(handle, handleLayout);
    LinearLayout heading = new LinearLayout(this);
    heading.setGravity(Gravity.CENTER_VERTICAL);
    TextView overviewTitle = label("题号总览", 22);
    MaterialComponents.markHeading(overviewTitle);
    heading.addView(overviewTitle, new LinearLayout.LayoutParams(0, -2, 1));
    boolean ungradedExam = exam && !review;
    if (!ungradedExam) {
      LinearLayout.LayoutParams ring = new LinearLayout.LayoutParams(dp(64), dp(64));
      ring.setMarginEnd(dp(8));
      heading.addView(PracticeResults.overviewAccuracy(this), ring);
    }
    heading.addView(button("关闭", () -> content.settle(false)));
    content.addView(heading);
    content.addView(label(ungradedExam ? "主题色已作答 · 灰色未答"
        : "绿 对 · 红 错 · 主题色 未判分 · 灰 未答", 13));

    GridView numbers = new GridView(this);
    numbers.setId(R.id.question_overview_grid);
    content.numbers = numbers;
    numbers.setNumColumns(GridView.AUTO_FIT);
    numbers.setColumnWidth(dp(48));
    numbers.setHorizontalSpacing(dp(6));
    numbers.setVerticalSpacing(dp(6));
    numbers.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
    numbers.setAdapter(new BaseAdapter() {
      public int getCount() { return questions.size(); }
      public Object getItem(int position) { return questions.get(position); }
      public long getItemId(int position) { return position; }

      public View getView(int position, View recycled, ViewGroup parent) {
        TextView number = recycled instanceof TextView ? (TextView) recycled : new TextView(MainActivity.this);
        JSONObject q = questions.get(position);
        boolean answered = !answer(q).isEmpty();
        boolean ungraded = ungradedExam || (!exam && !q.has(rightKey()));
        boolean correct = q.optBoolean(exam ? "examRight" : rightKey());
        int color = palette.surfaceContainer;
        String status = "未答";
        if (answered) {
          color = ungraded ? palette.primaryContainer : correct ? 0xffc9f0db : 0xffffd7d7;
          status = ungraded ? (ungradedExam ? "已作答" : "已作答，未判分") : correct ? "答对" : "答错";
        }
        GradientDrawable tile = outlined(MainActivity.this, color, 14, position == index);
        number.setBackground(tile);
        number.setGravity(Gravity.CENTER);
        number.setTextColor(ON_SURFACE);
        number.setTextSize(15);
        number.setText(String.valueOf(position + 1));
        number.setContentDescription("第 " + (position + 1) + " 题，" + status + (position == index ? "，当前题" : ""));
        number.setLayoutParams(new AbsListView.LayoutParams(-1, dp(48)));
        return number;
      }
    });
    numbers.setOnItemClickListener((parent, view, position, id) -> {
      sheet.dismiss();
      jumpToQuestion(position);
    });
    content.addView(numbers, new LinearLayout.LayoutParams(-1, 0, 1));
    sheet.setContentView(content);
    sheet.setOnDismissListener(dialog -> {
      content.animate().cancel();
      content.background.getOverlay().remove(content.shade);
      if (questionOverview == sheet) questionOverview = null;
    });
    questionOverview = sheet;
    Window window = sheet.getWindow();
    window.setBackgroundDrawableResource(android.R.color.transparent);
    window.setGravity(Gravity.BOTTOM);
    window.setWindowAnimations(0);
    window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
    if (dragging) {
      window.addFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE);
    }
    sheet.show();
    window.setLayout(-1, overviewHeight());
    numbers.setSelection(index);
    return content;
  }

  final class ResultIcon extends android.graphics.drawable.Drawable {
    final boolean ok;

    ResultIcon(boolean value) {
      ok = value;
      setBounds(0, 0, dp(22), dp(22));
    }

    public int getIntrinsicWidth() {
      return dp(22);
    }

    public int getIntrinsicHeight() {
      return dp(22);
    }

    public void draw(android.graphics.Canvas canvas) {
      android.graphics.Paint paint =
          new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
      paint.setColor(ok ? 0xff16834a : 0xffd33443);
      android.graphics.Rect bounds = getBounds();
      canvas.save();
      canvas.translate(bounds.left, bounds.top);
      float unit = bounds.width() / 24f;
      canvas.scale(unit, unit);
      paint.setStyle(android.graphics.Paint.Style.STROKE);
      paint.setStrokeWidth(2);
      paint.setStrokeCap(android.graphics.Paint.Cap.ROUND);
      canvas.drawCircle(12, 12, 10, paint);
      if (ok) {
        canvas.drawLine(7, 12, 10.5f, 15.5f, paint);
        canvas.drawLine(10.5f, 15.5f, 17, 8.5f, paint);
      } else {
        canvas.drawLine(8, 8, 16, 16, paint);
        canvas.drawLine(16, 8, 8, 16, paint);
      }
      canvas.restore();
    }

    public void setAlpha(int alpha) {}

    public void setColorFilter(android.graphics.ColorFilter filter) {}

    public int getOpacity() {
      return android.graphics.PixelFormat.TRANSLUCENT;
    }
  }

  final class SwipeScroll extends ScrollView {
    float startX, startY;
    boolean swiping, vertical;
    VelocityTracker velocity;

    SwipeScroll() {
      super(MainActivity.this);
    }

    void recycleVelocity() {
      if (velocity != null) {
        velocity.recycle();
        velocity = null;
      }
    }

    @Override
    protected void onDetachedFromWindow() {
      recycleVelocity();
      super.onDetachedFromWindow();
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
      if (!screen.equals("practice")) return super.dispatchTouchEvent(event);
      if (turning) return true;
      int action = event.getActionMasked();
      if (action == MotionEvent.ACTION_DOWN) {
        startX = event.getRawX();
        startY = event.getRawY();
        swiping = false;
        vertical = false;
        recycleVelocity();
        velocity = VelocityTracker.obtain();
        ui.removeCallbacks(deferredSave);
        dragging = true;
        for (PracticePage page : practicePages.values()) page.view.animate().cancel();
      }
      if (velocity != null) {
        // Velocity must use screen coordinates too: the scroll view follows the finger.
        MotionEvent screenEvent = MotionEvent.obtain(event);
        screenEvent.offsetLocation(event.getRawX() - event.getX(), event.getRawY() - event.getY());
        velocity.addMovement(screenEvent);
        screenEvent.recycle();
      }
      float dx = event.getRawX() - startX, dy = event.getRawY() - startY;
      int slop = ViewConfiguration.get(MainActivity.this).getScaledTouchSlop();
      if (action == MotionEvent.ACTION_MOVE && !swiping && !vertical) {
        if (Math.abs(dy) > slop && Math.abs(dy) > Math.abs(dx)) vertical = true;
        if (Math.abs(dx) > slop && Math.abs(dx) > Math.abs(dy) * 1.3f) {
          swiping = true;
          MotionEvent cancel = MotionEvent.obtain(event);
          cancel.setAction(MotionEvent.ACTION_CANCEL);
          super.dispatchTouchEvent(cancel);
          cancel.recycle();
        }
      }
      if (swiping) {
        dragPages(dx);
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
          float speed = 0;
          if (velocity != null) {
            velocity.computeCurrentVelocity(1000);
            speed = velocity.getXVelocity();
          }
          recycleVelocity();
          swiping = false;
          dragging = false;
          int delta =
              action == MotionEvent.ACTION_CANCEL
                  ? 0
                  : SwipePhysics.target(
                      dx,
                      speed,
                      getWidth(),
                      getResources().getDisplayMetrics().density,
                      index,
                      questions.size());
          settlePages(delta);
          if (pendingSave) ui.postDelayed(deferredSave, 350);
        }
        return true;
      }
      if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
        recycleVelocity();
        dragging = false;
        if (pendingSave) ui.postDelayed(deferredSave, 350);
      }
      return super.dispatchTouchEvent(event);
    }
  }

  final class OptionRow extends LinearLayout {
    final Button option;
    final TextView status;

    OptionRow(Button option) {
      super(MainActivity.this);
      this.option = option;
      setGravity(Gravity.CENTER_VERTICAL);
      addView(option, new LayoutParams(0, -2, 1f));
      status = label("", 13);
      status.setTypeface(null, android.graphics.Typeface.BOLD);
      status.setPadding(dp(10), dp(5), dp(10), dp(5));
      status.setVisibility(View.GONE);
      LayoutParams statusLayout = new LayoutParams(-2, -2);
      statusLayout.setMarginStart(dp(8));
      addView(status, statusLayout);
    }
  }

  void refreshOptions(LinearLayout front, JSONObject q) {
    String expectedAnswer = q.optString("answer");
    boolean showResult = !expectedAnswer.isEmpty() && ((!exam && !answer(q).isEmpty()) || review);
    JSONObject options = q.optJSONObject("options");
    boolean multi = multiple(q);
    int displayedIndex = 0;
    for (int i = 0; i < front.getChildCount(); i++) {
      View v = front.getChildAt(i);
      if (!(v instanceof OptionRow)) continue;
      OptionRow row = (OptionRow) v;
      Button option = row.option;
      String key = (String) option.getTag();
      boolean selected = draft.contains(key);
      int background = selected ? palette.primaryContainer : palette.surfaceLow;
      int foreground = ON_SURFACE;
      String marker = "";
      if (showResult) {
        if (expectedAnswer.contains(key)) {
          if (multi && !selected) marker = "+ 漏选";
          background = selected || !multi ? 0xffc9f0db : 0xffffe5b4;
          foreground = selected || !multi ? 0xff14683c : 0xff7c4a00;
        } else if (selected) {
          if (multi) marker = "× 错选";
          background = 0xffffd7d7;
          foreground = 0xffc62828;
        }
      }
      char letter = (char) ('A' + displayedIndex++);
      String content = options.optString(key);
      option.setText(letter + "  " + content);
      row.status.setVisibility(marker.isEmpty() ? View.GONE : View.VISIBLE);
      if (!marker.isEmpty()) {
        row.status.setText(marker);
        row.status.setTextColor(Color.WHITE);
        row.status.setBackground(bg(foreground));
      }
      option.setSelected(selected);
      option.setTextColor(foreground);
      option.setBackground(outlined(this, background, 18, selected));
    }
  }

  String displayedChoice(JSONObject q, String answer) {
    List<String> order = orders.get(id(q));
    if (!choice(q) || order == null) return answer;
    StringBuilder letters = new StringBuilder();
    for (int i = 0; i < order.size(); i++) {
      if (answer.contains(order.get(i))) letters.append((char) ('A' + i));
    }
    return letters.toString();
  }

  void record(JSONObject q, Boolean ok) {
    put(q, responseKey(), draft);
    put(q, rightKey(), ok);
    if (Boolean.FALSE.equals(ok)) put(q, "wrong", q.optInt("wrong") + 1);
    pendingAnswers.remove(id(q));
    saveWhenIdle();
    practice();
    if (PracticeResults.complete(this)) {
      PracticeResults.show(this);
      return;
    }
    int revision = pageRevision;
    if (Boolean.TRUE.equals(ok) && prefs.getBoolean("auto", false) && index + 1 < questions.size())
      ui
          .postDelayed(
              () -> {
                if (revision == pageRevision
                    && screen.equals("practice")
                    && !exam
                    && questionOverview == null
                    && questions.get(index) == q)
                  move(1);
              },
              100);
  }

  void move(int delta) {
    if (turning
        || !screen.equals("practice")
        || index + delta < 0
        || index + delta >= questions.size()) return;
    settlePages(delta);
  }

  LinearLayout settingsContent() {
    LinearLayout box = new LinearLayout(this);
    box.setPadding(dp(20), dp(8), dp(20), dp(4));
    box.setOrientation(LinearLayout.VERTICAL);
    return box;
  }

  AlertDialog settingsDialog(
      String title, LinearLayout box, String done, DialogInterface.OnClickListener listener) {
    ScrollView scroll = new ScrollView(this);
    scroll.addView(box);
    return new AlertDialog.Builder(this)
        .setTitle(title)
        .setView(scroll)
        .setPositiveButton(done, listener)
        .create();
  }

  void settingsRow(LinearLayout box, TextView row, int foreground, int background) {
    row.setTextSize(15);
    row.setTextColor(foreground);
    row.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
    row.setMinHeight(dp(48));
    row.setPaddingRelative(dp(14), dp(8), dp(14), dp(8));
    if (row instanceof EditText) row.setBackground(MaterialComponents.outlinedField(this));
    else {
      GradientDrawable surface = surface(this, background, 16);
      surface.setStroke(dp(1), palette.outlineVariant);
      row.setBackground(clickable(this, surface));
    }
    LinearLayout.LayoutParams layout = new LinearLayout.LayoutParams(-1, -2);
    layout.bottomMargin = dp(6);
    box.addView(row, layout);
  }

  void settingsAction(
      LinearLayout box, AlertDialog dialog, String title, boolean destructive, Runnable action) {
    Button row = button(
        title,
        () -> {
          if (dialog != null) dialog.dismiss();
          action.run();
        });
    settingsRow(
        box, row,
        destructive ? 0xffa61d2d : ON_SURFACE,
        destructive ? 0xffffeff0 : palette.surfaceLow);
  }

  void toggle(LinearLayout box, String title, String key) {
    Switch s = new Switch(this);
    s.setText(title);
    s.setChecked(prefs.getBoolean(key, key.equals("updates")));
    s.setOnCheckedChangeListener(
        (b, v) -> {
          prefs.edit().putBoolean(key, v).apply();
          orders.clear();
        });
    settingsRow(box, s, ON_SURFACE, palette.surfaceLow);
  }

  boolean shuffleOptions(JSONObject q) {
    if (isJudgmentChoice(q))
      return prefs.getBoolean(exam ? "examJudgmentShuffle" : "judgmentShuffle", false);
    return prefs.getBoolean(exam ? "examShuffle" : "shuffle", false);
  }

  boolean isJudgmentChoice(JSONObject q) {
    String type = q.optString("type");
    if (type.equals("判断题")) return true;
    // Older imports could infer single choice when a true/false question used a letter answer.
    JSONObject options = q.optJSONObject("options");
    if (!type.equals("单选题") || options == null || options.length() != 2) return false;
    Iterator<String> keys = options.keys();
    return ImportReview.isTruthPair(options.optString(keys.next()), options.optString(keys.next()));
  }

  void practiceMenu() {
    LinearLayout box = settingsContent();
    AlertDialog d =
        settingsDialog(exam ? "考试设置" : "练习设置", box, "关闭", (x, w) -> practice());
    d.setOnCancelListener(dialog -> practice());
    if (!exam) {
      settingsAction(
          box, d, "重练本题", false,
          () -> {
            JSONObject q = questions.get(index);
            pendingAnswers.remove(id(q));
            q.remove(responseKey());
            q.remove(rightKey());
            save();
            practice();
          });
      box.addView(new Space(this), new LinearLayout.LayoutParams(-1, dp(12)));
      settingsAction(box, d, "试题编辑", false, this::edit);
      if (PracticeResults.complete(this)) settingsAction(box, d, "练习成绩", false, () -> PracticeResults.show(this));
      toggle(box, "答对自动跳转", "auto");
    }
    settingsAction(box, d, "搜索试题", false, questionTools::search);
    toggle(box, "选项乱序", exam ? "examShuffle" : "shuffle");
    toggle(box, "判断题选项乱序", exam ? "examJudgmentShuffle" : "judgmentShuffle");
    if (!exam && randomPractice) {
      box.addView(new Space(this), new LinearLayout.LayoutParams(-1, dp(12)));
      settingsAction(
          box, d, "重新随机", true,
          () -> new AlertDialog.Builder(this)
              .setTitle("重新随机")
              .setMessage("清空本题库的随机练习作答记录，重新打乱题序并从第 1 题开始？")
              .setNegativeButton("取消", null)
              .setPositiveButton("开始新一轮", (dialog, which) -> reshufflePractice())
              .show());
    } else if (!exam) {
      box.addView(new Space(this), new LinearLayout.LayoutParams(-1, dp(12)));
      settingsAction(
          box, d, "清空重练", true,
          () -> new AlertDialog.Builder(this)
              .setTitle(mistakePractice ? "清空错题练习" : "清空顺序练习")
              .setMessage(mistakePractice ? "清空本轮错题练习的作答，并从第 1 题开始？"
                  : "清空本题库的顺序练习作答记录，并从第 1 题开始？")
              .setNegativeButton("取消", null)
              .setPositiveButton("清空并重练", (dialog, which) -> {
                if (mistakePractice) restartMistakePractice();
                else restartSequentialPractice();
              })
              .show());
    }
    d.show();
  }

  void edit() {
    editQuestion(questions.get(index), this::practice, null);
  }

  void editQuestion(JSONObject q, Runnable saved, Runnable canceled) {
    LinearLayout box = new LinearLayout(this);
    box.setOrientation(LinearLayout.VERTICAL);
    ScrollView sc = new ScrollView(this);
    sc.addView(box);
    Map<String, EditText> edits = new LinkedHashMap<>();
    for (String key :
        new String[] {"type", "title", "answer", "explanation", "chapter", "difficulty"}) {
      EditText e = new EditText(this);
      e.setHint(key);
      e.setText(q.optString(key));
      box.addView(e);
      edits.put(key, e);
    }
    for (char k = 'A'; k <= 'H'; k++) {
      EditText e = new EditText(this);
      e.setHint("选项" + k);
      JSONObject options = q.optJSONObject("options");
      e.setText(options == null ? "" : options.optString("" + k));
      box.addView(e);
      edits.put("" + k, e);
    }
    AlertDialog d =
        new AlertDialog.Builder(this)
            .setTitle("编辑题型 / 题目 / 答案 / 解析")
            .setView(sc)
            .setPositiveButton("保存", null)
            .setNegativeButton("取消", (dialog, which) -> { if (canceled != null) canceled.run(); })
            .setOnCancelListener(dialog -> { if (canceled != null) canceled.run(); })
            .create();
    d.setOnShowListener(
        v ->
            d.getButton(-1)
                .setOnClickListener(
                    w -> {
                      String type = edits.get("type").getText().toString().trim();
                      if (edits.get("title").getText().toString().trim().isEmpty()
                          || !Arrays.asList(
                                  "单选题", "多选题", "不定项选择题", "判断题", "填空题", "简答题", "排序题", "计算题", "论述题")
                              .contains(type)) {
                        toast("请填写题目及模板支持的题型");
                        return;
                      }
                      JSONObject opts = new JSONObject();
                      Map<String, Object> previous = new LinkedHashMap<>();
                      for (Map.Entry<String, EditText> e : edits.entrySet()) {
                        String val = e.getValue().getText().toString();
                        if (e.getKey().length() == 1) {
                          if (!val.trim().isEmpty()) put(opts, e.getKey(), val);
                        } else {
                          previous.put(e.getKey(), q.opt(e.getKey()));
                          put(q, e.getKey(), val);
                        }
                      }
                      previous.put("options", q.opt("options"));
                      put(q, "options", opts);
                      if (!save()) {
                        previous.forEach((key, value) -> put(q, key, value));
                        return;
                      }
                      List<String> order = orders.get(id(q));
                      if (order != null && (order.size() != opts.length()
                          || order.stream().anyMatch(key -> !opts.has(key)))) orders.remove(id(q));
                      d.dismiss();
                      saved.run();
                    }));
    d.show();
  }

  void settings() {
    LinearLayout box = settingsContent();
    EditText repo = new EditText(this);
    AlertDialog dialog = settingsDialog(
        "总设置 · v" + BuildConfig.VERSION_NAME, box, "保存",
        (d, w) -> prefs.edit().putString("repo", repo.getText().toString().trim()).apply());
    settingsAction(box, dialog, "主题颜色 · " + palette.label, false, this::chooseThemeColor);
    toggle(box, "启动时检查更新", "updates");
    repo.setHint("GitHub 账号/仓库");
    repo.setSingleLine(true);
    repo.setText(prefs.getString("repo", BuildConfig.UPDATE_REPO));
    settingsRow(box, repo, ON_SURFACE, palette.surfaceLow);
    settingsAction(
        box, null, "检查更新", false,
        () -> {
          prefs.edit().putString("repo", repo.getText().toString().trim()).apply();
          checkUpdate(true);
        });
    settingsAction(
        box, null, "从本地 APK 更新", false,
        () -> {
          Intent choose =
              new Intent(Intent.ACTION_OPEN_DOCUMENT)
                  .setType("application/vnd.android.package-archive");
          choose.addCategory(Intent.CATEGORY_OPENABLE);
          startActivityForResult(choose, 3);
        });
    dialog.show();
  }

  void chooseThemeColor() {
    LinearLayout content = settingsContent();
    RadioGroup choices = new RadioGroup(this);
    choices.setOrientation(LinearLayout.VERTICAL);
    for (Palette candidate : Palette.values()) {
      RadioButton row = new RadioButton(this);
      row.setId(View.generateViewId());
      row.setTag(candidate);
      row.setText(candidate.label);
      row.setTextSize(16);
      row.setTextColor(candidate.onPrimaryContainer);
      row.setButtonTintList(android.content.res.ColorStateList.valueOf(candidate.primary));
      row.setMinHeight(dp(52));
      row.setPadding(dp(12), 0, dp(12), 0);
      row.setBackground(outlined(this, candidate.primaryContainer, 14, false));
      RadioGroup.LayoutParams rowLayout = new RadioGroup.LayoutParams(-1, -2);
      rowLayout.bottomMargin = dp(8);
      choices.addView(row, rowLayout);
      if (candidate == palette) choices.check(row.getId());
    }
    content.addView(choices);
    AlertDialog dialog = settingsDialog("主题颜色", content, "应用", (d, w) -> {
      View checked = choices.findViewById(choices.getCheckedRadioButtonId());
      if (checked == null) return;
      Palette selected = (Palette) checked.getTag();
      prefs.edit().putString("themePalette", selected.name()).apply();
      applyPalette(selected);
      home();
    });
    dialog.setButton(AlertDialog.BUTTON_NEGATIVE, "取消", (DialogInterface.OnClickListener) null);
    dialog.show();
  }

  private void applyPalette(Palette selected) {
    palette = selected;
    getTheme().applyStyle(selected.nativeStyle, true);
    getWindow().setStatusBarColor(palette.surface);
    if (android.os.Build.VERSION.SDK_INT >= 27) getWindow().setNavigationBarColor(palette.surface);
  }

  void checkUpdate(boolean user) {
    if (!user && !prefs.getBoolean("updates", true)) return;
    String repo = prefs.getString("repo", BuildConfig.UPDATE_REPO);
    if (!repo.matches("[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+")) {
      if (user) toast("请填写 GitHub 账号/仓库");
      return;
    }
    new Thread(
            () -> {
              java.net.HttpURLConnection c = null;
              try {
                c =
                    (java.net.HttpURLConnection)
                        new java.net.URL(
                                "https://api.github.com/repos/" + repo + "/releases/latest")
                            .openConnection();
                c.setConnectTimeout(10000);
                c.setReadTimeout(10000);
                c.setRequestProperty("Accept", "application/vnd.github+json");
                c.setRequestProperty("User-Agent", "PickQ");
                if (c.getResponseCode() != 200) throw new IOException("尚无公开版本或网络不可用");
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                try (InputStream in = c.getInputStream()) {
                  byte[] b = new byte[4096];
                  int n;
                  while ((n = in.read(b)) != -1) {
                    if (out.size() > 2 * 1024 * 1024) throw new IOException("响应过大");
                    out.write(b, 0, n);
                  }
                }
                JSONObject release = new JSONObject(out.toString("UTF-8"));
                String tag = release.getString("tag_name").replaceFirst("^v", "");
                if (newer(tag, BuildConfig.VERSION_NAME)) {
                  JSONArray assets = release.optJSONArray("assets");
                  String url = "";
                  if (assets != null)
                    for (int i = 0; i < assets.length(); i++) {
                      JSONObject asset = assets.getJSONObject(i);
                      if (asset.optString("name").endsWith(".apk")) {
                        String candidate = asset.optString("browser_download_url");
                        if (candidate.startsWith(
                            "https://github.com/" + repo + "/releases/download/")) {
                          url = candidate;
                          break;
                        }
                      }
                    }
                  if (url.isEmpty()) throw new IOException("此版本暂无安装包");
                  String download = url;
                  runOnUiThread(
                      () ->
                          new AlertDialog.Builder(this)
                              .setTitle("发现新版本 " + tag)
                              .setMessage("在应用内下载更新，安装后保留题库和练习记录。")
                              .setPositiveButton("下载并安装", (d, w) -> downloadUpdate(download))
                              .setNegativeButton("稍后", null)
                              .show());
                } else if (user) runOnUiThread(() -> toast("当前已是最新版本"));
              } catch (Exception e) {
                if (user) runOnUiThread(() -> toast("检查失败：" + e.getMessage()));
              } finally {
                if (c != null) c.disconnect();
              }
            })
        .start();
  }

  void importUpdate(Uri uri) {
    if (downloading) {
      toast("更新正在处理中");
      return;
    }
    downloading = true;
    toast("正在校验本地安装包…");
    new Thread(
            () -> {
              File part = new File(getCacheDir(), "update.part");
              try {
                try (InputStream in = getContentResolver().openInputStream(uri);
                    FileOutputStream out = new FileOutputStream(part)) {
                  byte[] buffer = new byte[16384];
                  long total = 0;
                  int n;
                  while ((n = in.read(buffer)) != -1) {
                    total += n;
                    if (total > 128 * 1024 * 1024) throw new IOException("安装包过大");
                    out.write(buffer, 0, n);
                  }
                }
                verifyUpdate(part);
                if (!part.renameTo(new File(getCacheDir(), "update.apk")))
                  throw new IOException("无法保存安装包");
                runOnUiThread(
                    () -> {
                      downloading = false;
                      installUpdate();
                    });
              } catch (Exception e) {
                part.delete();
                runOnUiThread(
                    () -> {
                      downloading = false;
                      toast("无法更新：" + e.getMessage());
                    });
              }
            })
        .start();
  }

  void downloadUpdate(String url) {
    if (downloading) {
      toast("更新正在下载中");
      return;
    }
    downloading = true;
    ProgressDialog progress = new ProgressDialog(this);
    progress.setTitle("正在下载更新");
    progress.setMessage("正在连接…");
    progress.setProgressStyle(ProgressDialog.STYLE_HORIZONTAL);
    progress.setMax(100);
    progress.setCancelable(false);
    progress.show();
    new Thread(
            () -> {
              java.net.HttpURLConnection connection = null;
              File part = new File(getCacheDir(), "update.part"),
                  apk = new File(getCacheDir(), "update.apk");
              try {
                connection = (java.net.HttpURLConnection) new java.net.URL(url).openConnection();
                connection.setConnectTimeout(15000);
                connection.setReadTimeout(30000);
                connection.setRequestProperty("User-Agent", "PickQ");
                if (connection.getResponseCode() != 200
                    || !connection.getURL().getProtocol().equals("https"))
                  throw new IOException("下载服务暂不可用");
                long length = connection.getContentLengthLong();
                if (length > 128 * 1024 * 1024) throw new IOException("安装包过大");
                try (InputStream in = connection.getInputStream();
                    FileOutputStream out = new FileOutputStream(part)) {
                  byte[] bytes = new byte[16384];
                  long total = 0;
                  int count, last = -1;
                  while ((count = in.read(bytes)) != -1) {
                    total += count;
                    if (total > 128 * 1024 * 1024) throw new IOException("安装包过大");
                    out.write(bytes, 0, count);
                    int percent = length > 0 ? (int) (100 * total / length) : 0;
                    if (percent != last) {
                      last = percent;
                      runOnUiThread(
                          () -> {
                            progress.setMessage("下载后将校验安装包");
                            progress.setProgress(percent);
                          });
                    }
                  }
                  if (length > 0 && total != length) throw new IOException("下载不完整，请重试");
                }
                verifyUpdate(part);
                if (!part.renameTo(apk)) throw new IOException("无法保存安装包");
                runOnUiThread(
                    () -> {
                      progress.dismiss();
                      downloading = false;
                      installUpdate();
                    });
              } catch (Exception e) {
                part.delete();
                runOnUiThread(
                    () -> {
                      progress.dismiss();
                      downloading = false;
                      toast("更新失败：" + e.getMessage());
                    });
              } finally {
                if (connection != null) connection.disconnect();
              }
            })
        .start();
  }

  void verifyUpdate(File apk) throws Exception {
    android.content.pm.PackageManager pm = getPackageManager();
    android.content.pm.PackageInfo incoming =
        pm.getPackageArchiveInfo(apk.getPath(), android.content.pm.PackageManager.GET_SIGNATURES);
    android.content.pm.PackageInfo current =
        pm.getPackageInfo(getPackageName(), android.content.pm.PackageManager.GET_SIGNATURES);
    if (incoming == null
        || !getPackageName().equals(incoming.packageName)
        || incoming.versionCode <= current.versionCode) throw new IOException("安装包版本或应用标识不匹配");
    if (incoming.signatures == null
        || current.signatures == null
        || !new HashSet<>(Arrays.asList(incoming.signatures))
            .equals(new HashSet<>(Arrays.asList(current.signatures))))
      throw new IOException("安装包签名校验失败");
  }

  void installUpdate() {
    try {
      File apk = new File(getCacheDir(), "update.apk");
      verifyUpdate(apk);
      if (!getPackageManager().canRequestPackageInstalls()) {
        new AlertDialog.Builder(this)
            .setTitle("允许安装更新")
            .setMessage("请在系统设置中允许 PickQ 安装应用，返回后继续安装。")
            .setPositiveButton(
                "前往设置",
                (d, w) ->
                    startActivityForResult(
                        new Intent(
                            android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            Uri.parse("package:" + getPackageName())),
                        2))
            .setNegativeButton("稍后", null)
            .show();
        return;
      }
      Uri uri = Uri.parse("content://" + getPackageName() + ".updates/update.apk");
      Intent install =
          new Intent(Intent.ACTION_INSTALL_PACKAGE)
              .setDataAndType(uri, "application/vnd.android.package-archive");
      install.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
      install.setClipData(ClipData.newRawUri("PickQ 更新", uri));
      startActivity(install);
    } catch (Exception e) {
      toast("无法安装：" + e.getMessage());
    }
  }

  static boolean newer(String a, String b) {
    try {
      String[] x = a.split("\\."), y = b.split("\\.");
      for (int i = 0; i < Math.max(x.length, y.length); i++) {
        int p = i < x.length ? Integer.parseInt(x[i]) : 0,
            q = i < y.length ? Integer.parseInt(y[i]) : 0;
        if (p != q) return p > q;
      }
    } catch (Exception ignored) {
    }
    return false;
  }

  @Override
  public void onBackPressed() {
    if (screen.equals("import")) {
      cancelImport();
      return;
    }
    if (screen.equals("home")) super.onBackPressed();
    else if (screen.equals("bank") || screen.equals("folder")) home();
    else if (exam && !review && screen.equals("practice"))
      new AlertDialog.Builder(this)
          .setMessage("退出会放弃当前考试，确认退出？")
          .setPositiveButton("退出", (d, w) -> bankPage())
          .setNegativeButton("继续考试", null)
          .show();
    else if (mistakePractice && !exam && screen.equals("practice")) wrongPage();
    else bankPage();
  }
}
