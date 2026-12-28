package com.pickq;

import static com.pickq.MaterialComponents.*;

import android.app.AlertDialog;
import android.graphics.drawable.InsetDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

/** Personal annotations live with the question, independently of any practice round. */
final class Notebook {
  static final String[] FILTERS = {"全部记录", "收藏", "有笔记", "不确定", "重点", "有争议"};
  private final MainActivity a;

  Notebook(MainActivity activity) {
    a = activity;
  }

  static boolean matches(JSONObject q, String filter) {
    boolean starred = q.optBoolean("starred");
    boolean noted = !q.optString("note").isEmpty();
    String mark = q.optString("mark");
    return switch (filter) {
      case "全部记录" -> starred || noted || !mark.isEmpty();
      case "收藏" -> starred;
      case "有笔记" -> noted;
      default -> filter.equals(mark);
    };
  }

  private void style(ImageButton button, int icon, boolean active, String description) {
    button.setImageDrawable(symbol(a, icon, active ? a.palette.primary : a.palette.onSurfaceVariant));
    button.setBackground(new InsetDrawable(ExpressiveTheme.clickable(a, ExpressiveTheme.surface(
        a, active ? a.palette.primaryContainer : a.palette.surfaceLow, 13)), a.dp(5)));
    button.setContentDescription(description);
    button.setTooltipText(description);
    button.setSelected(active);
  }

  LinearLayout actions(JSONObject q, Runnable changed) {
    LinearLayout row = new LinearLayout(a);
    ImageButton star = iconButton(a, R.drawable.ic_star, "收藏", () -> {});
    ImageButton flag = iconButton(a, R.drawable.ic_flag, "标记", () -> {});
    ImageButton note = iconButton(a, R.drawable.ic_note, "笔记", () -> {});
    row.addView(star);
    row.addView(flag);
    row.addView(note);
    Runnable refresh = () -> {
      boolean favorite = q.optBoolean("starred");
      String mark = q.optString("mark");
      boolean noted = !q.optString("note").isEmpty();
      style(star, R.drawable.ic_star, favorite, favorite ? "取消收藏" : "收藏本题");
      style(flag, R.drawable.ic_flag, !mark.isEmpty(), mark.isEmpty() ? "标记本题" : "标记为" + mark);
      style(note, R.drawable.ic_note, noted, noted ? "查看或编辑笔记" : "添加笔记");
      if (changed != null) changed.run();
    };
    star.setOnClickListener(v -> {
      a.put(q, "starred", q.optBoolean("starred") ? null : Boolean.TRUE);
      a.saveWhenIdle();
      refresh.run();
    });
    flag.setOnClickListener(v -> {
      String[] options = {"无标记", StudyPlan.MARKS[0], StudyPlan.MARKS[1], StudyPlan.MARKS[2]};
      int selected = java.util.Arrays.asList(StudyPlan.MARKS).indexOf(q.optString("mark")) + 1;
      new AlertDialog.Builder(a).setTitle("标记本题")
          .setSingleChoiceItems(options, selected, (d, which) -> {
            a.put(q, "mark", which == 0 ? null : options[which]);
            if (which == 1 && selected != which && q.has("reviewDue")) {
              a.put(q, "reviewDue", StudyPlan.today());
              a.put(q, "reviewStage", 0);
            }
            a.saveWhenIdle();
            refresh.run();
            d.dismiss();
          }).setNegativeButton("取消", null).show();
    });
    note.setOnClickListener(v -> {
      LinearLayout box = a.settingsContent();
      EditText input = field(a, "写下解题思路、易错点或疑问");
      input.setContentDescription("笔记内容");
      input.setGravity(Gravity.START | Gravity.TOP);
      input.setMinLines(4);
      input.setMaxLines(10);
      input.setSingleLine(false);
      input.setText(q.optString("note"));
      input.setSelection(input.length());
      box.addView(input);
      box.addView(text(a, "清空内容并保存可删除笔记。", 13, a.palette.onSurfaceVariant), rowLayout(a, 8));
      new AlertDialog.Builder(a).setTitle("个人笔记").setView(box)
          .setNegativeButton("取消", null)
          .setPositiveButton("保存", (d, which) -> {
            String value = input.getText().toString().trim();
            a.put(q, "note", value.isEmpty() ? null : value);
            a.saveWhenIdle();
            refresh.run();
          }).show();
    });
    refresh.run();
    return row;
  }

  void detail(LinearLayout box, JSONObject q) {
    TextView note = text(a, "", 15, a.palette.onSurface);
    note.setTextIsSelectable(true);
    note.setPadding(a.dp(12), a.dp(10), a.dp(12), a.dp(10));
    note.setBackground(ExpressiveTheme.surface(a, a.palette.surfaceLow, 12));
    box.addView(actions(q, () -> {
      String value = q.optString("note");
      note.setVisibility(value.isEmpty() ? View.GONE : View.VISIBLE);
      note.setText(value);
    }));
    box.addView(note);
  }

  void show() {
    LinearLayout box = a.settingsContent();
    HorizontalScrollView scroll = new HorizontalScrollView(a);
    scroll.setHorizontalScrollBarEnabled(false);
    LinearLayout filters = new LinearLayout(a);
    scroll.addView(filters);
    box.addView(scroll);
    ListView list = new ListView(a);
    list.setDivider(null);
    list.setDividerHeight(a.dp(6));
    box.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));
    TextView empty = text(a, "暂无记录\n在练习页点星标、旗帜或笔记即可添加。", 15, a.palette.onSurfaceVariant);
    empty.setGravity(Gravity.CENTER);
    box.addView(empty, new LinearLayout.LayoutParams(-1, 0, 1));
    list.setEmptyView(empty);
    List<JSONObject> matches = new ArrayList<>();
    ArrayAdapter<JSONObject> adapter = new ArrayAdapter<>(a, android.R.layout.simple_list_item_1, matches) {
      @Override public View getView(int position, View recycled, ViewGroup parent) {
        JSONObject q = getItem(position);
        LinearLayout item = new LinearLayout(a);
        item.setOrientation(LinearLayout.VERTICAL);
        item.setBackground(ExpressiveTheme.surface(a, a.palette.surfaceLow, 14));
        item.setPadding(a.dp(12), a.dp(12), a.dp(12), a.dp(12));
        List<String> tags = new ArrayList<>();
        if (q.optBoolean("starred")) tags.add("已收藏");
        if (!q.optString("mark").isEmpty()) tags.add(q.optString("mark"));
        if (!q.optString("note").isEmpty()) tags.add("笔记");
        if (CutQuestions.contains(q)) tags.add("已斩");
        item.addView(text(a, TextUtils.join("  ·  ", tags), 13, a.palette.primary));
        item.addView(line(ImageTags.summary(q.optString("title")), 16, a.palette.onSurface), rowLayout(a, 4));
        if (!q.optString("note").isEmpty())
          item.addView(line(q.optString("note"), 14, a.palette.onSurfaceVariant), rowLayout(a, 4));
        return item;
      }
    };
    list.setAdapter(adapter);
    AlertDialog dialog = new AlertDialog.Builder(a).setTitle("收藏与笔记").setView(box)
        .setNegativeButton("关闭", null).setPositiveButton("练习本组", null).create();
    int[] selected = {0};
    Runnable refresh = () -> {
      matches.clear();
      JSONArray questions = a.bank.optJSONArray("questions");
      int count = 0;
      for (int i = 0; i < questions.length(); i++) {
        JSONObject q = questions.optJSONObject(i);
        if (!matches(q, FILTERS[selected[0]])) continue;
        matches.add(q);
        if (!CutQuestions.contains(q)) count++;
      }
      for (int i = 0; i < filters.getChildCount(); i++) {
        Button b = (Button) filters.getChildAt(i);
        boolean current = i == selected[0];
        b.setSelected(current);
        b.setTextColor(current ? a.palette.primary : a.palette.onSurfaceVariant);
        b.setBackground(ExpressiveTheme.surface(a, current ? a.palette.primaryContainer : a.palette.surfaceLow, 14));
      }
      adapter.notifyDataSetChanged();
      Button start = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
      start.setText(a.getString(R.string.practice_notebook, count));
      start.setEnabled(count > 0);
    };
    for (int i = 0; i < FILTERS.length; i++) {
      int index = i;
      Button b = a.button(FILTERS[i], () -> {
        selected[0] = index;
        refresh.run();
        list.setSelection(0);
      });
      LinearLayout.LayoutParams layout = new LinearLayout.LayoutParams(-2, a.dp(44));
      layout.setMarginEnd(a.dp(6));
      layout.bottomMargin = a.dp(12);
      filters.addView(b, layout);
    }
    list.setOnItemClickListener((parent, view, position, id) ->
        a.showMistake(matches.get(position), "题目详情").setOnDismissListener(d -> refresh.run()));
    dialog.show();
    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
      dialog.dismiss();
      StudySession.start(a, StudySession.NOTES, matches);
    });
    dialog.setOnDismissListener(d -> {
      if (a.screen.equals("bank") && !a.isDestroyed()) a.bankPage();
    });
    refresh.run();
  }

  private TextView line(String value, int size, int color) {
    TextView title = text(a, value, size, color);
    title.setMaxLines(2);
    title.setEllipsize(TextUtils.TruncateAt.END);
    return title;
  }
}
