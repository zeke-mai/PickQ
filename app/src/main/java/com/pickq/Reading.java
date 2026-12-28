package com.pickq;

import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.widget.*;

final class Reading {
  private static final String[] FONT = {"sans-serif", "serif", "monospace"};
  private final int[] choices = new int[3];
  private boolean warm;

  Reading(SharedPreferences prefs) {
    String data = prefs.getString("reading", "0000");
    if (!data.matches("[0-3][0-2][0-2][01]")) return;
    for (int i = 0; i < 3; i++) choices[i] = data.charAt(i) - '0';
    warm = data.endsWith("1");
  }

  int offset() {
    return new int[] {0, -2, 2, 4}[choices[0]];
  }

  float spacing() {
    return choices[1] * .16f;
  }

  String family() {
    return FONT[choices[2]];
  }

  void apply(TextView view, int size) {
    view.setTextSize(size + offset());
    if (choices[2] != 0) view.setTypeface(Typeface.create(family(), Typeface.NORMAL));
    view.setLineSpacing(view.getLineSpacingExtra(), view.getLineSpacingMultiplier() + spacing());
  }

  static void show(MainActivity a) {
    Reading draft = new Reading(a.prefs);
    LinearLayout box = a.settingsContent();
    TextView sample = MaterialComponents.text(a, "下列哪项描述正确？\nA  阅读示例  123 · ABC", 17, a.palette.onSurface);
    sample.setPadding(a.dp(16), a.dp(16), a.dp(16), a.dp(16));
    box.addView(sample);
    Runnable update = () -> {
      sample.setTypeface(Typeface.create(draft.family(), Typeface.NORMAL));
      sample.setLineSpacing(a.dp(3), 1.08f);
      draft.apply(sample, 17);
      sample.setBackground(ExpressiveTheme.surface(a,
          new ExpressiveTheme.Colors(a.paletteChoice, a.darkMode, draft.warm).surfaceLowest, 16));
    };
    update.run();
    String[] titles = {"字号", "行距", "字体"};
    String[][] values = {{"标准", "小", "大", "特大"}, {"标准", "宽松", "加宽"}, {"系统默认", "衬线体", "等宽体"}};
    for (int i = 0; i < 3; i++) {
      int j = i;
      Button row = a.button(titles[j] + " · " + values[j][draft.choices[j]], () -> {});
      row.setOnClickListener(v -> new AlertDialog.Builder(a).setTitle(titles[j])
          .setSingleChoiceItems(values[j], draft.choices[j], (d, which) -> {
            draft.choices[j] = which;
            String label = titles[j] + " · " + values[j][which];
            row.setText(label);
            update.run();
            d.dismiss();
          }).show());
      a.settingsRow(box, row, a.palette.onSurface, a.palette.surfaceLow);
    }
    Switch tint = new Switch(a);
    tint.setText("护眼模式 · 暖色背景");
    tint.setChecked(draft.warm);
    tint.setOnCheckedChangeListener((v, checked) -> { draft.warm = checked; update.run(); });
    a.settingsRow(box, tint, a.palette.onSurface, a.palette.surfaceLow);
    box.addView(MaterialComponents.text(a, "字号与行距适用于题干、选项和解析。中文字体效果取决于系统字库。",
        13, a.palette.onSurfaceVariant), MaterialComponents.rowLayout(a, 10));
    AlertDialog dialog = a.settingsDialog("阅读设置", box, "保存", (d, w) -> {
      int[] x = draft.choices;
      a.prefs.edit().putString("reading", "" + x[0] + x[1] + x[2] + (draft.warm ? "1" : "0")).apply();
      a.applyPalette(a.paletteChoice);
      a.home();
    });
    dialog.setButton(AlertDialog.BUTTON_NEGATIVE, "取消", (d, w) -> {});
    dialog.show();
  }

  boolean warm() { return warm; }
}
