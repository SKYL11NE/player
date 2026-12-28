package com.skyline.player;

import android.Manifest;
import android.app.*;
import android.appwidget.*;
import android.content.*;
import android.graphics.*;
import android.media.MediaMetadata;
import android.media.session.*;
import android.os.IBinder;
import android.util.Base64;
import android.view.View;
import android.widget.RemoteViews;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.view.WindowManager;
import com.getcapacitor.*;
import com.getcapacitor.annotation.*;

public class MainActivity extends BridgeActivity {
  @Override
  public void onCreate(Bundle b) {
    registerPlugin(Music.class);
    super.onCreate(b);
    if (Build.VERSION.SDK_INT >= 28) {
      WindowManager.LayoutParams p = getWindow().getAttributes();
      p.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
      getWindow().setAttributes(p);
    }
    if (Build.VERSION.SDK_INT >= 30) getWindow().setDecorFitsSystemWindows(false);
    // отступ только снизу, под кнопками навигации; сверху приложение идёт до края
    View root = (View) findViewById(android.R.id.content).getParent();
    root.setOnApplyWindowInsetsListener((v, i) -> {
      v.setPadding(0, 0, 0, i.getSystemWindowInsetBottom());
      return i.consumeSystemWindowInsets();
    });
    hideStatusBar();
  }

  @Override
  public void onWindowFocusChanged(boolean focus) {
    super.onWindowFocusChanged(focus);
    if (focus) hideStatusBar();
  }

  private void hideStatusBar() {
    if (Build.VERSION.SDK_INT >= 30) {
      android.view.WindowInsetsController c = getWindow().getInsetsController();
      if (c == null) return;
      c.setSystemBarsBehavior(android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
      c.hide(android.view.WindowInsets.Type.statusBars());
    } else {
      getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
        | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }
  }

  @CapacitorPlugin(name = "Music", permissions = {
    @Permission(alias = "audio", strings = { Manifest.permission.READ_MEDIA_AUDIO }),
    @Permission(alias = "old", strings = { Manifest.permission.READ_EXTERNAL_STORAGE })
  })
  public static class Music extends Plugin {
    private String alias() { return Build.VERSION.SDK_INT >= 33 ? "audio" : "old"; }

    @PluginMethod
    public void scan(PluginCall call) {
      if (getPermissionState(alias()) != PermissionState.GRANTED) requestPermissionForAlias(alias(), call, "done");
      else query(call);
    }

    static Music live;
    static String title = "Skyline Player", artist = "";
    static boolean playing;
    static long pos, dur;
    static Bitmap art;

    @Override public void load() { live = this; }

    static void send(String cmd, double at) {
      if (live == null) return;
      JSObject o = new JSObject();
      o.put("cmd", cmd);
      o.put("pos", at);
      live.notifyListeners("cmd", o);
    }

    @PluginMethod
    public void insets(PluginCall call) {
      getActivity().runOnUiThread(() -> {
        android.view.WindowInsets i = getActivity().getWindow().getDecorView().getRootWindowInsets();
        float d = getContext().getResources().getDisplayMetrics().density;
        JSObject o = new JSObject();
        o.put("top", i == null ? 0 : i.getStableInsetTop() / d);
        o.put("bottom", i == null ? 0 : i.getStableInsetBottom() / d);
        call.resolve(o);
      });
    }

    @PluginMethod
    public void color(PluginCall call) {
      final int c = Color.parseColor(call.getString("c", "#000000"));
      getActivity().runOnUiThread(() -> {
        android.view.Window w = getActivity().getWindow();
        w.setStatusBarColor(c);
        w.setNavigationBarColor(c);
        w.getDecorView().setBackgroundColor(c);
      });
      call.resolve();
    }

    @PluginMethod
    public void update(PluginCall call) {
      title = call.getString("title", "");
      artist = call.getString("artist", "");
      playing = call.getBoolean("playing", false);
      pos = (long) (call.getDouble("pos", 0.0) * 1000);
      dur = (long) (call.getDouble("dur", 0.0) * 1000);
      byte[] a = Base64.decode(call.getString("art", ""), Base64.DEFAULT);
      art = a.length > 0 ? BitmapFactory.decodeByteArray(a, 0, a.length) : null;
      Intent i = new Intent(getContext(), Player.class);
      try {
        if (Build.VERSION.SDK_INT >= 26) getContext().startForegroundService(i);
        else getContext().startService(i);
      } catch (Exception e) { }
      call.resolve();
    }

    @PermissionCallback
    private void done(PluginCall call) {
      if (getPermissionState(alias()) == PermissionState.GRANTED) query(call);
      else call.reject("denied");
    }

    private void query(PluginCall call) {
      Uri base = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI;
      String[] cols = { "_id", "_display_name", "_size", "title", "artist" };
      JSArray items = new JSArray();
      try (Cursor c = getContext().getContentResolver().query(base, cols, "is_music != 0", null, "title")) {
        while (c != null && c.moveToNext()) {
          JSObject o = new JSObject();
          o.put("src", ContentUris.withAppendedId(base, c.getLong(0)).toString());
          o.put("name", c.getString(1));
          o.put("size", c.getLong(2));
          o.put("title", c.getString(3));
          o.put("artist", c.getString(4));
          items.put(o);
        }
      }
      JSObject res = new JSObject();
      res.put("items", items);
      call.resolve(res);
    }
  }

  static PendingIntent action(Context c, String cmd, boolean live) {
    int f = PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT;
    if (live && cmd != null) return PendingIntent.getService(c, cmd.hashCode(), new Intent(c, Player.class).setAction(cmd), f);
    return PendingIntent.getActivity(c, 0, new Intent(c, MainActivity.class), f);
  }

  public static class Player extends Service {
    MediaSession session;
    static boolean running;

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public void onCreate() {
      running = true;
      session = new MediaSession(this, "skyline");
      session.setCallback(new MediaSession.Callback() {
        @Override public void onPlay() { Music.send("play", 0); }
        @Override public void onPause() { Music.send("pause", 0); }
        @Override public void onSkipToNext() { Music.send("next", 0); }
        @Override public void onSkipToPrevious() { Music.send("prev", 0); }
        @Override public void onSeekTo(long p) { Music.send("seek", p / 1000.0); }
      });
      session.setActive(true);
      if (Build.VERSION.SDK_INT >= 26) getSystemService(NotificationManager.class)
        .createNotificationChannel(new NotificationChannel("play", "Player", NotificationManager.IMPORTANCE_LOW));
    }

    private Notification.Action button(int icon, String cmd) {
      return new Notification.Action.Builder(icon, cmd, action(this, cmd, true)).build();
    }

    @Override public int onStartCommand(Intent i, int flags, int id) {
      if (i != null && i.getAction() != null) { Music.send(i.getAction(), 0); return START_NOT_STICKY; }
      session.setMetadata(new MediaMetadata.Builder()
        .putString(MediaMetadata.METADATA_KEY_TITLE, Music.title)
        .putString(MediaMetadata.METADATA_KEY_ARTIST, Music.artist)
        .putLong(MediaMetadata.METADATA_KEY_DURATION, Music.dur)
        .putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, Music.art).build());
      session.setPlaybackState(new PlaybackState.Builder()
        .setActions(PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE | PlaybackState.ACTION_PLAY_PAUSE
          | PlaybackState.ACTION_SKIP_TO_NEXT | PlaybackState.ACTION_SKIP_TO_PREVIOUS | PlaybackState.ACTION_SEEK_TO)
        .setState(Music.playing ? PlaybackState.STATE_PLAYING : PlaybackState.STATE_PAUSED, Music.pos, Music.playing ? 1f : 0f).build());
      Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, "play") : new Notification.Builder(this);
      startForeground(1, b.setSmallIcon(android.R.drawable.ic_media_play)
        .setContentTitle(Music.title).setContentText(Music.artist).setLargeIcon(Music.art)
        .setContentIntent(action(this, null, false)).setVisibility(Notification.VISIBILITY_PUBLIC)
        .addAction(button(android.R.drawable.ic_media_previous, "prev"))
        .addAction(button(Music.playing ? android.R.drawable.ic_media_pause : android.R.drawable.ic_media_play, "toggle"))
        .addAction(button(android.R.drawable.ic_media_next, "next"))
        .setStyle(new Notification.MediaStyle().setMediaSession(session.getSessionToken()).setShowActionsInCompactView(0, 1, 2))
        .build());
      widgets(this);
      return START_NOT_STICKY;
    }

    @Override public void onTaskRemoved(Intent i) { stopSelf(); }

    @Override public void onDestroy() {
      running = false;
      Music.playing = false;
      session.release();
      widgets(this);
    }
  }

  static void widgets(Context c) {
    AppWidgetManager m = AppWidgetManager.getInstance(c);
    for (Widget w : new Widget[] { new Square(), new Wide(), new Small() }) {
      int[] ids = m.getAppWidgetIds(new ComponentName(c, w.getClass()));
      if (ids.length > 0) w.onUpdate(c, m, ids);
    }
  }

  public static class Widget extends AppWidgetProvider {
    String layout() { return "square"; }

    private int id(Context c, String type, String name) { return c.getResources().getIdentifier(name, type, c.getPackageName()); }

    @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
      RemoteViews v = new RemoteViews(c.getPackageName(), id(c, "layout", "w_" + layout()));
      v.setTextViewText(id(c, "id", "title"), Music.title);
      v.setTextViewText(id(c, "id", "artist"), Music.artist);
      if (Music.art != null) v.setImageViewBitmap(id(c, "id", "art"), Music.art);
      v.setImageViewResource(id(c, "id", "toggle"), Music.playing ? android.R.drawable.ic_media_pause : android.R.drawable.ic_media_play);
      for (String cmd : new String[] { "prev", "toggle", "next" })
        v.setOnClickPendingIntent(id(c, "id", cmd), action(c, cmd, Player.running));
      v.setOnClickPendingIntent(id(c, "id", "root"), action(c, null, false));
      m.updateAppWidget(ids, v);
    }
  }
  public static class Square extends Widget { }
  public static class Wide extends Widget { @Override String layout() { return "wide"; } }
  public static class Small extends Widget { @Override String layout() { return "small"; } }
}
