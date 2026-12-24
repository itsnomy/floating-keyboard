package com.sis.flkb;

import android.app.Service;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/**
 * Floating overlay keyboard. Types into other apps via TypeAccessibilityService.
 * Row 1: selectable numbers/symbols. Row 2: selectable letters/numbers/symbols.
 * Up/Down sit on the right side of row 1 and row 2. Bottom: Tab/Left/Right/Space/Del/Enter.
 */
public class FloatingKeyboardService extends Service {

    static boolean running = false;

    private WindowManager windowManager;
    private View floatingView;
    private WindowManager.LayoutParams params;
    private View ballView;
    private WindowManager.LayoutParams ballParams;
    private boolean minimized = false;
    private String row1 = Prefs.DEFAULT_ROW1;
    private String row2 = Prefs.DEFAULT_ROW2;
    private int sizePct = Prefs.DEFAULT_SIZE;
    private int widthPct = 100;
    private int heightPct = 100;
    private Theme theme = Theme.get(Theme.DARK);
    private int layout = Prefs.LAYOUT_FULL;
    private boolean[] navVis = new boolean[Prefs.N_COUNT];
    private boolean locked = false;
    private float baseDensity;
    private VoiceAssistant assistant;
    private final Handler statusHandler = new Handler(Looper.getMainLooper());
    private Runnable statusReset;

    private final SharedPreferences.OnSharedPreferenceChangeListener prefListener =
            new SharedPreferences.OnSharedPreferenceChangeListener() {
                @Override public void onSharedPreferenceChanged(SharedPreferences sp, String key) { rebuild(); }
            };

    @Override
    public void onCreate() {
        super.onCreate();
        running = true;
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);
        baseDensity = getResources().getDisplayMetrics().density;

        floatingView = LayoutInflater.from(this).inflate(R.layout.floating_keyboard, null);
        loadPrefs();
        buildRows();
        bindNav();
        applyNavVisibility();
        applySize();
        applyLock();
        wireDrag();
        assistant = new VoiceAssistant(this, voiceListener, Prefs.isVoiceOnline(this));

        Prefs.sp(this).registerOnSharedPreferenceChangeListener(prefListener);

        int type = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;

        params = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.BOTTOM | Gravity.START;
        params.x = Prefs.getPosX(this);
        params.y = Prefs.getPosY(this);
        applyWidthParams();

        applyTheme();

        ballView = LayoutInflater.from(this).inflate(R.layout.floating_ball, null);
        setBallColor(false);
        ballParams = new WindowManager.LayoutParams(
                dp(52), dp(52), type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        ballParams.gravity = Gravity.BOTTOM | Gravity.START;
        ballParams.x = dp(12);
        ballParams.y = dp(120);
        ballView.setVisibility(View.GONE);
        wireBall();

        try {
            windowManager.addView(floatingView, params);
            windowManager.addView(ballView, ballParams);
        }
        catch (Throwable t) { Toast.makeText(this, "Overlay permission missing.", Toast.LENGTH_LONG).show(); stopSelf(); }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (minimized) showKeyboard();
        else rebuild();
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        running = false;
        statusHandler.removeCallbacksAndMessages(null);
        if (assistant != null) { assistant.destroy(); assistant = null; }
        try { Prefs.sp(this).unregisterOnSharedPreferenceChangeListener(prefListener); } catch (Throwable ignored) {}
        if (windowManager != null) {
            if (floatingView != null) {
                try { windowManager.removeView(floatingView); } catch (Throwable ignored) {}
                floatingView = null;
            }
            if (ballView != null) {
                try { windowManager.removeView(ballView); } catch (Throwable ignored) {}
                ballView = null;
            }
        }
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }

    private void loadPrefs() {
        row1 = Prefs.getRow1(this);
        row2 = Prefs.getRow2(this);
        sizePct = Prefs.getSize(this);
        widthPct = Prefs.getWidth(this);
        heightPct = Prefs.getHeight(this);
        theme = Theme.get(Prefs.getTheme(this));
        layout = Prefs.getLayout(this);
        navVis = Prefs.getNav(this);
        locked = Prefs.isLocked(this);
    }

    private void rebuild() {
        if (floatingView == null) return;
        loadPrefs();
        buildRows();
        bindNav();
        applyNavVisibility();
        applySize();
        applyWidth();
        applyTheme();
        applyLock();
        if (assistant != null) assistant.setOnlineFallback(Prefs.isVoiceOnline(this));
    }

    private void buildRows() {
        LinearLayout r1 = (LinearLayout) floatingView.findViewById(R.id.row1);
        LinearLayout r2 = (LinearLayout) floatingView.findViewById(R.id.row2);
        r1.removeAllViews();
        r2.removeAllViews();

        boolean showR1 = layout != Prefs.LAYOUT_NAV_ONLY;
        boolean showR2 = layout == Prefs.LAYOUT_FULL && row2 != null && row2.length() > 0;
        r1.setVisibility(showR1 ? View.VISIBLE : View.GONE);
        r2.setVisibility(showR2 ? View.VISIBLE : View.GONE);

        if (showR1) {
            addCharKeys(r1, row1);
            if (navVis[Prefs.N_UP]) addActionKey(r1, "↑", A_UP, 1.0f);
        }
        if (showR2) {
            final int MAX_PER_ROW = 6;
            for (int start = 0; start < row2.length(); start += MAX_PER_ROW) {
                int end = Math.min(start + MAX_PER_ROW, row2.length());
                String chunk = row2.substring(start, end);
                LinearLayout sub = makeHRow();
                addCharKeys(sub, chunk);
                boolean last = end >= row2.length();
                if (last && navVis[Prefs.N_DOWN]) addActionKey(sub, "↓", A_DOWN, 1.0f);
                r2.addView(sub);
            }
        }
        // When row 2 is hidden, keep the down arrow next to row 1's up arrow.
        if (showR1 && !showR2 && navVis[Prefs.N_DOWN]) {
            addActionKey(r1, "↓", A_DOWN, 1.0f);
        }
    }

    private LinearLayout makeHRow() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
        return row;
    }

    private void applyNavVisibility() {
        int[] ids = { R.id.key_tab, 0, 0, R.id.key_left, R.id.key_right,
                R.id.key_space, R.id.key_del, R.id.key_enter };
        for (int i = 0; i < ids.length; i++) {
            if (ids[i] == 0) continue;
            View v = floatingView.findViewById(ids[i]);
            if (v != null) v.setVisibility(navVis[i] ? View.VISIBLE : View.GONE);
        }
        LinearLayout nav = (LinearLayout) floatingView.findViewById(R.id.rowNav);
        int visible = 0;
        if (nav != null) {
            for (int i = 0; i < nav.getChildCount(); i++) {
                if (nav.getChildAt(i).getVisibility() != View.GONE) visible++;
            }
            nav.setVisibility(visible > 0 ? View.VISIBLE : View.GONE);
        }
    }

    private void addCharKeys(LinearLayout row, String keys) {
        if (keys == null) return;
        for (int i = 0; i < keys.length(); i++) {
            final String ch = String.valueOf(keys.charAt(i));
            Button b = makeButton(ch, 1.0f);
            b.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { type(ch); }
            });
            row.addView(b);
        }
    }

    private void addActionKey(LinearLayout row, String label, final int action, float weight) {
        Button b = makeButton(label, weight);
        b.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { handleAction(action); }
        });
        row.addView(b);
    }

    private Button makeButton(String label, float weight) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setPadding(dp(2), 0, dp(2), 0);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(44), weight);
        lp.setMargins(dp(2), dp(2), dp(2), dp(2));
        b.setLayoutParams(lp);
        b.setTextSize(14);
        return b;
    }

    static final int A_TAB=1,A_LEFT=2,A_UP=3,A_DOWN=4,A_RIGHT=5,A_SPACE=6,A_DEL=7,A_ENTER=8,A_STOP_VOICE=9;

    private void bindNav() {
        bindAction(R.id.key_tab, A_TAB);
        bindAction(R.id.key_left, A_LEFT);
        bindAction(R.id.key_right, A_RIGHT);
        bindAction(R.id.key_space, A_SPACE);
        bindAction(R.id.key_del, A_DEL);
        bindAction(R.id.key_enter, A_ENTER);

        View close = floatingView.findViewById(R.id.btnClose);
        if (close != null) {
            ((TextView) close).setText("—");
            close.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { minimize(); }
            });
        }
        View gear = floatingView.findViewById(R.id.btnSettings);
        if (gear != null) gear.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Intent i = new Intent(FloatingKeyboardService.this, SettingsActivity.class);
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(i);
            }
        });
        View lock = floatingView.findViewById(R.id.btnLock);
        if (lock != null) lock.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                locked = !locked;
                Prefs.setLocked(FloatingKeyboardService.this, locked);
                applyLock();
                Toast.makeText(FloatingKeyboardService.this,
                        locked ? "Position locked" : "Position unlocked", Toast.LENGTH_SHORT).show();
            }
        });
        View voice = floatingView.findViewById(R.id.btnVoice);
        if (voice != null) voice.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { toggleVoice(); }
        });
    }

    private void toggleVoice() {
        if (assistant == null) return;
        if (assistant.isListening()) {
            assistant.stop();
            return;
        }
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(this, "Grant microphone permission in Settings first.", Toast.LENGTH_LONG).show();
            Intent i = new Intent(this, SettingsActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
            return;
        }
        if (!VoiceAssistant.available(this)) {
            Toast.makeText(this, "No offline speech recognizer on this device.", Toast.LENGTH_LONG).show();
            return;
        }
        assistant.start(Prefs.isVoiceContinuous(this));
    }

    private final VoiceAssistant.Listener voiceListener = new VoiceAssistant.Listener() {
        @Override public void onStatus(String message) { showStatus(message); }

        @Override public void onListeningChanged(boolean listening) {
            TextView b = (TextView) floatingView.findViewById(R.id.btnVoice);
            if (b != null) b.setText(listening ? "⏹" : "🎤");
        }

        @Override public void onTranscript(String transcript) {
            // Speech UI takes focus while listening; stagger injection so the
            // target app's field regains focus before the first character lands.
            java.util.List<VoiceCommands.Step> steps = VoiceCommands.parse(transcript);
            long delay = 400;
            for (final VoiceCommands.Step step : steps) {
                statusHandler.postDelayed(new Runnable() {
                    @Override public void run() {
                        if (floatingView == null) return;
                        if (step.kind == VoiceCommands.STEP_TYPE) {
                            type(step.text);
                        } else if (step.kind == VoiceCommands.STEP_ACTION) {
                            handleAction(step.action);
                        } else if (step.kind == VoiceCommands.STEP_STOP && assistant != null) {
                            assistant.stop();
                        }
                    }
                }, delay);
                delay += 140;
            }
        }
    };

    private void showStatus(String message) {
        TextView title = (TextView) floatingView.findViewById(R.id.title);
        if (title == null) return;
        statusHandler.removeCallbacks(statusReset);
        title.setText(message);
        if (message.contains("error 12") || message.contains("offline pack missing")) {
            Toast.makeText(this, message + " — install offline voice pack in Voice input settings, or enable online fallback in Settings.",
                    Toast.LENGTH_LONG).show();
        }
        statusReset = new Runnable() {
            @Override public void run() { applyLock(); }
        };
        statusHandler.postDelayed(statusReset, 2600);
    }

    private void bindAction(int id, final int action) {
        View v = floatingView.findViewById(id);
        if (v != null) v.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View view) { handleAction(action); }
        });
    }

    private long lastNoTargetToast = 0;

    private void warnNoTarget() {
        long now = System.currentTimeMillis();
        if (now - lastNoTargetToast < 1800) return;
        lastNoTargetToast = now;
        Toast.makeText(this, "No focused text field found — tap the field first.", Toast.LENGTH_SHORT).show();
    }

    private void handleAction(int action) {
        if (!TypeAccessibilityService.isRunning()) {
            Toast.makeText(this, "Enable accessibility service in Settings.", Toast.LENGTH_SHORT).show();
            openAccessibilitySettings();
            return;
        }
        if (action != A_UP && action != A_DOWN && !TypeAccessibilityService.hasTarget()) warnNoTarget();
        switch (action) {
            case A_TAB: TypeAccessibilityService.tab(); break;
            case A_LEFT: TypeAccessibilityService.moveCursor(KeyEvent.KEYCODE_DPAD_LEFT); break;
            case A_UP: TypeAccessibilityService.moveCursor(KeyEvent.KEYCODE_DPAD_UP); break;
            case A_DOWN: TypeAccessibilityService.moveCursor(KeyEvent.KEYCODE_DPAD_DOWN); break;
            case A_RIGHT: TypeAccessibilityService.moveCursor(KeyEvent.KEYCODE_DPAD_RIGHT); break;
            case A_SPACE: TypeAccessibilityService.typeText(" "); break;
            case A_DEL: TypeAccessibilityService.backspace(); break;
            case A_ENTER: TypeAccessibilityService.enter(); break;
        }
    }

    private void type(String text) {
        if (!TypeAccessibilityService.isRunning()) {
            Toast.makeText(this, "Enable accessibility service in Settings.", Toast.LENGTH_SHORT).show();
            openAccessibilitySettings();
            return;
        }
        if (!TypeAccessibilityService.hasTarget()) warnNoTarget();
        TypeAccessibilityService.typeText(text);
    }

    private void openAccessibilitySettings() {
        try {
            Intent i = new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Throwable ignored) {}
    }

    private void applySize() {
        float scale = sizePct / 100f;
        int h = dp((int) (44 * scale * (heightPct / 100f)));
        if (h < dp(20)) h = dp(20);
        int text = Math.max(9, Math.round(14 * scale));
        scaleRow((LinearLayout) floatingView.findViewById(R.id.row1), h, text);
        scaleRow((LinearLayout) floatingView.findViewById(R.id.row2), h, text);
        scaleRow((LinearLayout) floatingView.findViewById(R.id.rowNav), h, Math.max(9, Math.round(12 * scale)));
        TextView t = (TextView) floatingView.findViewById(R.id.title);
        if (t != null) t.setTextSize(Math.max(9, 12 * scale));
    }

    private void applyWidthParams() {
        int screenW = getResources().getDisplayMetrics().widthPixels;
        int w = screenW * widthPct / 100;
        if (w < dp(160)) w = dp(160);
        if (w > screenW) w = screenW;
        params.width = w;
        if (params.x < 0) params.x = 0;
        if (params.x > screenW - w) params.x = screenW - w;
    }

    private void applyWidth() {
        if (params == null || floatingView == null) return;
        applyWidthParams();
        if (!minimized) {
            try { windowManager.updateViewLayout(floatingView, params); } catch (Throwable ignored) {}
        }
    }

    private void scaleRow(LinearLayout row, int heightPx, int textSp) {
        if (row == null) return;
        for (int i = 0; i < row.getChildCount(); i++) {
            View v = row.getChildAt(i);
            if (v instanceof Button) {
                LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) v.getLayoutParams();
                lp.height = heightPx;
                v.setLayoutParams(lp);
                ((Button) v).setTextSize(textSp);
            } else if (v instanceof LinearLayout) {
                scaleRow((LinearLayout) v, heightPx, textSp);
            }
        }
    }

    private void applyLock() {
        TextView lock = (TextView) floatingView.findViewById(R.id.btnLock);
        if (lock != null) lock.setText(locked ? "🔒" : "🔓");
        TextView title = (TextView) floatingView.findViewById(R.id.title);
        if (title != null) title.setText(locked
                ? "Floating Keyboard  (locked)"
                : "Floating Keyboard  (drag / swipe)");
    }

    private void wireDrag() {
        View handle = floatingView.findViewById(R.id.dragHandle);
        if (handle == null) handle = floatingView.findViewById(R.id.title);
        final GestureDetector gd = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onFling(MotionEvent e1, MotionEvent e2, float vx, float vy) {
                if (e1 == null || e2 == null) return false;
                float dx = e2.getRawX() - e1.getRawX();
                float dy = e2.getRawY() - e1.getRawY();
                if (Math.abs(dx) < 50 && Math.abs(dy) < 50) return false;
                if (Math.abs(dx) > Math.abs(dy)) handleAction(dx > 0 ? A_RIGHT : A_LEFT);
                else handleAction(dy > 0 ? A_DOWN : A_UP);
                return true;
            }
            @Override public boolean onDown(MotionEvent e) { return true; }
        });
        final int[] start = new int[3];
        final int[] startY = new int[1];
        handle.setOnTouchListener(new View.OnTouchListener() {
            @Override public boolean onTouch(View v, MotionEvent event) {
                if (locked) return false;
                gd.onTouchEvent(event);
                switch (event.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        start[0] = params.x; start[1] = params.y;
                        start[2] = (int) event.getRawX(); startY[0] = (int) event.getRawY();
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        params.x = start[0] + (int) (event.getRawX() - start[2]);
                        params.y = start[1] - (int) (event.getRawY() - startY[0]);
                        try { windowManager.updateViewLayout(floatingView, params); } catch (Throwable ignored) {}
                        return true;
                    case MotionEvent.ACTION_UP:
                        Prefs.setPos(FloatingKeyboardService.this, params.x, params.y);
                        return true;
                }
                return false;
            }
        });
    }

    private int dp(int value) { return (int) (value * baseDensity + 0.5f); }

    private void applyTheme() {
        if (floatingView == null) return;
        View root = floatingView.findViewById(R.id.keyboardRoot);
        if (root != null) root.setBackgroundColor(theme.bg);
        TextView title = (TextView) floatingView.findViewById(R.id.title);
        if (title != null) title.setTextColor(theme.titleText);
        TextView close = (TextView) floatingView.findViewById(R.id.btnClose);
        if (close != null) close.setTextColor(theme.closeText);
        TextView gear = (TextView) floatingView.findViewById(R.id.btnSettings);
        if (gear != null) gear.setTextColor(theme.titleText);
        TextView lock = (TextView) floatingView.findViewById(R.id.btnLock);
        if (lock != null) lock.setTextColor(theme.titleText);
        TextView voice = (TextView) floatingView.findViewById(R.id.btnVoice);
        if (voice != null) voice.setTextColor(theme.titleText);
        colorButtons((LinearLayout) floatingView.findViewById(R.id.row1));
        colorButtons((LinearLayout) floatingView.findViewById(R.id.row2));
        colorButtons((LinearLayout) floatingView.findViewById(R.id.rowNav));
        if (ballView != null) setBallColor(false);
    }

    private void colorButtons(LinearLayout row) {
        if (row == null) return;
        for (int i = 0; i < row.getChildCount(); i++) {
            View v = row.getChildAt(i);
            if (v instanceof Button) {
                GradientDrawable g = new GradientDrawable();
                g.setCornerRadius(dp(6));
                g.setColor(theme.buttonBg);
                g.setStroke(dp(1), theme.buttonStroke);
                ((Button) v).setBackground(g);
                ((Button) v).setTextColor(theme.buttonText);
            } else if (v instanceof LinearLayout) {
                colorButtons((LinearLayout) v);
            }
        }
    }

    private void setBallColor(boolean inCloseZone) {
        if (!(ballView instanceof TextView)) return;
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(inCloseZone ? 0xFFDC2626 : theme.ballFill);
        g.setStroke(dp(2), 0xFFFFFFFF);
        ((TextView) ballView).setBackground(g);
    }

    private void minimize() {
        if (minimized || floatingView == null || ballView == null) return;
        minimized = true;
        // Place the ball where the keyboard's drag handle was
        ballParams.x = Math.max(0, params.x);
        ballParams.y = Math.max(dp(8), params.y + dp(8));
        try { windowManager.updateViewLayout(ballView, ballParams); } catch (Throwable ignored) {}
        floatingView.setVisibility(View.GONE);
        ballView.setVisibility(View.VISIBLE);
        setBallColor(false);
    }

    private void showKeyboard() {
        if (!minimized || floatingView == null || ballView == null) return;
        minimized = false;
        ballView.setVisibility(View.GONE);
        floatingView.setVisibility(View.VISIBLE);
    }

    private void wireBall() {
        final GestureDetector tap = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onSingleTapUp(MotionEvent e) { showKeyboard(); return true; }
        });
        final int[] start = new int[3];
        final int[] startY = new int[1];
        final boolean[] moved = new boolean[1];
        final boolean[] inZone = new boolean[1];
        ballView.setOnTouchListener(new View.OnTouchListener() {
            @Override public boolean onTouch(View v, MotionEvent event) {
                tap.onTouchEvent(event);
                int screenH = getResources().getDisplayMetrics().heightPixels;
                switch (event.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        start[0] = ballParams.x; start[1] = ballParams.y;
                        start[2] = (int) event.getRawX(); startY[0] = (int) event.getRawY();
                        moved[0] = false; inZone[0] = false;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        if (Math.abs(event.getRawX() - start[2]) > dp(6)
                                || Math.abs(event.getRawY() - startY[0]) > dp(6)) moved[0] = true;
                        if (!moved[0]) return true;
                        ballParams.x = start[0] + (int) (event.getRawX() - start[2]);
                        ballParams.y = start[1] - (int) (event.getRawY() - startY[0]);
                        boolean zone = event.getRawY() >= screenH - dp(90);
                        if (zone != inZone[0]) { inZone[0] = zone; setBallColor(zone); }
                        try { windowManager.updateViewLayout(ballView, ballParams); } catch (Throwable ignored) {}
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (!moved[0]) return true; // tap handled by gesture detector
                        if (inZone[0]) { stopSelf(); }
                        else { setBallColor(false); }
                        return true;
                }
                return false;
            }
        });
    }
}
