package com.pickq;

import android.content.Context;
import android.graphics.Bitmap;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.LruCache;
import java.io.File;
import java.io.IOException;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

/** Main-thread requests share downloads. Offline reads never wait for a network timeout. */
final class QuestionImages {
  interface Target {
    void show(String url, Bitmap bitmap);
  }

  private static final Executor DISK = Executors.newSingleThreadExecutor();
  private static final Executor NETWORK = Executors.newFixedThreadPool(2);
  private static final long FRESH_MS = 5 * 60_000L;

  private static final class Entry {
    final Bitmap bitmap;
    final long loadedAt = SystemClock.elapsedRealtime();

    Entry(Bitmap bitmap) {
      this.bitmap = bitmap;
    }
  }

  private final LruCache<String, Entry> memory = new LruCache<>(12 * 1024 * 1024) {
    @Override protected int sizeOf(String key, Entry entry) {
      return entry.bitmap.getAllocationByteCount();
    }
  };
  private final Map<String, List<WeakReference<Target>>> pending = new HashMap<>();
  private final Handler main = new Handler(Looper.getMainLooper());
  final QuestionImageStore store;
  private volatile int generation;
  private final Executor disk, network;

  QuestionImages(Context context) {
    this(new QuestionImageStore(new File(context.getNoBackupFilesDir(), "question-images"),
        QuestionImageStore::download), DISK, NETWORK);
  }

  QuestionImages(QuestionImageStore store, Executor disk, Executor network) {
    this.store = store;
    this.disk = disk;
    this.network = network;
  }

  void invalidate() {
    store.invalidate();
    generation++;
    pending.clear();
    memory.evictAll();
  }

  void load(String url, Target target) {
    int started = generation;
    Entry hit = memory.get(url);
    if (hit != null) target.show(url, hit.bitmap);
    List<WeakReference<Target>> listeners = pending.get(url);
    if (listeners != null) {
      listeners.add(new WeakReference<>(target));
      return;
    }
    if (hit != null && SystemClock.elapsedRealtime() - hit.loadedAt < FRESH_MS) return;
    listeners = new ArrayList<>();
    listeners.add(new WeakReference<>(target));
    pending.put(url, listeners);
    if (hit != null) {
      refresh(url, started);
      return;
    }
    disk.execute(() -> {
      try {
        Bitmap cached = store.read(url);
        if (cached != null) main.post(() -> publish(url, cached, false, started));
      } catch (RuntimeException ignored) {
        // A damaged file should not prevent a new download.
      }
      refresh(url, started);
    });
  }

  private void refresh(String url, int started) {
    network.execute(() -> {
      if (generation != started) return;
      try {
        Bitmap fresh = store.refresh(url);
        main.post(() -> publish(url, fresh, true, started));
      } catch (IOException | RuntimeException unavailable) {
        main.post(() -> publish(url, null, true, started));
      }
    });
  }

  private void publish(String url, Bitmap bitmap, boolean finished, int started) {
    if (generation != started) return;
    List<WeakReference<Target>> listeners = finished ? pending.remove(url) : pending.get(url);
    if (bitmap != null) memory.put(url, new Entry(bitmap));
    for (WeakReference<Target> listener : listeners) {
      Target target = listener.get();
      if (target != null) target.show(url, bitmap);
    }
  }
}
