package com.pickq;

import static com.pickq.ExpressiveTheme.*;
import static com.pickq.MaterialComponents.*;

import android.app.AlertDialog;
import android.graphics.Color;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONObject;

/** Home, folder contents and the actions for one question bank. */
final class LibraryScreen {
  private final MainActivity activity;

  LibraryScreen(MainActivity activity) {
    this.activity = activity;
  }

  void home() {
    activity.screen = "home";
    activity.shell("我的题库");
    activity.bar.addView(iconButton(activity, R.drawable.ic_stats, "学习统计",
        () -> new LearningStats(activity, true).show()));
    activity.addSettings("总设置", activity::settings);
    List<String> folders = activity.folderNames();
    List<JSONObject> items = activity.sortedBanks();
    if (items.isEmpty() && folders.isEmpty()) {
      firstImport();
      cloudLink();
      return;
    }

    Map<String, Integer> counts = new HashMap<>();
    List<JSONObject> ungrouped = new ArrayList<>();
    int total = 0;
    for (JSONObject item : items) {
      total += item.optJSONArray("questions").length();
      String folder = item.optString("folder");
      if (folder.isEmpty()) ungrouped.add(item);
      else counts.merge(folder, 1, Integer::sum);
    }
    summary(total, items.size(), folders.size());
    if (!folders.isEmpty()) {
      section(activity, "文件夹", null);
      for (String name : folders) {
        String count = counts.getOrDefault(name, 0) + " 个题库";
        row(name, null, R.drawable.ic_folder_open, activity.palette.folder, count,
            () -> activity.folderPage(name));
      }
    }
    if (!ungrouped.isEmpty()) {
      section(activity, folders.isEmpty() ? "全部题库" : "未分组题库",
          ungrouped.size() > 1 ? "按最近访问排序" : null);
      bankList(ungrouped);
    } else if (items.isEmpty()) {
      empty(activity, R.drawable.ic_book, "暂无题库", "点击右下角的加号导入 Excel 文件。");
    }
    cloudLink();
    ScrollView list = (ScrollView) activity.body.getParent();
    activity.root.removeView(list);
    activity.homeActions = new HomeActions(activity, list, activity::chooseQuestionFile,
        () -> activity.createFolder(null));
    activity.root.addView(activity.homeActions, new LinearLayout.LayoutParams(-1, 0, 1));
  }

  private ImageView artwork() {
    ImageView image = new ImageView(activity);
    image.setImageResource(R.drawable.library_art);
    image.setScaleType(ImageView.ScaleType.FIT_CENTER);
    image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    return image;
  }

  private void firstImport() {
    Colors colors = activity.palette;
    LinearLayout box = new LinearLayout(activity);
    box.setGravity(Gravity.CENTER);
    box.setOrientation(LinearLayout.VERTICAL);
    box.setPadding(activity.dp(24), activity.dp(32), activity.dp(24), activity.dp(32));
    box.addView(artwork(), new LinearLayout.LayoutParams(activity.dp(210), activity.dp(160)));
    TextView title = text(activity, "添加第一份题库", 23, colors.onSurface);
    emphasize(title, 700);
    title.setGravity(Gravity.CENTER);
    title.setPadding(0, activity.dp(20), 0, activity.dp(10));
    box.addView(title);
    TextView hint = text(activity, "支持 .xls 和 .xlsx 文件\n导入前可以检查并修改题目", 15, colors.onSurfaceVariant);
    hint.setLineSpacing(activity.dp(3), 1.1f);
    hint.setGravity(Gravity.CENTER);
    box.addView(hint);

    Button start = activity.button("导入题库", activity::chooseQuestionFile);
    primary(activity, start);
    start.setMinHeight(activity.dp(54));
    start.setTextSize(16);
    start.setCompoundDrawablesRelativeWithIntrinsicBounds(
        symbol(activity, R.drawable.ic_upload, colors.onPrimary), null, null, null);
    start.setCompoundDrawablePadding(activity.dp(10));
    start.setPaddingRelative(activity.dp(32), activity.dp(12), activity.dp(32), activity.dp(12));
    LinearLayout.LayoutParams startLayout = new LinearLayout.LayoutParams(-2, -2);
    startLayout.topMargin = activity.dp(28);
    box.addView(start, startLayout);
    Button folder = activity.button("新建文件夹", () -> activity.createFolder(null));
    folder.setTextColor(colors.primary);
    folder.setBackground(clickable(activity, surface(activity, colors.surface, CONTROL_RADIUS)));
    LinearLayout.LayoutParams secondary = new LinearLayout.LayoutParams(-2, -2);
    secondary.topMargin = activity.dp(8);
    box.addView(folder, secondary);
    activity.body.addView(box, new LinearLayout.LayoutParams(-1, -2, 1));
    UiMotion.appear(box, activity.dp(14));
  }

  private void summary(int total, int banks, int folders) {
    LinearLayout banner = new LinearLayout(activity);
    banner.setGravity(Gravity.CENTER_VERTICAL);
    banner.setBackground(banner(activity));
    banner.setPaddingRelative(activity.dp(20), activity.dp(4), activity.dp(8), activity.dp(4));
    LinearLayout copy = new LinearLayout(activity);
    copy.setOrientation(LinearLayout.VERTICAL);
    copy.setPadding(0, activity.dp(12), 0, activity.dp(12));
    copy.addView(text(activity, "题目总数", 14, 0xf0ffffff));
    TextView count = text(activity, NumberFormat.getIntegerInstance().format(total), 34, Color.WHITE);
    count.setPadding(0, activity.dp(2), 0, activity.dp(6));
    emphasize(count, 750);
    copy.addView(count);
    copy.addView(text(activity, banks + " 个题库  ·  " + folders + " 个文件夹", 14, Color.WHITE));
    banner.addView(copy, new LinearLayout.LayoutParams(0, -2, 1.2f));
    banner.addView(artwork(), new LinearLayout.LayoutParams(0, activity.dp(122), 1));
    activity.body.addView(banner, rowLayout(activity, 2));
  }

  void folder(String name) {
    List<JSONObject> items = new ArrayList<>();
    for (JSONObject item : activity.sortedBanks()) {
      if (name.equals(item.optString("folder"))) items.add(item);
    }
    if (items.isEmpty()) {
      empty(activity, R.drawable.ic_folder_open, "文件夹还是空的", "在题库设置中选择「移动至文件夹」即可移入题库。");
    } else bankList(items);
  }

  private void bankList(List<JSONObject> items) {
    for (JSONObject item : items) {
      String title = item.optString("name");
      String subtitle = item.optJSONArray("questions").length() + " 题";
      if (item.optLong("imported") > 0) {
        subtitle += "  ·  " + android.text.format.DateFormat.format("yyyy-MM-dd HH:mm",
            item.optLong("imported")) + " 导入";
      }
      row(title, subtitle, R.drawable.ic_book, activity.palette.primary, null,
          () -> {
            activity.bank = item;
            activity.put(item, "visited", System.currentTimeMillis());
            activity.save();
            activity.bankPage();
          });
    }
  }

  private void cloudLink() {
    Colors colors = activity.palette;
    Button cloud = activity.button("云端题库 · 暂未开放", () -> new AlertDialog.Builder(activity)
        .setTitle("云端题库")
        .setMessage("当前版本仅支持本地题库。")
        .setPositiveButton("知道了", null).show());
    cloud.setTextSize(13);
    cloud.setTextColor(colors.onSurfaceVariant);
    cloud.setBackground(clickable(activity, surface(activity, colors.surface, CONTROL_RADIUS)));
    cloud.setCompoundDrawablesRelativeWithIntrinsicBounds(
        symbol(activity, R.drawable.ic_cloud, colors.onSurfaceVariant), null, null, null);
    cloud.setCompoundDrawablePadding(activity.dp(8));
    LinearLayout.LayoutParams layout = new LinearLayout.LayoutParams(-2, -2);
    layout.gravity = Gravity.CENTER_HORIZONTAL;
    layout.topMargin = activity.dp(12);
    activity.body.addView(cloud, layout);
  }

  void bank() {
    activity.screen = "bank";
    activity.shell(activity.bank.optString("name"));
    activity.addBack("返回主界面", activity::home);
    activity.bar.addView(iconButton(activity, R.drawable.ic_stats, "题库统计",
        () -> new LearningStats(activity, false).show()));
    activity.addSettings("题库设置", activity::bankSettings);
    Colors colors = activity.palette;
    JSONArray questions = activity.bank.optJSONArray("questions");
    int done = 0, random = 0, mistakes = 0, cut = 0, due = 0, notes = 0;
    long today = StudyPlan.today();
    for (int i = 0; i < questions.length(); i++) {
      JSONObject question = questions.optJSONObject(i);
      if (question.optInt("wrong") > 0) mistakes++;
      if (StudyPlan.due(question, today)) due++;
      if (Notebook.matches(question, "全部记录")) notes++;
      if (CutQuestions.contains(question)) {
        cut++;
        continue;
      }
      if (!question.optString("response").isEmpty()) done++;
      if (!question.optString("randomResponse").isEmpty()) random++;
    }
    sequential(done, questions.length() - cut);
    String randomCount = "已做 " + random + " 题";
    row("随机练习", null, R.drawable.ic_shuffle, colors.primary, randomCount,
        () -> activity.startPractice(true));
    activity.study.shortcuts();
    row("智能复习", null, R.drawable.ic_review, colors.mint, "今日待复习 " + due + " 题",
        activity.study::review);
    section(activity, "考试", null);
    row("模拟考试", null, R.drawable.ic_exam, colors.ocean, activity.bank.has("activeExam") ? "继续考试" : "自定义组卷", activity.paper::choose);
    JSONArray history = activity.bank.optJSONArray("examHistory");
    String records = (history == null ? 0 : history.length()) + " 次";
    row("考试记录", null, R.drawable.ic_history, colors.mint, records,
        activity.examFlow::showHistory);
    section(activity, "题目管理", null);
    row("收藏与笔记", null, R.drawable.ic_star, colors.folder, notes + " 题", activity.notebook::show);
    row("错题集", null, R.drawable.ic_mistakes, colors.coral, mistakes + " 题",
        activity::wrongPage);
    row("斩题库", null, R.drawable.ic_archive, colors.folder, cut + " 题",
        activity.cutQuestions::show);
    row("题库图片", null, R.drawable.ic_images, colors.ocean, "离线下载",
        () -> new OfflineImages(activity).show());
  }

  private void sequential(int done, int total) {
    LinearLayout hero = new LinearLayout(activity);
    hero.setBackground(filled(activity, banner(activity)));
    hero.setGravity(Gravity.CENTER_VERTICAL);
    hero.setPadding(activity.dp(20), activity.dp(18), activity.dp(18), activity.dp(18));
    LinearLayout copy = new LinearLayout(activity);
    copy.setOrientation(LinearLayout.VERTICAL);
    TextView mode = text(activity, "顺序练习", 21, Color.WHITE);
    emphasize(mode, 700);
    copy.addView(mode);
    String progress = "已做 " + done + " / " + total + " 题";
    TextView detail = text(activity, progress, 14, 0xf0ffffff);
    detail.setPadding(0, activity.dp(4), 0, activity.dp(14));
    copy.addView(detail);
    TextView start = text(activity, total == 0 ? "暂无可练习题目" : done == 0 ? "开始练习" :
        done == total ? "查看题目" : "继续练习", 14, activity.paletteChoice.source);
    emphasize(start, 650);
    start.setBackground(surface(activity, Color.WHITE, 12));
    start.setPadding(activity.dp(14), activity.dp(8), activity.dp(12), activity.dp(8));
    start.setCompoundDrawablePadding(activity.dp(8));
    if (total > 0) start.setCompoundDrawablesRelativeWithIntrinsicBounds(null, null,
        symbol(activity, R.drawable.ic_arrow_next, activity.paletteChoice.source), null);
    copy.addView(start, new LinearLayout.LayoutParams(-2, -2));
    hero.addView(copy, new LinearLayout.LayoutParams(0, -2, 1));
    hero.addView(AccuracyRing.completion(activity, done, total),
        new LinearLayout.LayoutParams(activity.dp(94), activity.dp(94)));
    action(hero, "顺序练习", () -> activity.startPractice(false));
    if (android.os.Build.VERSION.SDK_INT >= 30) hero.setStateDescription(progress);
    LinearLayout.LayoutParams layout = rowLayout(activity, 2);
    activity.body.addView(hero, layout);
  }

  private void row(String title, String subtitle, int icon, int accent, String detail,
      Runnable navigate) {
    Colors colors = activity.palette;
    LinearLayout row = new LinearLayout(activity);
    row.setGravity(Gravity.CENTER_VERTICAL);
    row.setPaddingRelative(activity.dp(14), activity.dp(12), activity.dp(10), activity.dp(12));
    row.setMinimumHeight(activity.dp(subtitle == null ? 66 : 80));
    row.setBackground(clickable(activity, card(activity)));
    LinearLayout.LayoutParams tile = new LinearLayout.LayoutParams(activity.dp(42), activity.dp(42));
    tile.setMarginEnd(activity.dp(12));
    row.addView(iconTile(activity, icon, accent), tile);
    LinearLayout copy = new LinearLayout(activity);
    copy.setOrientation(LinearLayout.VERTICAL);
    TextView name = text(activity, title, 16, colors.onSurface);
    emphasize(name, 600);
    name.setMaxLines(2);
    name.setEllipsize(TextUtils.TruncateAt.END);
    copy.addView(name);
    if (subtitle != null) {
      TextView meta = text(activity, subtitle, 13, colors.onSurfaceVariant);
      meta.setPadding(0, activity.dp(4), 0, 0);
      copy.addView(meta);
    }
    row.addView(copy, new LinearLayout.LayoutParams(0, -2, 1));
    if (detail != null) {
      TextView value = text(activity, detail, 13, colors.onSurfaceVariant);
      value.setPaddingRelative(activity.dp(6), 0, activity.dp(4), 0);
      row.addView(value);
    }
    row.addView(decorativeIcon(activity, R.drawable.ic_chevron_end, colors.onSurfaceVariant),
        new LinearLayout.LayoutParams(activity.dp(24), activity.dp(24)));
    action(row, title + "，" + (subtitle == null ? detail : subtitle), navigate);
    LinearLayout body = activity.body;
    boolean followsRow = body.getChildCount() > 0 && body.getChildAt(body.getChildCount() - 1).isClickable();
    body.addView(row, rowLayout(activity, followsRow ? 8 : 0));
  }
}
