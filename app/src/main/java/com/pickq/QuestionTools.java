package com.pickq;

import android.app.AlertDialog;
import android.text.Editable;
import android.text.TextWatcher;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.json.JSONObject;

final class QuestionTools {
  private final MainActivity activity;

  QuestionTools(MainActivity activity) {
    this.activity = activity;
  }

  void search() {
    LinearLayout content = activity.settingsContent();
    EditText input = MaterialComponents.field(activity, "输入题干关键词或题号");
    input.setSingleLine(true);
    input.setCompoundDrawablesRelativeWithIntrinsicBounds(
        MaterialComponents.symbol(activity, R.drawable.ic_search, activity.palette.onSurfaceVariant),
        null, null, null);
    input.setCompoundDrawablePadding(activity.dp(8));
    content.addView(input);
    ListView list = new ListView(activity);
    int maxHeight = activity.getResources().getConfiguration().screenHeightDp / 2;
    list.setDivider(new android.graphics.drawable.ColorDrawable(activity.palette.hairline));
    list.setDividerHeight(activity.dp(1));
    content.addView(list, new LinearLayout.LayoutParams(-1, activity.dp(maxHeight)));
    List<Integer> results = new ArrayList<>();
    List<String> titles = new ArrayList<>();
    for (JSONObject question : activity.questions)
      titles.add(searchKey(ImageTags.summary(question.optString("title"))));
    ArrayAdapter<String> adapter = new ArrayAdapter<>(activity, android.R.layout.simple_list_item_1);
    list.setAdapter(adapter);
    AlertDialog dialog = new AlertDialog.Builder(activity)
        .setTitle("搜索试题").setView(content).setNegativeButton("关闭", null).create();
    Runnable filter = () -> {
      String query = searchKey(input.getText().toString());
      results.clear();
      adapter.setNotifyOnChange(false);
      adapter.clear();
      for (int i = 0; i < titles.size(); i++) {
        if (!titles.get(i).contains(query) && !query.equals(String.valueOf(i + 1))) continue;
        results.add(i);
        adapter.add(line(i, activity.questions.get(i)));
      }
      if (results.isEmpty()) adapter.add("未找到试题");
      adapter.notifyDataSetChanged();
      list.setSelection(0);
    };
    input.addTextChangedListener(new TextWatcher() {
      public void beforeTextChanged(CharSequence text, int start, int count, int after) {}
      public void onTextChanged(CharSequence text, int start, int before, int count) { filter.run(); }
      public void afterTextChanged(Editable text) {}
    });
    list.setOnItemClickListener((parent, view, position, id) -> {
      if (results.isEmpty()) return;
      dialog.dismiss();
      activity.jumpToQuestion(results.get(position));
    });
    filter.run();
    dialog.show();
  }

  private static String searchKey(String value) {
    return ImportReview.normal(value).toLowerCase(Locale.ROOT);
  }

  private static String line(int index, JSONObject q) {
    return (index + 1) + ". [" + q.optString("type") + "] " + ImageTags.summary(q.optString("title"));
  }
}
