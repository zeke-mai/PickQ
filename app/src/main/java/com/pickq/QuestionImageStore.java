package com.pickq;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/** Worker-thread only. A URL always points to the last successfully decoded download. */
final class QuestionImageStore {
  static final int MAX_BYTES = 8 * 1024 * 1024;
  private static final int MAX_PIXELS = 1_500_000;
  final File directory;
  private volatile int generation;
  private final Download download;

  interface Download {
    void write(String url, File target) throws IOException;
  }

  QuestionImageStore(File directory, Download download) {
    this.directory = directory;
    this.download = download;
  }

  File file(String url) {
    try {
      byte[] digest = MessageDigest.getInstance("SHA-256").digest(url.getBytes(StandardCharsets.UTF_8));
      StringBuilder key = new StringBuilder();
      for (byte b : digest) key.append(Integer.toHexString(0x100 | (b & 255)), 1, 3);
      return new File(directory, key + ".img");
    } catch (NoSuchAlgorithmException impossible) {
      throw new AssertionError(impossible);
    }
  }

  Bitmap read(String url) {
    File saved = file(url);
    return saved.isFile() ? decode(saved) : null;
  }

  Bitmap refresh(String url) throws IOException {
    int started = generation;
    Files.createDirectories(directory.toPath());
    File temp = File.createTempFile("image-", ".part", directory);
    try {
      download.write(url, temp);
      Bitmap bitmap = decode(temp);
      if (bitmap == null) throw new IOException("无法识别图片");
      synchronized (this) {
        if (generation != started) throw new IOException("缓存已更新");
        Files.move(temp.toPath(), file(url).toPath(),
            StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
      }
      return bitmap;
    } finally {
      temp.delete();
    }
  }

  synchronized void invalidate() {
    generation++;
  }

  static Bitmap decode(File file) {
    if (file.length() == 0 || file.length() > MAX_BYTES) return null;
    BitmapFactory.Options bounds = new BitmapFactory.Options();
    bounds.inJustDecodeBounds = true;
    BitmapFactory.decodeFile(file.getPath(), bounds);
    int w = bounds.outWidth, h = bounds.outHeight;
    if (w < 1 || h < 1) return null;
    int sample = 1;
    while (Math.max(w, h) / sample > 2048 || (long) (w / sample) * (h / sample) > MAX_PIXELS)
      sample *= 2;
    BitmapFactory.Options options = new BitmapFactory.Options();
    options.inSampleSize = sample;
    return BitmapFactory.decodeFile(file.getPath(), options);
  }

  static void download(String source, File target) throws IOException {
    download(new URL(source.replace(" ", "%20")), target);
  }

  static void download(URL url, File target) throws IOException {
    for (int redirect = 0; redirect <= 4; redirect++) {
      checkAddress(url);
      HttpURLConnection connection = (HttpURLConnection) url.openConnection();
      try {
        connection.setInstanceFollowRedirects(false);
        connection.setUseCaches(false);
        connection.setConnectTimeout(6000);
        connection.setReadTimeout(10000);
        connection.setRequestProperty("Accept", "image/*");
        connection.setRequestProperty("Accept-Encoding", "identity");
        connection.setRequestProperty("User-Agent", "PickQ");
        int status = connection.getResponseCode();
        if (status == 301 || status == 302 || status == 303 || status == 307 || status == 308) {
          String location = connection.getHeaderField("Location");
          if (location == null) throw new IOException("缺少跳转地址");
          URL next = new URL(url, location);
          if ("https".equals(url.getProtocol()) && !"https".equals(next.getProtocol()))
            throw new IOException("不支持降级跳转");
          url = next;
          continue;
        }
        if (status != HttpURLConnection.HTTP_OK) throw new IOException("HTTP " + status);
        long length = connection.getContentLengthLong();
        if (length == 0 || length > MAX_BYTES) throw new IOException("图片大小异常");
        try (InputStream in = connection.getInputStream();
            FileOutputStream out = new FileOutputStream(target)) {
          byte[] buffer = new byte[16384];
          int count = 0, n;
          while ((n = in.read(buffer)) != -1) {
            count += n;
            if (count > MAX_BYTES) throw new IOException("图片超过 8 MB");
            out.write(buffer, 0, n);
          }
          if (length >= 0 && length != count) throw new IOException("图片下载不完整");
        }
        return;
      } finally {
        connection.disconnect();
      }
    }
    throw new IOException("图片跳转次数过多");
  }

  // Imported workbooks are untrusted. Apply the same restrictions after every redirect.
  private static void checkAddress(URL url) throws IOException {
    if (!("https".equals(url.getProtocol()) || "http".equals(url.getProtocol()))
        || url.getUserInfo() != null || url.getHost().isEmpty() || url.toString().contains("\\"))
      throw new IOException("无效的图片链接");
    for (InetAddress address : InetAddress.getAllByName(url.getHost())) {
      byte[] bytes = address.getAddress();
      if (address.isAnyLocalAddress() || address.isLoopbackAddress() || address.isLinkLocalAddress()
          || address.isSiteLocalAddress() || address.isMulticastAddress()
          || (bytes.length == 16 && (bytes[0] & 0xfe) == 0xfc)
          || (bytes.length == 4 && (bytes[0] == 0 || (bytes[0] == 100 && (bytes[1] & 0xc0) == 64))))
        throw new IOException("仅支持公网图片地址");
    }
  }
}
