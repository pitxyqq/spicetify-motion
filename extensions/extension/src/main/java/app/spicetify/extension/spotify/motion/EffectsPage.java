package app.spicetify.extension.spotify.motion;

import android.annotation.SuppressLint;
import android.annotation.TargetApi;
import android.app.Activity;
import android.app.Dialog;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import java.util.function.Consumer;

/** The effects page: what is playing, the visualizer, and a control for everything the theme brings. */
@TargetApi(Build.VERSION_CODES.R)
final class EffectsPage {
    /** What the page asks of the screen it opened on. */
    interface Actions {
        void settingsChanged();
        void askForBass();
        /** Restarts Spotify with the theme behind or in front of its pages. */
        void setBehind(boolean behind);
        void previewHits();
        void previewDrop();
    }

    private final Activity activity;
    final MotionTheme theme;
    private final Palette palette;
    private final MotionSettings settings;
    private final Emblem emblem;
    private final NowPlaying song;
    private final BassListener bass;
    private final Actions actions;
    private final float density;
    private Dialog dialog;

    private ImageView poster;
    private TextView title;
    private TextView artist;
    private TextView bassLine;
    private TransportButton play;
    private SeekBar progress;
    private boolean seeking;

    EffectsPage(Activity activity, MotionTheme theme, Palette palette, MotionSettings settings, Emblem emblem, NowPlaying song,
            BassListener bass, Actions actions) {
        this.activity = activity;
        this.theme = theme;
        this.emblem = emblem;
        this.palette = palette;
        this.settings = settings;
        this.song = song;
        this.bass = bass;
        this.actions = actions;
        density = activity.getResources().getDisplayMetrics().density;
    }

    void show() {
        if (dialog != null && dialog.isShowing()) return;
        dialog = new Dialog(activity, android.R.style.Theme_Translucent_NoTitleBar);
        dialog.setContentView(build());
        dialog.setCanceledOnTouchOutside(true);
        Window window = dialog.getWindow();
        if (window != null) {
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, activity.getResources().getDisplayMetrics().heightPixels * 78 / 100);
            window.setGravity(Gravity.BOTTOM);
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            window.setDimAmount(.35f);
            window.setWindowAnimations(android.R.style.Animation_InputMethod);
        }
        dialog.show();
        refresh();
    }

    void close() {
        if (dialog != null) dialog.dismiss();
        dialog = null;
    }

    /** Takes what is playing, and whether bass sync can hear it. */
    void refresh() {
        if (dialog == null || !dialog.isShowing()) return;
        String name = song.title();
        title.setText(name.isEmpty() ? "Nothing playing" : name);
        artist.setText(name.isEmpty() ? "Pick something and the screen lights up" : song.artist());
        Bitmap art = song.artwork();
        if (art != null) poster.setImageBitmap(art);
        else poster.setImageDrawable(null);
        play.setPlaying(song.playing());
        String state;
        if (!settings.on(MotionSettings.BASS)) state = "Bass sync is off";
        else if (!BassListener.allowed(activity)) state = "To follow the beat, Android needs the microphone permission. It's used only to read how loud the bass is. Nothing is recorded or sent. Tap here to allow it";
        else if (bass.problem != null) state = bass.problem;
        else if (!song.playing()) state = "Bass sync starts with the music";
        else state = "Bass sync is listening to the beat";
        bassLine.setText(state);
    }

    private int dp(float value) {
        return Math.round(value * density);
    }

    private View build() {
        LinearLayout column = new LinearLayout(activity);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(dp(20), dp(18), dp(20), dp(36));

        LinearLayout head = row();
        head.addView(new Mark(), new LinearLayout.LayoutParams(dp(30), dp(30)));
        TextView brand = text(theme.name.isEmpty() ? "Effects" : theme.name, 20, palette.text, true);
        brand.setLetterSpacing(.06f);
        brand.setSingleLine(true);
        brand.setEllipsize(TextUtils.TruncateAt.END);
        head.addView(brand, grow(dp(12)));
        head.addView(text("Theme effects", 12, palette.muted, false));
        column.addView(head);

        LinearLayout now = row();
        poster = new ImageView(activity);
        poster.setScaleType(ImageView.ScaleType.CENTER_CROP);
        poster.setBackground(panel(palette.surface, 14, true));
        poster.setClipToOutline(true);
        now.addView(poster, new LinearLayout.LayoutParams(dp(84), dp(84)));
        LinearLayout names = new LinearLayout(activity);
        names.setOrientation(LinearLayout.VERTICAL);
        title = text("", 21, palette.text, true);
        title.setMaxLines(2);
        title.setEllipsize(TextUtils.TruncateAt.END);
        artist = text("", 14, palette.muted, false);
        artist.setSingleLine(true);
        artist.setEllipsize(TextUtils.TruncateAt.END);
        names.addView(title);
        names.addView(artist);
        now.addView(names, grow(dp(16)));
        column.addView(now, top(18));

        column.addView(new Bars(), sized(52, 14));
        progress = bar(1000);
        progress.setContentDescription("Song position");
        progress.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar view, int value, boolean user) {}
            @Override public void onStartTrackingTouch(SeekBar view) { seeking = true; }
            @Override public void onStopTrackingTouch(SeekBar view) {
                seeking = false;
                song.seek(song.duration() * view.getProgress() / 1000);
            }
        });
        column.addView(progress, top(2));

        LinearLayout transport = row();
        transport.setGravity(Gravity.CENTER);
        TransportButton previous = new TransportButton(TransportButton.PREVIOUS, "Previous", song::previous);
        play = new TransportButton(TransportButton.PLAY, "Play or pause", song::toggle);
        TransportButton next = new TransportButton(TransportButton.NEXT, "Next", song::next);
        transport.addView(previous, new LinearLayout.LayoutParams(dp(56), dp(56)));
        LinearLayout.LayoutParams middle = new LinearLayout.LayoutParams(dp(76), dp(76));
        middle.setMargins(dp(18), 0, dp(18), 0);
        transport.addView(play, middle);
        transport.addView(next, new LinearLayout.LayoutParams(dp(56), dp(56)));
        column.addView(transport, top(4));

        bassLine = text("", 13, palette.bright, false);
        bassLine.setGravity(Gravity.CENTER);
        bassLine.setPadding(dp(12), dp(12), dp(12), dp(12));
        bassLine.setOnClickListener(view -> {
            if (settings.on(MotionSettings.BASS) && !BassListener.allowed(activity)) actions.askForBass();
        });
        column.addView(bassLine, top(6));

        LinearLayout tries = row();
        tries.addView(button("Preview hits", () -> { close(); actions.previewHits(); }), grow(0));
        if (!theme.drop.isEmpty()) {
            tries.addView(button("Preview drop", () -> { close(); actions.previewDrop(); }), grow(dp(10)));
        }
        column.addView(tries, top(6));

        section(column, "EFFECTS");
        toggle(column, "Bass sync", "Effects follow the beat", MotionSettings.BASS, on -> {
            if (on && !BassListener.allowed(activity)) actions.askForBass();
        });
        toggle(column, "Cinematic Mode", "Off: only the emblem and the lines follow the beat", MotionSettings.CINEMA, null);
        if (!theme.big.isEmpty()) {
            toggle(column, "Every kick", "Off: the big effects wait for each song's biggest hits", settings.everyKick,
                    on -> settings.everyKick = on);
        }
        for (String effect : MotionTheme.EFFECTS) {
            boolean used = theme.uses(effect) || effect.equals("lines") && theme.lines;
            if (effect.equals("pulse")) used &= theme.hasEmblem();
            if (used) toggle(column, title(effect), effect.equals("flash") ? "Never more than three a second" : null, effect, null);
        }
        if (theme.grain) toggle(column, "Film grain", null, MotionSettings.GRAIN, null);
        if (theme.vignette) toggle(column, "Dark edges", null, MotionSettings.VIGNETTE, null);
        slider(column, "Effect intensity", .2f, 2, settings.intensity, EffectsPage::percent, value -> settings.intensity = value);
        slider(column, "Hit strength", .25f, 4, settings.strength, EffectsPage::percent, value -> settings.strength = value);
        if (!theme.big.isEmpty()) {
            slider(column, "Big hits", .02f, .3f, settings.cinemaTop, value -> "top " + percent(value), value -> settings.cinemaTop = value);
        }
        slider(column, "Bass filter", .35f, .65f, settings.strict,
                value -> value < .45f ? "more hits" : value > .55f ? "only heavy" : "balanced", value -> settings.strict = value);

        section(column, "BACKDROP");
        toggle(column, "Behind the pages", "Off: it floats in front. Spotify restarts", settings.behind(), actions::setBehind);
        if (theme.hasEmblem()) {
            toggle(column, "Emblem", null, MotionSettings.EMBLEM, null);
            if (theme.movement != MotionTheme.Movement.STILL) toggle(column, "Emblem movement", null, MotionSettings.MOVEMENT, null);
        }
        if (theme.artwork) toggle(column, "Artwork backdrop", null, MotionSettings.ARTWORK, null);
        if (!theme.intro.isEmpty()) toggle(column, "Opening titles", null, MotionSettings.INTRO, null);
        if (theme.hasEmblem()) {
            slider(column, "Emblem opacity", .1f, 1, settings.opacity, EffectsPage::percent, value -> settings.opacity = value);
            slider(column, "Emblem size", .2f, 1.5f, settings.size, EffectsPage::percent, value -> settings.size = value);
            if (theme.movement != MotionTheme.Movement.STILL) {
                slider(column, theme.movement == MotionTheme.Movement.SPIN ? "One turn" : "One movement", 2, Math.max(120, theme.seconds),
                        settings.seconds, value -> Math.round(value) + " s", value -> settings.seconds = value);
            }
        }
        toggle(column, "Button on the screen's edge", "This page is also in Spicetify's Appearance settings", MotionSettings.BUTTON, null);

        column.addView(text("Choose another theme in Settings > Spicetify > Appearance. What you switch off here stays off with every theme.",
                12, palette.muted, false), top(18));
        column.addView(button("Reset effects", () -> {
            settings.reset();
            actions.settingsChanged();
            close();
            show();
        }), top(14));

        ScrollView scroll = new ScrollView(activity);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.addView(column);
        GradientDrawable sheet = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[] {Palette.mix(palette.ink, palette.deep, .55f), palette.ink});
        sheet.setCornerRadii(new float[] {dp(26), dp(26), dp(26), dp(26), 0, 0, 0, 0});
        sheet.setStroke(dp(1), Palette.alpha(palette.bright, .22f));
        scroll.setBackground(sheet);
        scroll.setClipToOutline(true);
        return scroll;
    }

    private static String percent(float value) {
        return Math.round(value * 100) + "%";
    }

    // ---- Pieces ----

    private LinearLayout row() {
        LinearLayout row = new LinearLayout(activity);
        row.setGravity(Gravity.CENTER_VERTICAL);
        return row;
    }

    private TextView text(String value, float size, int color, boolean display) {
        TextView view = new TextView(activity);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setTypeface(display ? Typeface.create("sans-serif-condensed", Typeface.BOLD) : Typeface.create("sans-serif", Typeface.NORMAL));
        return view;
    }

    private LinearLayout.LayoutParams grow(int left) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        params.leftMargin = left;
        return params;
    }

    private LinearLayout.LayoutParams top(float margin) {
        LinearLayout.LayoutParams params =
                new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(margin);
        return params;
    }

    private LinearLayout.LayoutParams sized(float height, float margin) {
        LinearLayout.LayoutParams params = top(margin);
        params.height = dp(height);
        return params;
    }

    private GradientDrawable panel(int color, float radius, boolean edge) {
        GradientDrawable panel = new GradientDrawable();
        panel.setColor(color);
        panel.setCornerRadius(dp(radius));
        if (edge) panel.setStroke(dp(1), Palette.alpha(palette.bright, .3f));
        return panel;
    }

    private TextView button(String label, Runnable action) {
        TextView view = text(label, 14, palette.bright, true);
        view.setGravity(Gravity.CENTER);
        view.setMinHeight(dp(48));
        view.setLetterSpacing(.06f);
        view.setBackground(new RippleDrawable(ColorStateList.valueOf(Palette.alpha(palette.accent, .4f)),
                panel(Palette.alpha(palette.accent, .14f), 24, true), null));
        view.setOnClickListener(pressed -> action.run());
        return view;
    }

    /** What an effect is called on its switch. */
    private static String title(String effect) {
        switch (effect) {
            case "pulse": return "Emblem pulse";
            case "lines": return "Glowing lines";
            case "flare": return "Light flare";
            case "nudge": return "Player nudge";
            case "flash": return "Screen flash";
            case "shockwave": return "Shockwave";
            case "glow": return "Center glow";
            case "camera": return "Camera punch";
            case "bars": return "Letterbox bars";
            default: return "Light sweep";
        }
    }

    private void section(LinearLayout column, String name) {
        TextView label = text(name, 13, palette.bright, true);
        label.setLetterSpacing(.2f);
        column.addView(label, top(24));
    }

    /** A switch for something that can be switched off, by its key. */
    private void toggle(LinearLayout column, String name, String detail, String key, Consumer<Boolean> then) {
        toggle(column, name, detail, settings.on(key), on -> {
            settings.set(key, on);
            if (then != null) then.accept(on);
        });
    }

    private void toggle(LinearLayout column, String name, String detail, boolean on, Consumer<Boolean> change) {
        LinearLayout row = row();
        row.setMinimumHeight(dp(52));
        LinearLayout words = new LinearLayout(activity);
        words.setOrientation(LinearLayout.VERTICAL);
        words.addView(text(name, 16, palette.text, false));
        if (detail != null) words.addView(text(detail, 12, palette.muted, false));
        row.addView(words, grow(0));
        Knob knob = new Knob(on);
        row.addView(knob, new LinearLayout.LayoutParams(dp(50), dp(28)));
        describe(row, name, on);
        row.setOnClickListener(view -> {
            knob.on = !knob.on;
            knob.invalidate();
            describe(row, name, knob.on);
            change.accept(knob.on);
            settings.save();
            actions.settingsChanged();
            refresh();
        });
        column.addView(row, top(2));
    }

    private void describe(View row, String name, boolean on) {
        row.setContentDescription(name);
        row.setStateDescription(on ? "On" : "Off");
    }

    private interface Label {
        String of(float value);
    }

    private interface Change {
        void to(float value);
    }

    private SeekBar bar(int max) {
        SeekBar bar = new SeekBar(activity);
        bar.setMax(max);
        bar.setProgressTintList(ColorStateList.valueOf(palette.accent));
        bar.setThumbTintList(ColorStateList.valueOf(palette.bright));
        bar.setProgressBackgroundTintList(ColorStateList.valueOf(Palette.alpha(palette.bright, .4f)));
        bar.setMinimumHeight(dp(40));
        return bar;
    }

    private void slider(LinearLayout column, String name, float from, float to, float value, Label label, Change change) {
        LinearLayout head = row();
        head.addView(text(name, 14, palette.text, false), grow(0));
        TextView reading = text(label.of(value), 13, palette.muted, false);
        head.addView(reading);
        column.addView(head, top(12));
        SeekBar bar = bar(100);
        bar.setContentDescription(name);
        bar.setProgress(Math.round((value - from) / (to - from) * 100));
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar view, int position, boolean user) {
                if (!user) return;
                float next = from + (to - from) * position / 100;
                change.to(next);
                reading.setText(label.of(next));
                actions.settingsChanged();
            }

            @Override public void onStartTrackingTouch(SeekBar view) {}
            @Override public void onStopTrackingTouch(SeekBar view) { settings.save(); }
        });
        column.addView(bar, top(0));
    }

    /** The emblem in the page's header. */
    private final class Mark extends View {
        Mark() {
            super(activity);
        }

        @Override protected void onDraw(Canvas canvas) {
            canvas.translate(getWidth() / 2f, getHeight() / 2f);
            emblem.mark(canvas, getWidth() * .45f, palette.bright, dp(2));
        }
    }

    private final class Knob extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private boolean on;

        Knob(boolean on) {
            super(activity);
            this.on = on;
        }

        @Override protected void onDraw(Canvas canvas) {
            float h = getHeight();
            paint.setColor(on ? palette.accent : Palette.alpha(palette.bright, .16f));
            canvas.drawRoundRect(0, 0, getWidth(), h, h / 2, h / 2, paint);
            canvas.translate(on ? getWidth() - h / 2 : h / 2, h / 2);
            paint.setColor(on ? palette.ink : palette.muted);
            canvas.drawCircle(0, 0, h * .36f, paint);
        }
    }

    /** The mirrored visualizer. It also moves the progress bar, since both follow the music. */
    private final class Bars extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        Bars() {
            super(activity);
        }

        @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
            paint.setShader(new LinearGradient(0, 0, 0, h, new int[] {palette.accent, palette.hi, palette.accent}, null, Shader.TileMode.CLAMP));
        }

        @Override protected void onDraw(Canvas canvas) {
            int count = BassListener.BARS;
            float step = getWidth() / (count * 2f);
            float middle = getHeight() / 2f;
            for (int i = 0; i < count * 2; i++) {
                float level = bass.bars[i < count ? count - 1 - i : i - count];
                float half = Math.max(density, middle * level);
                canvas.drawRoundRect(i * step + step * .22f, middle - half, (i + 1) * step - step * .22f, middle + half, step, step, paint);
            }
            if (!seeking && song.duration() > 0) progress.setProgress((int) (song.position() * 1000 / song.duration()));
            postInvalidateDelayed(song.playing() ? 33 : 400);
        }
    }

    /** Previous, next, and the play button with its ring. */
    @SuppressLint("ViewConstructor")
    private final class TransportButton extends View {
        static final int PREVIOUS = 0;
        static final int PLAY = 1;
        static final int NEXT = 2;
        private final int kind;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private boolean playing;

        TransportButton(int kind, String label, Runnable action) {
            super(activity);
            this.kind = kind;
            setContentDescription(label);
            setBackground(new RippleDrawable(ColorStateList.valueOf(Palette.alpha(palette.accent, .4f)), null, panel(0xFFFFFFFF, 60, false)));
            setOnClickListener(view -> action.run());
        }

        void setPlaying(boolean playing) {
            this.playing = playing;
            invalidate();
        }

        @Override protected void onDraw(Canvas canvas) {
            float s = Math.min(getWidth(), getHeight()) / 100f;
            canvas.translate(getWidth() / 2f, getHeight() / 2f);
            Path shape = new Path();
            if (kind == PLAY) {
                canvas.drawCircle(0, 0, 47 * s, Emblem.stroke(Palette.alpha(palette.bright, .35f), 1.5f * s));
                canvas.drawCircle(0, 0, 38 * s, Emblem.stroke(palette.bright, 4 * s));
                paint.setColor(palette.hi);
                if (playing) {
                    canvas.drawRoundRect(-9 * s, -11 * s, -3 * s, 11 * s, s, s, paint);
                    canvas.drawRoundRect(3 * s, -11 * s, 9 * s, 11 * s, s, s, paint);
                    return;
                }
                shape.moveTo(-7 * s, -12 * s);
                shape.lineTo(12 * s, 0);
                shape.lineTo(-7 * s, 12 * s);
            } else {
                float way = kind == NEXT ? s : -s;
                shape.moveTo(-18 * way, -20 * s);
                shape.lineTo(12 * way, 0);
                shape.lineTo(-18 * way, 20 * s);
                canvas.drawRect(Math.min(14 * way, 20 * way), -20 * s, Math.max(14 * way, 20 * way), 20 * s, fill());
            }
            shape.close();
            canvas.drawPath(shape, fill());
        }

        private Paint fill() {
            paint.setColor(kind == PLAY ? palette.hi : palette.text);
            return paint;
        }
    }
}
