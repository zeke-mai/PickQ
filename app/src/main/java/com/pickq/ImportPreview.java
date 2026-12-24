package com.pickq;

import static com.pickq.ExpressiveTheme.*;
import static com.pickq.MaterialComponents.*;

import android.graphics.drawable.ColorDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;

/** The filter controls and the virtualized question list can scroll independently. */
final class ImportPreview extends LinearLayout {
  final LinearLayout footer;
  private final MainActivity activity;
  private final ScrollView controls;
  private final FrameLayout results;
  private final List<ImportReview.Entry> visible = new ArrayList<>();
  private final Entries adapter = new Entries();

  ImportPreview(MainActivity activity, ImportReview.Report report, String name) {
    super(activity);
    this.activity = activity;
    setBaselineAligned(false);
    setOrientation(VERTICAL);
    controls = new ScrollView(activity);
    controls.setVerticalScrollBarEnabled(false);
    LinearLayout filters = new LinearLayout(activity);
    filters.setOrientation(VERTICAL);
    filters.setFocusableInTouchMode(true);
    controls.addView(filters);
    addView(controls, new LayoutParams(-1, -2));

    Colors colors = activity.palette;
    activity.importName = field(activity, "题库名字");
    activity.importName.setSingleLine(true);
    activity.importName.setContentDescription("题库名字");
    activity.importName.setText(name);
    filters.addView(activity.importName);
    LinearLayout summary = new LinearLayout(activity);
    summary.setBackground(card(activity));
    summary.setGravity(Gravity.CENTER_VERTICAL);
    summary.setBaselineAligned(false);
    summary.setPadding(0, activity.dp(10), 0, activity.dp(10));
    metric(summary, "总题数", report.entries.size(), colors.primary);
    metric(summary, "格式错误", report.errors, colors.incorrect);
    metric(summary, "重复", report.duplicates, colors.warning);
    metric(summary, "提示", report.warnings, colors.warning);
    filters.addView(summary, rowLayout(activity, 12));
    TextView rules = text(activity, "点按题目可修改或排除。格式错误的题目将跳过，缺少标准答案的题目需人工判分。",
        13, colors.onSurfaceVariant);
    rules.setPadding(activity.dp(4), activity.dp(10), activity.dp(4), activity.dp(4));
    filters.addView(rules);
    activity.skipImportDuplicates = filter("跳过文档内的完全重复题", true);
    activity.onlyImportIssues = filter("只看错误、重复和需核对的题", false);
    filters.addView(activity.skipImportDuplicates);
    filters.addView(activity.onlyImportIssues);

    results = new FrameLayout(activity);
    activity.importList = new ListView(activity);
    activity.importList.setDivider(new ColorDrawable(colors.surface));
    activity.importList.setDividerHeight(activity.dp(8));
    activity.importList.setVerticalScrollBarEnabled(false);
    activity.importList.setAdapter(adapter);
    activity.importList.setOnItemClickListener((parent, row, index, id) ->
        activity.showImportEntry(visible.get(index)));
    results.addView(activity.importList);
    TextView empty = text(activity, "没有符合条件的题目", 15, colors.onSurfaceVariant);
    empty.setGravity(Gravity.CENTER);
    empty.setBackground(card(activity));
    results.addView(empty);
    activity.importList.setEmptyView(empty);
    addView(results, new LayoutParams(-1, 0, 1));

    footer = new LinearLayout(activity);
    footer.setGravity(Gravity.CENTER);
    footer.setBaselineAligned(false);
    Button cancel = activity.button("取消", activity::cancelImport);
    LayoutParams left = new LayoutParams(-2, -2);
    left.setMarginEnd(activity.dp(10));
    footer.addView(cancel, left);
    activity.importConfirm = activity.button("确认导入", activity::confirmImport);
    primary(activity, activity.importConfirm);
    footer.addView(activity.importConfirm, new LayoutParams(0, -2, 1));
    refresh();
  }

  @Override protected void onMeasure(int widthSpec, int heightSpec) {
    int width = MeasureSpec.getSize(widthSpec);
    int height = MeasureSpec.getSize(heightSpec);
    boolean sideBySide = width >= activity.dp(520) && height < activity.dp(440);
    setOrientation(sideBySide ? HORIZONTAL : VERTICAL);
    LayoutParams left = (LayoutParams) controls.getLayoutParams();
    LayoutParams right = (LayoutParams) results.getLayoutParams();
    if (sideBySide) {
      left.width = width / 2;
      left.height = -1;
      controls.setPaddingRelative(0, 0, activity.dp(14), 0);
      left.bottomMargin = 0;
      right.width = 0;
      right.height = -1;
    } else {
      // Keep list rows reachable when the keyboard opens or font scaling increases.
      int limit = Math.max(height / 3, Math.min(height * 3 / 5, height - activity.dp(88)));
      controls.measure(widthSpec, MeasureSpec.makeMeasureSpec(limit, MeasureSpec.AT_MOST));
      left.width = -1;
      left.height = controls.getMeasuredHeight();
      controls.setPaddingRelative(0, 0, 0, 0);
      left.bottomMargin = activity.dp(8);
      right.width = -1;
      right.height = 0;
    }
    super.onMeasure(widthSpec, heightSpec);
  }

  private CheckBox filter(String label, boolean checked) {
    CheckBox box = new CheckBox(activity);
    box.setText(label);
    box.setChecked(checked);
    box.setTextSize(14);
    box.setTextColor(activity.palette.onSurface);
    box.setMinHeight(activity.dp(48));
    box.setOnCheckedChangeListener((button, value) -> refresh());
    return box;
  }

  private void metric(LinearLayout summary, String title, int count, int accent) {
    LinearLayout column = new LinearLayout(activity);
    column.setOrientation(VERTICAL);
    column.setGravity(Gravity.CENTER);
    TextView value = text(activity, String.valueOf(count), 20,
        count > 0 ? accent : activity.palette.onSurfaceVariant);
    value.setGravity(Gravity.CENTER);
    emphasize(value, 700);
    column.addView(value);
    TextView caption = text(activity, title, 12, activity.palette.onSurfaceVariant);
    caption.setGravity(Gravity.CENTER);
    column.addView(caption);
    column.setContentDescription(title + " " + count);
    summary.addView(column, new LayoutParams(0, -2, 1));
  }

  void refresh() {
    ImportReview.Report report = activity.previewReport;
    if (report == null) return;
    visible.clear();
    for (ImportReview.Entry entry : report.entries) {
      if (!activity.onlyImportIssues.isChecked() || excluded(entry) || !entry.valid()
          || !entry.duplicate.isEmpty() || !entry.warnings.isEmpty()) visible.add(entry);
    }
    adapter.notifyDataSetChanged();
    int count = report.selected(activity.skipImportDuplicates.isChecked()).size();
    activity.importConfirm.setText(activity.getString(R.string.import_selected, count));
    activity.importConfirm.setEnabled(count > 0);
  }

  private static boolean excluded(ImportReview.Entry entry) {
    return "0".equals(entry.row.get("__include"));
  }

  private final class Entries extends BaseAdapter {
    public int getCount() { return visible.size(); }
    public ImportReview.Entry getItem(int item) { return visible.get(item); }
    public long getItemId(int item) { return item; }

    public View getView(int i, View recycled, ViewGroup parent) {
      EntryRow row = recycled instanceof EntryRow reused ? reused : new EntryRow(activity);
      row.bind(getItem(i));
      return row;
    }
  }

  private static final class EntryRow extends LinearLayout {
    private final TextView status, location, title, note;
    private final MainActivity activity;

    EntryRow(MainActivity activity) {
      super(activity);
      this.activity = activity;
      setOrientation(VERTICAL);
      setBackground(clickable(activity, card(activity)));
      setPadding(activity.dp(14), activity.dp(12), activity.dp(14), activity.dp(12));
      Colors colors = activity.palette;
      LinearLayout header = new LinearLayout(activity);
      header.setGravity(Gravity.CENTER_VERTICAL);
      status = text(activity, "", 12, colors.primary);
      emphasize(status, 600);
      status.setPadding(activity.dp(8), activity.dp(3), activity.dp(8), activity.dp(3));
      header.addView(status);
      location = text(activity, "", 12, colors.onSurfaceVariant);
      location.setPaddingRelative(activity.dp(8), 0, 0, 0);
      location.setSingleLine();
      location.setEllipsize(TextUtils.TruncateAt.MIDDLE);
      header.addView(location, new LayoutParams(0, -2, 1));
      header.addView(decorativeIcon(activity, R.drawable.ic_chevron_end, colors.onSurfaceVariant));
      addView(header);
      title = text(activity, "", 15, colors.onSurface);
      title.setMaxLines(2);
      title.setEllipsize(TextUtils.TruncateAt.END);
      title.setPadding(0, activity.dp(6), 0, 0);
      addView(title);
      note = text(activity, "", 13, colors.onSurfaceVariant);
      note.setMaxLines(2);
      note.setEllipsize(TextUtils.TruncateAt.END);
      note.setPadding(0, activity.dp(4), 0, 0);
      addView(note);
    }

    void bind(ImportReview.Entry entry) {
      Colors colors = activity.palette;
      boolean issue = !entry.duplicate.isEmpty() || !entry.warnings.isEmpty();
      int accent = excluded(entry) ? colors.onSurfaceVariant : !entry.valid() ? colors.incorrect
          : issue ? colors.warning : colors.correct;
      status.setText(excluded(entry) ? "已排除" : entry.status());
      status.setTextColor(accent);
      status.setBackground(surface(activity, mix(colors.surfaceLowest, accent, .12f), 7));
      location.setText(entry.location());
      String stem = entry.row.getOrDefault("题干", "");
      title.setText(stem.isEmpty() ? "（缺少题干）" : ImageTags.summary(stem));
      note.setText(!entry.valid() ? entry.errors.get(0) : !entry.duplicate.isEmpty() ? entry.duplicate
          : !entry.warnings.isEmpty() ? entry.warnings.get(0) : entry.row.get("题型"));
      note.setTextColor(issue || !entry.valid() ? accent : colors.onSurfaceVariant);
    }
  }
}
