package com.sis.flkb;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.RadioGroup;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

public class SettingsActivity extends Activity {

    private EditText row1Input, row2Input;
    private TextView status, sizeLabel, widthLabel, heightLabel;
    private SeekBar sizeSeek, widthSeek, heightSeek;
    private RadioGroup layoutGroup, themeGroup;
    private CheckBox[] navChecks;
    private static final int REQ_MIC = 42;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.settings);

        row1Input = (EditText) findViewById(R.id.row1Input);
        row2Input = (EditText) findViewById(R.id.row2Input);
        status = (TextView) findViewById(R.id.status);
        sizeLabel = (TextView) findViewById(R.id.sizeLabel);
        sizeSeek = (SeekBar) findViewById(R.id.sizeSeek);
        widthLabel = (TextView) findViewById(R.id.widthLabel);
        widthSeek = (SeekBar) findViewById(R.id.widthSeek);
        heightLabel = (TextView) findViewById(R.id.heightLabel);
        heightSeek = (SeekBar) findViewById(R.id.heightSeek);
        layoutGroup = (RadioGroup) findViewById(R.id.layoutGroup);
        themeGroup = (RadioGroup) findViewById(R.id.themeGroup);

        ((Button) findViewById(R.id.btnOverlay)).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { askOverlay(); }
        });
        ((Button) findViewById(R.id.btnAccess)).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openAccess(); }
        });
        ((Button) findViewById(R.id.btnStart)).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { startKb(); }
        });
        ((Button) findViewById(R.id.btnStop)).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                stopService(new Intent(SettingsActivity.this, FloatingKeyboardService.class));
                refreshStatus();
            }
        });

        ((Button) findViewById(R.id.btnRow1All)).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { row1Input.setText("1234567890"); row1Input.setSelection(row1Input.getText().length()); }
        });
        ((Button) findViewById(R.id.btnRow1Save)).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { saveRow1(); }
        });
        ((Button) findViewById(R.id.btnRow2Letters)).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { String r = Prefs.randomLetters(6); row2Input.setText(r); row2Input.setSelection(r.length()); }
        });
        ((Button) findViewById(R.id.btnRow2Clear)).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { row2Input.setText(""); }
        });
        ((Button) findViewById(R.id.btnRow2Save)).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { saveRow2(); }
        });

        layoutGroup.setOnCheckedChangeListener(new RadioGroup.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(RadioGroup group, int checkedId) {
                int l = Prefs.LAYOUT_FULL;
                if (checkedId == R.id.layoutNumbers) l = Prefs.LAYOUT_ROW1_NAV;
                else if (checkedId == R.id.layoutNav) l = Prefs.LAYOUT_NAV_ONLY;
                Prefs.setLayout(SettingsActivity.this, l);
                pokeService();
            }
        });

        sizeSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                int pct = 60 + progress;
                sizeLabel.setText("Size: " + pct + "%");
                if (fromUser) { Prefs.setSize(SettingsActivity.this, pct); pokeService(); }
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });

        widthSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                int pct = 40 + progress;
                widthLabel.setText("Width: " + pct + "% of screen");
                if (fromUser) { Prefs.setWidth(SettingsActivity.this, pct); pokeService(); }
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });

        heightSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                int pct = 50 + progress;
                heightLabel.setText("Key height: " + pct + "%");
                if (fromUser) { Prefs.setHeight(SettingsActivity.this, pct); pokeService(); }
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });

        themeGroup.setOnCheckedChangeListener(new RadioGroup.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(RadioGroup group, int checkedId) {
                int t = Theme.DARK;
                if (checkedId == R.id.themeLight) t = Theme.LIGHT;
                else if (checkedId == R.id.themeBlue) t = Theme.BLUE;
                else if (checkedId == R.id.themeTeal) t = Theme.TEAL;
                else if (checkedId == R.id.themePurple) t = Theme.PURPLE;
                else if (checkedId == R.id.themeOrange) t = Theme.ORANGE;
                Prefs.setTheme(SettingsActivity.this, t);
                pokeService();
            }
        });

        ((Button) findViewById(R.id.btnMic)).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { askMic(); }
        });
        ((Button) findViewById(R.id.btnVoicePack)).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                try { startActivity(new Intent(Settings.ACTION_VOICE_INPUT_SETTINGS)); }
                catch (Throwable t) { Toast.makeText(SettingsActivity.this, "Open Voice input settings manually.", Toast.LENGTH_LONG).show(); }
            }
        });
        ((CheckBox) findViewById(R.id.cbVoiceOnline)).setOnCheckedChangeListener(
                new CompoundButton.OnCheckedChangeListener() {
                    @Override public void onCheckedChanged(CompoundButton b, boolean isChecked) {
                        Prefs.setVoiceOnline(SettingsActivity.this, isChecked);
                        pokeService();
                    }
                });
        ((CheckBox) findViewById(R.id.cbVoiceContinuous)).setOnCheckedChangeListener(
                new CompoundButton.OnCheckedChangeListener() {
                    @Override public void onCheckedChanged(CompoundButton b, boolean isChecked) {
                        Prefs.setVoiceContinuous(SettingsActivity.this, isChecked);
                        pokeService();
                    }
                });

        ((CheckBox) findViewById(R.id.cbLock)).setOnCheckedChangeListener(
                new CompoundButton.OnCheckedChangeListener() {
                    @Override public void onCheckedChanged(CompoundButton b, boolean isChecked) {
                        Prefs.setLocked(SettingsActivity.this, isChecked);
                        pokeService();
                    }
                });

        navChecks = new CheckBox[] {
                (CheckBox) findViewById(R.id.cbTab), (CheckBox) findViewById(R.id.cbUp),
                (CheckBox) findViewById(R.id.cbDown), (CheckBox) findViewById(R.id.cbLeft),
                (CheckBox) findViewById(R.id.cbRight), (CheckBox) findViewById(R.id.cbSpace),
                (CheckBox) findViewById(R.id.cbDel), (CheckBox) findViewById(R.id.cbEnter)
        };
        CompoundButton.OnCheckedChangeListener navListener = new CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                if (navChecks == null) return;
                boolean[] v = new boolean[Prefs.N_COUNT];
                for (int i = 0; i < v.length; i++) v[i] = navChecks[i].isChecked();
                Prefs.setNav(SettingsActivity.this, v);
                pokeService();
            }
        };
        for (int i = 0; i < navChecks.length; i++) navChecks[i].setOnCheckedChangeListener(navListener);

        ((Button) findViewById(R.id.btnNavAll)).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                boolean[] all = new boolean[Prefs.N_COUNT];
                for (int i = 0; i < all.length; i++) all[i] = true;
                Prefs.setNav(SettingsActivity.this, all);
                for (int i = 0; i < navChecks.length; i++) navChecks[i].setChecked(true);
                pokeService();
            }
        });

        load();
    }

    @Override protected void onResume() { super.onResume(); refreshStatus(); }

    private void load() {
        row1Input.setText(Prefs.getRow1(this));
        row2Input.setText(Prefs.getRow2(this));
        int size = Prefs.getSize(this);
        sizeSeek.setProgress(size - 60);
        sizeLabel.setText("Size: " + size + "%");

        int width = Prefs.getWidth(this);
        widthSeek.setProgress(width - 40);
        widthLabel.setText("Width: " + width + "% of screen");

        int height = Prefs.getHeight(this);
        heightSeek.setProgress(height - 50);
        heightLabel.setText("Key height: " + height + "%");
        int layout = Prefs.getLayout(this);
        int id = R.id.layoutFull;
        if (layout == Prefs.LAYOUT_ROW1_NAV) id = R.id.layoutNumbers;
        else if (layout == Prefs.LAYOUT_NAV_ONLY) id = R.id.layoutNav;
        layoutGroup.check(id);
        ((CheckBox) findViewById(R.id.cbLock)).setChecked(Prefs.isLocked(this));
        ((CheckBox) findViewById(R.id.cbVoiceContinuous)).setChecked(Prefs.isVoiceContinuous(this));
        ((CheckBox) findViewById(R.id.cbVoiceOnline)).setChecked(Prefs.isVoiceOnline(this));

        boolean[] nav = Prefs.getNav(this);
        for (int i = 0; i < navChecks.length && i < nav.length; i++) navChecks[i].setChecked(nav[i]);

        int[] themeIds = { R.id.themeDark, R.id.themeLight, R.id.themeBlue,
                R.id.themeTeal, R.id.themePurple, R.id.themeOrange };
        themeGroup.check(themeIds[Prefs.getTheme(this)]);
    }

    private void saveRow1() {
        String s = Prefs.sanitizeDigits(row1Input.getText().toString());
        if (s == null) { Toast.makeText(this, "Row 1 needs at least 1 digit (0-9).", Toast.LENGTH_LONG).show(); return; }
        Prefs.setRow1(this, s);
        row1Input.setText(s); row1Input.setSelection(s.length());
        Toast.makeText(this, "Row 1 saved.", Toast.LENGTH_SHORT).show();
        pokeService();
    }

    private void saveRow2() {
        String raw = row2Input.getText().toString();
        String s = Prefs.sanitizeRow2(raw);
        if (raw.trim().length() > 0 && s == null) { Toast.makeText(this, "Use letters, numbers, or symbols.", Toast.LENGTH_LONG).show(); return; }
        Prefs.setRow2(this, s == null ? "" : s);
        row2Input.setText(s == null ? "" : s);
        Toast.makeText(this, "Row 2 saved.", Toast.LENGTH_SHORT).show();
        pokeService();
    }

    private void askOverlay() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
            try {
                startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())));
                Toast.makeText(this, "Allow display over other apps, then come back.", Toast.LENGTH_LONG).show();
            } catch (Throwable t) { Toast.makeText(this, "Open overlay permission manually.", Toast.LENGTH_LONG).show(); }
        } else { Toast.makeText(this, "Overlay permission already granted.", Toast.LENGTH_SHORT).show(); refreshStatus(); }
    }

    private void openAccess() {
        try {
            startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
            Toast.makeText(this, "Turn ON: Floating Keyboard.", Toast.LENGTH_LONG).show();
        } catch (Throwable t) { Toast.makeText(this, "Open Accessibility settings manually.", Toast.LENGTH_LONG).show(); }
    }

    private void startKb() {
        if (!hasOverlay()) { askOverlay(); return; }
        if (!TypeAccessibilityService.isRunning()) { openAccess(); }
        try { startService(new Intent(this, FloatingKeyboardService.class)); Toast.makeText(this, "Floating keyboard started.", Toast.LENGTH_SHORT).show(); }
        catch (Throwable t) { Toast.makeText(this, "Could not start: " + t.getMessage(), Toast.LENGTH_LONG).show(); }
        refreshStatus();
    }

    private void pokeService() {
        if (FloatingKeyboardService.running) {
            try { startService(new Intent(this, FloatingKeyboardService.class)); } catch (Throwable ignored) {}
        }
    }

    private boolean hasMic() {
        return checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
    }

    private void askMic() {
        if (hasMic()) {
            Toast.makeText(this, "Microphone permission already granted.", Toast.LENGTH_SHORT).show();
            refreshStatus();
            return;
        }
        requestPermissions(new String[] { android.Manifest.permission.RECORD_AUDIO }, REQ_MIC);
    }

    @Override public void onRequestPermissionsResult(int req, String[] perms, int[] grants) {
        super.onRequestPermissionsResult(req, perms, grants);
        if (req == REQ_MIC) {
            Toast.makeText(this, hasMic() ? "Microphone enabled for voice." : "Microphone permission denied.",
                    Toast.LENGTH_SHORT).show();
            refreshStatus();
        }
    }

    private boolean hasOverlay() { return Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(this); }

    private void refreshStatus() {
        boolean overlay = hasOverlay();
        boolean access = TypeAccessibilityService.isRunning();
        boolean mic = hasMic();
        String s = "Overlay: " + (overlay ? "ON" : "OFF") + "\nAccessibility: " + (access ? "ON" : "OFF")
                + "\nMicrophone: " + (mic ? "ON" : "OFF")
                + "\nFloating keyboard: " + (FloatingKeyboardService.running ? "RUNNING" : "STOPPED");
        s += (!overlay || !access) ? "\n\nGrant overlay, enable accessibility, then Start."
                : "\n\nReady. Open any app, tap a field, use the floating keys and 🎤 voice.";
        status.setText(s);
    }
}
