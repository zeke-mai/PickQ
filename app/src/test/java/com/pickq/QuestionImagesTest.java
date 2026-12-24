package com.pickq;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.BitmapDrawable;
import android.os.Looper;
import android.text.Spanned;
import android.text.style.ImageSpan;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLConnection;
import java.net.URLStreamHandler;
import java.nio.file.Files;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.*;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class QuestionImagesTest {
  private static final String IMAGE_URL = "https://example.invalid/image.png?id=1&size=2";
  private static final String TAG = "<img href=\"https://example.invalid/image.png?id=1&amp;size=2\" alt=\"示意图\">";
  @Rule public TemporaryFolder files = new TemporaryFolder();
  private final ArrayDeque<Runnable> network = new ArrayDeque<>();
  private ActivityController<MainActivity> controller;
  private MainActivity activity;

  @Before public void setUp() {
    RuntimeEnvironment.getApplication().getSharedPreferences("settings", 0)
        .edit().putBoolean("updates", false).commit();
    controller = Robolectric.buildActivity(MainActivity.class).setup().visible();
    activity = controller.get();
  }

  @After public void tearDown() {
    controller.pause().stop().destroy();
  }

  private QuestionImageStore install(QuestionImageStore.Download download) {
    QuestionImageStore store = new QuestionImageStore(files.getRoot(), download);
    activity.questionImages = new QuestionImages(store, Runnable::run, network::add);
    return store;
  }

  private static void png(File file, int color) throws IOException {
    Bitmap bitmap = Bitmap.createBitmap(800, 400, Bitmap.Config.ARGB_8888);
    bitmap.eraseColor(color);
    try (FileOutputStream out = new FileOutputStream(file)) {
      assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, out));
    }
    bitmap.recycle();
  }

  private void layout(View view, int width) {
    if (view.getLayoutParams() == null)
      view.setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
          ViewGroup.LayoutParams.WRAP_CONTENT));
    for (int i = 0; i < 3; i++) {
      shadowOf(Looper.getMainLooper()).idle();
      view.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
          View.MeasureSpec.makeMeasureSpec(1600, View.MeasureSpec.AT_MOST));
      view.layout(0, 0, width, view.getMeasuredHeight());
    }
  }

  private static ImageSpan[] images(TextView view) {
    CharSequence text = view.getText();
    return text instanceof Spanned spanned
        ? spanned.getSpans(0, text.length(), ImageSpan.class) : new ImageSpan[0];
  }

  private static int pixel(TextView view) {
    assertEquals(1, images(view).length);
    return ((BitmapDrawable) images(view)[0].getDrawable()).getBitmap().getPixel(0, 0);
  }

  private void collect(View view, List<TextView> found) {
    if (view instanceof TextView text && images(text).length > 0) found.add(text);
    if (view instanceof ViewGroup group)
      for (int i = 0; i < group.getChildCount(); i++) collect(group.getChildAt(i), found);
  }

  @Test public void extractsOnlyImageAttributesAndKeepsLiteralText() {
    String text = "x < 2 " + TAG + "\\<IMG data-href='other' HREF = '//host.invalid/b' />"
        + "\n&lt;img src=&quot;https://host.invalid/c&quot;&gt;<img href=http://host.invalid/d.png/>"
        + "<img src='fallback' href='preferred'></img><b>文字</b>";
    List<ImageTags.Tag> tags = ImageTags.find(text);
    assertEquals(5, tags.size());
    assertEquals(IMAGE_URL, tags.get(0).url);
    assertEquals("https://host.invalid/b", tags.get(1).url);
    assertEquals("https://host.invalid/c", tags.get(2).url);
    assertEquals("http://host.invalid/d.png", tags.get(3).url);
    assertEquals("preferred", tags.get(4).url);
    assertEquals("x < 2 [示意图][图片]\n[图片][图片][图片]<b>文字</b>", ImageTags.summary(text));
    assertEquals("", ImageTags.find("<img data-src='wrong' title=' href=wrong'>").get(0).url);
    assertEquals("x < y > 0", ImageTags.summary("x < y > 0"));
  }

  @Test public void diskSurvivesRestartOfflineAndNonImageResponsesUntilValidRefresh() throws Exception {
    install((url, target) -> png(target, Color.RED));
    TextView first = activity.questionLabel(TAG, 16);
    assertTrue(first.getText().toString().contains("加载中"));
    network.remove().run();
    layout(first, 340);
    assertEquals(Color.RED, pixel(first));

    QuestionImageStore store = install((url, target) -> { throw new IOException("offline"); });
    TextView offline = activity.questionLabel(TAG, 16);
    layout(offline, 340);
    assertEquals(Color.RED, pixel(offline)); // no dependency on the network timeout
    network.remove().run();
    layout(offline, 340);
    assertEquals(Color.RED, pixel(offline));
    assertNull(store.read(IMAGE_URL + "&other=1"));

    install((url, target) -> Files.write(target.toPath(), "<html>expired</html>".getBytes()));
    TextView expired = activity.questionLabel(TAG, 16);
    network.remove().run();
    layout(expired, 340);
    assertEquals(Color.RED, pixel(expired));
    assertEquals(Color.RED, store.read(IMAGE_URL).getPixel(0, 0));
    assertEquals(1, files.getRoot().list().length);

    install((url, target) -> png(target, Color.BLUE));
    TextView fresh = activity.questionLabel(TAG, 16);
    network.remove().run();
    layout(fresh, 340);
    assertEquals(Color.BLUE, pixel(fresh));
    assertEquals(Color.BLUE, store.read(IMAGE_URL).getPixel(0, 0));
    assertEquals(1, files.getRoot().list().length);
  }

  @Test public void oneRequestForRepeatedImagesAndShuffledOptionStillGradesCorrectly() throws Exception {
    install((url, target) -> {
      assertEquals(IMAGE_URL, url);
      png(target, Color.GREEN);
    });
    String stem = "判断" + TAG + "和" + TAG + "是否相同";
    JSONObject q = new JSONObject().put("id", "q").put("title", stem).put("type", "多选题")
        .put("options", new JSONObject().put("A", "甲").put("B", TAG).put("C", "丙"))
        .put("answer", "AB").put("explanation", "如图" + TAG + "得 $$x=1$$");
    ByteArrayOutputStream workbook = new ByteArrayOutputStream();
    BankWorkbook.write(workbook, new JSONArray().put(q));
    List<Map<String, String>> rows = ExcelImporter.readForPreview(new ByteArrayInputStream(workbook.toByteArray()));
    JSONObject imported = activity.importedQuestion(ImportReview.analyze(rows).selected(true).get(0).row);
    activity.bank = new JSONObject().put("name", "题库").put("id", "test")
        .put("questions", new JSONArray().put(imported));
    activity.startPractice(false);
    activity.orders.put(activity.id(imported), Arrays.asList("B", "A", "C"));
    activity.practice();
    assertEquals(1, network.size());
    network.remove().run();
    layout(activity.root, 520);
    View page = activity.practicePages.get(0).view;
    List<TextView> found = new ArrayList<>();
    collect(page, found);
    assertEquals(2, found.size());
    TextView title = found.get(0);
    assertEquals(2, images(title).length);
    assertEquals("1. 判断和是否相同", title.getText().toString().replace("\ufffc", "").replace("\n", ""));
    int width = images(title)[0].getDrawable().getBounds().width();
    assertTrue(width <= title.getWidth());
    layout(activity.root, 340);
    assertTrue(images(title)[0].getDrawable().getBounds().width() < width);
    Button choice = page.findViewWithTag("B");
    assertEquals(Color.GREEN, pixel(choice));
    assertTrue(choice.getHeight() >= images(choice)[0].getDrawable().getBounds().height()
        + choice.getPaddingTop() + choice.getPaddingBottom());
    assertEquals("A，[示意图]", choice.getContentDescription());
    choice.performClick();
    assertEquals("B", activity.draft);
    assertEquals(Color.GREEN, pixel(choice));
    page.findViewWithTag("A").performClick();
    activity.submit(imported);
    layout(activity.root, 340);
    assertTrue(imported.getBoolean("right"));
    assertEquals(stem, imported.getString("title"));
    assertEquals(TAG, imported.getJSONObject("options").getString("B"));
    found.clear();
    collect(activity.practicePages.get(0).view, found);
    assertEquals(3, found.size()); // stem, option and the image beside the KaTeX explanation
    assertTrue(network.isEmpty());
  }

  @Test public void cachedImageOnANewOptionResizesItsButtonAfterFirstLayout() throws Exception {
    install((url, target) -> png(target, Color.BLUE));
    activity.questionLabel(TAG, 16);
    network.remove().run();
    shadowOf(Looper.getMainLooper()).idle();
    JSONObject q = new JSONObject().put("id", "q").put("title", "选出正确图像").put("type", "单选题")
        .put("options", new JSONObject().put("A", TAG).put("B", "乙")).put("answer", "A");
    activity.bank = new JSONObject().put("name", "题库").put("id", "test")
        .put("questions", new JSONArray().put(q));
    activity.startPractice(false);
    layout(activity.root, 540);
    Button option = activity.practicePages.get(0).view.findViewWithTag("A");
    assertEquals(Color.BLUE, pixel(option));
    assertTrue(option.getHeight() >= option.getLayout().getHeight()
        + option.getPaddingTop() + option.getPaddingBottom());
    assertTrue(network.isEmpty());
  }

  @Test public void failedFirstLoadDoesNotDiscardSurroundingTextAndCanBeRetried() {
    install((url, target) -> { throw new IOException("404"); });
    TextView view = activity.questionLabel("前" + TAG + "后", 16);
    network.remove().run();
    layout(view, 340);
    assertEquals("前[示意图加载失败]后", view.getText().toString());
    assertEquals(0, files.getRoot().list().length);
    QuestionText.bind(activity, view, TAG, 0);
    assertEquals(1, network.size());
    QuestionText.bind(activity, view, "新题目", 0);
    network.remove().run();
    layout(view, 340);
    assertEquals("新题目", view.getText().toString());
    assertNull(view.getContentDescription());
  }

  @Test public void rejectsNonWebSchemesCredentialsAndLocalAddresses() {
    for (String url : Arrays.asList("file:///etc/hosts", "content://example.invalid/x",
        "https://user:secret@example.invalid/x", "http://127.0.0.1/a", "http://192.168.1.1/a",
        "http://[::1]/a", "http://169.254.169.254/a")) {
      assertThrows(IOException.class, () -> QuestionImageStore.download(url, new File(files.getRoot(), "bad")));
    }
    assertEquals(0, files.getRoot().list().length);
  }

  @Test public void followsSafeRedirectsAndPreservesSavedCopyOnBadHttpResponses() throws Exception {
    File original = files.newFile();
    png(original, Color.MAGENTA);
    FakeConnection handler = new FakeConnection(Files.readAllBytes(original.toPath()));
    URL link = new URL(null, "https://203.0.113.1/start", handler);
    QuestionImageStore store = install((url, target) -> QuestionImageStore.download(link, target));
    assertEquals(Color.MAGENTA, store.refresh(IMAGE_URL).getPixel(0, 0));
    assertEquals(Arrays.asList("/start", "/image"), handler.paths);
    handler.length++;
    assertThrows(IOException.class, () -> store.refresh(IMAGE_URL));
    handler.length = 50_000_000;
    assertThrows(IOException.class, () -> store.refresh(IMAGE_URL));
    handler.length = -1;
    handler.status = 403;
    assertThrows(IOException.class, () -> store.refresh(IMAGE_URL));
    handler.status = 200;
    handler.location = "https://127.0.0.1/image";
    assertThrows(IOException.class, () -> store.refresh(IMAGE_URL));
    handler.location = "http://203.0.113.1/image";
    assertThrows(IOException.class, () -> store.refresh(IMAGE_URL));
    assertEquals(Color.MAGENTA, store.read(IMAGE_URL).getPixel(0, 0));
    assertEquals(0, files.getRoot().list((parent, name) -> name.endsWith(".part")).length);
  }

  private static final class FakeConnection extends URLStreamHandler {
    final byte[] data;
    final List<String> paths = new ArrayList<>();
    String location = "/image";
    int status = 200;
    long length;

    FakeConnection(byte[] data) {
      this.data = data;
      length = data.length;
    }

    @Override protected URLConnection openConnection(URL address) {
      paths.add(address.getPath());
      return new HttpURLConnection(address) {
        @Override public void connect() {}
        @Override public void disconnect() {}
        @Override public boolean usingProxy() { return false; }
        @Override public int getResponseCode() {
          assertFalse(getInstanceFollowRedirects());
          return address.getPath().equals("/start") ? 302 : status;
        }
        @Override public String getHeaderField(String name) {
          return "Location".equals(name) ? location : null;
        }
        @Override public long getContentLengthLong() { return length; }
        @Override public InputStream getInputStream() { return new ByteArrayInputStream(data); }
      };
    }
  }
}
