package com.skyline.player;

import android.Manifest;
import android.content.ContentUris;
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
}
