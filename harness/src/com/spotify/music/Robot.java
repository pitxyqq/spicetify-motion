package com.spotify.music;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.AdapterView;
import android.widget.EditText;
import android.widget.TextView;
import java.io.ByteArrayOutputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

/**
 * Lets the test script open Spicetify's pages and press what is on them by name:
 * {@code am broadcast -a harness.open --es text marketplace}, {@code am broadcast -a harness.tap --es text Israel}.
 * The Marketplace it opens is Spicetify's own, reading GitHub's answers from this app's assets.
 */
final class Robot {
    private static final String SETTINGS = "app.spicetify.extension.spotify.settings.";
    private static BroadcastReceiver receiver;

    private Robot() {}

    static void start(Activity activity) {
        try {
            serveFromAssets(activity);
        } catch (ReflectiveOperationException e) {
            Log.i("Harness", "Not patched: " + e);
        }
        receiver = new BroadcastReceiver() {
            @Override public void onReceive(Context context, Intent intent) {
                String text = intent.getStringExtra("text");
                try {
                    if ("harness.open".equals(intent.getAction())) {
                        Class.forName(SETTINGS + "SpicetifySettingsScreen").getMethod("open", Activity.class, String.class)
                                .invoke(null, activity, text);
                        Log.i("Harness", "opened " + text);
                    } else if ("harness.type".equals(intent.getAction())) {
                        List<View> windows = WindowInspector.getGlobalWindowViews();
                        EditText field = field(windows.get(windows.size() - 1));
                        if (field != null) field.setText(text);
                        Log.i("Harness", (field == null ? "nowhere to type " : "typed ") + text);
                    } else {
                        if (!tap(text)) Log.i("Harness", "cannot find " + text);
                    }
                } catch (ReflectiveOperationException e) {
                    Log.e("Harness", "Could not open " + text, e);
                }
            }
        };
        IntentFilter filter = new IntentFilter("harness.open");
        filter.addAction("harness.tap");
        filter.addAction("harness.type");
        if (Build.VERSION.SDK_INT >= 33) activity.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED);
        else activity.registerReceiver(receiver, filter);
    }

    static void stop(Activity activity) {
        activity.unregisterReceiver(receiver);
    }

    /** Presses the topmost shown view with this text or description, as a tap on it would. */
    private static boolean tap(String text) {
        List<View> windows = WindowInspector.getGlobalWindowViews();
        for (int i = windows.size() - 1; i >= 0; i--) {
            View found = find(windows.get(i), text);
            for (View view = found; view != null; view = view.getParent() instanceof View ? (View) view.getParent() : null) {
                if (view.getParent() instanceof AdapterView) {
                    AdapterView<?> list = (AdapterView<?>) view.getParent();
                    int position = list.getPositionForView(view);
                    Log.i("Harness", "tapped " + text); // before the tap, which may end this process
                    return list.performItemClick(view, position, list.getItemIdAtPosition(position));
                }
                if (view.hasOnClickListeners()) {
                    Log.i("Harness", "tapped " + text);
                    return view.performClick();
                }
            }
        }
        return false;
    }

    private static View find(View view, String text) {
        if (!view.isShown()) return null;
        if (view instanceof TextView && text.contentEquals(((TextView) view).getText())) return view;
        if (text.contentEquals(String.valueOf(view.getContentDescription()))) return view;
        if (!(view instanceof ViewGroup)) return null;
        ViewGroup group = (ViewGroup) view;
        for (int i = 0; i < group.getChildCount(); i++) {
            View found = find(group.getChildAt(i), text);
            if (found != null) return found;
        }
        return null;
    }

    private static EditText field(View view) {
        if (view instanceof EditText) return (EditText) view;
        if (!(view instanceof ViewGroup)) return null;
        for (int i = 0; i < ((ViewGroup) view).getChildCount(); i++) {
            EditText found = field(((ViewGroup) view).getChildAt(i));
            if (found != null) return found;
        }
        return null;
    }

    private static void serveFromAssets(Context context) throws ReflectiveOperationException {
        Class<?> page = Class.forName(SETTINGS + "MarketplaceSettings");
        set(page, "fetcher", answer("Marketplace$Fetcher", url -> new String(asset(context, url), StandardCharsets.UTF_8)));
        Object images = answer("PreviewImages$Downloader", url -> asset(context, url));
        set(page, "backgrounds", images);
        Constructor<?> previews = Class.forName(SETTINGS + "PreviewImages")
                .getDeclaredConstructor(Class.forName(SETTINGS + "PreviewImages$Downloader"), Executor.class);
        previews.setAccessible(true);
        set(page, "previews", previews.newInstance(images, Executors.newSingleThreadExecutor()));
    }

    private static void set(Class<?> type, String name, Object value) throws ReflectiveOperationException {
        Field field = type.getDeclaredField(name);
        field.setAccessible(true);
        field.set(null, value);
    }

    private interface Download {
        Object of(String url) throws IOException;
    }

    private static Object answer(String name, Download download) throws ClassNotFoundException {
        Class<?> type = Class.forName(SETTINGS + name);
        InvocationHandler handler = (proxy, method, arguments) -> download.of((String) arguments[0]);
        return Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, handler);
    }

    /** The asset that stands for an address; what isn't there is a 404, as on GitHub. */
    private static byte[] asset(Context context, String url) throws IOException {
        String path = url.startsWith("https://api.github.com/") ? "search.json"
                : url.replace("https://raw.githubusercontent.com/", "");
        try (InputStream in = context.getAssets().open("web/" + path)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            for (int read; (read = in.read(buffer)) > 0; ) out.write(buffer, 0, read);
            return out.toByteArray();
        } catch (FileNotFoundException missing) {
            throw new FileNotFoundException(url);
        }
    }
}
