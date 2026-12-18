package az.salonqeyd.app;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Əsas ekran: taymer, başlat/dayandır düymələri və qeyd ayarları. */
public class MainActivity extends Activity {
    static final String EXTRA_AUTOSTART = "autostart";

    private static final int REQ_PERM = 11;
    private static final int[] SEG_VALUES = {1, 3, 5};
    private static final int[] LIMIT_VALUES = {512, 1024, 1536, 2048};

    private static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    private static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;

    private Prefs prefs;
    private final Handler ui = new Handler(Looper.getMainLooper());

    private TextView timerView;
    private TextView statusView;
    private TextView fileView;
    private TextView errorView;
    private TextView chipView;
    private TextView storageView;
    private Button startBtn;
    private Button stopBtn;
    private Switch audioSw;
    private boolean permissionForAudioOnly = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = new Prefs(this);
        buildUi();

        if (getIntent().getBooleanExtra(EXTRA_AUTOSTART, false)
                && RecorderService.state == RecorderService.STATE_IDLE
                && hasPermission(Manifest.permission.CAMERA)) {
            startRecording();
            moveTaskToBack(true);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        ui.post(tick);
    }

    @Override
    protected void onPause() {
        super.onPause();
        ui.removeCallbacks(tick);
    }

    // ------------------------------------------------------------------ interfeys

    private LinearLayout.LayoutParams lp(int w, int h, float weight) {
        return new LinearLayout.LayoutParams(w, h, weight);
    }

    private void buildUi() {
        final int pad = Ui.dp(this, 20);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Ui.BG);
        scroll.setFillViewport(true);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad, pad, pad);
        scroll.addView(root, new ViewGroup.LayoutParams(MATCH, WRAP));

        // Başlıq
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.addView(Ui.text(this, "Salon Qeyd", 24, Ui.TEXT, true));
        titles.addView(Ui.text(this, "Salon kamerası üçün fasiləsiz video qeydiyyatı", 13, Ui.MUTED, false));
        header.addView(titles, lp(0, WRAP, 1f));
        chipView = Ui.text(this, "Dayandırılıb", 13, Ui.TEXT, true);
        chipView.setPadding(Ui.dp(this, 14), Ui.dp(this, 7), Ui.dp(this, 14), Ui.dp(this, 7));
        header.addView(chipView);
        root.addView(header);

        // Gövdə: geniş ekranda iki sütun, dar ekranda alt-alta
        boolean wide = getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(wide ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        LinearLayout.LayoutParams bodyLp = lp(MATCH, WRAP, 0f);
        bodyLp.topMargin = Ui.dp(this, 16);
        root.addView(body, bodyLp);

        LinearLayout left = Ui.card(this);
        LinearLayout right = Ui.card(this);
        LinearLayout.LayoutParams leftLp = wide ? lp(0, WRAP, 1f) : lp(MATCH, WRAP, 0f);
        LinearLayout.LayoutParams rightLp = wide ? lp(0, WRAP, 1f) : lp(MATCH, WRAP, 0f);
        if (wide) {
            leftLp.rightMargin = Ui.dp(this, 8);
            rightLp.leftMargin = Ui.dp(this, 8);
        } else {
            rightLp.topMargin = Ui.dp(this, 16);
        }
        body.addView(left, leftLp);
        body.addView(right, rightLp);

        buildRecordCard(left);
        buildSettingsCard(right);

        TextView note = Ui.text(this,
                "Qeydi başlatdıqdan sonra proqramı arxa plana keçirə bilərsiniz. Çəkiliş arxa planda "
                        + "davam edir və aktiv olduğu müddətdə daimi bildiriş göstərilir.",
                13, Ui.MUTED, false);
        LinearLayout.LayoutParams noteLp = lp(MATCH, WRAP, 0f);
        noteLp.topMargin = Ui.dp(this, 16);
        root.addView(note, noteLp);

        setContentView(scroll);
    }

    private void buildRecordCard(LinearLayout card) {
        card.addView(Ui.text(this, "CARİ QEYD", 12, Ui.BLUE, true));

        timerView = Ui.text(this, "00:00", 56, Ui.TEXT, true);
        timerView.setTypeface(android.graphics.Typeface.MONOSPACE, android.graphics.Typeface.BOLD);
        card.addView(timerView);

        statusView = Ui.text(this, "Qeyd dayandırılıb", 15, Ui.MUTED, false);
        card.addView(statusView);

        fileView = Ui.text(this, "Hələ aktiv fayl yoxdur", 13, Ui.MUTED, false);
        LinearLayout.LayoutParams fileLp = lp(MATCH, WRAP, 0f);
        fileLp.topMargin = Ui.dp(this, 10);
        card.addView(fileView, fileLp);

        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        startBtn = Ui.button(this, "Qeydi başlat", Ui.GREEN, Ui.DARK, 0);
        stopBtn = Ui.button(this, "Qeydi dayandır", Ui.RED, android.graphics.Color.WHITE, 0);
        LinearLayout.LayoutParams startLp = lp(0, WRAP, 1f);
        startLp.rightMargin = Ui.dp(this, 6);
        LinearLayout.LayoutParams stopLp = lp(0, WRAP, 1f);
        stopLp.leftMargin = Ui.dp(this, 6);
        buttons.addView(startBtn, startLp);
        buttons.addView(stopBtn, stopLp);
        LinearLayout.LayoutParams buttonsLp = lp(MATCH, WRAP, 0f);
        buttonsLp.topMargin = Ui.dp(this, 18);
        card.addView(buttons, buttonsLp);

        Button bgBtn = Ui.button(this, "Arxa plana keç", Ui.FIELD, Ui.TEXT, Ui.STROKE);
        LinearLayout.LayoutParams bgLp = lp(MATCH, WRAP, 0f);
        bgLp.topMargin = Ui.dp(this, 10);
        card.addView(bgBtn, bgLp);

        errorView = Ui.text(this, "", 13, Ui.RED, false);
        errorView.setVisibility(View.GONE);
        LinearLayout.LayoutParams errLp = lp(MATCH, WRAP, 0f);
        errLp.topMargin = Ui.dp(this, 12);
        card.addView(errorView, errLp);

        startBtn.setOnClickListener(v -> onStartClicked());
        stopBtn.setOnClickListener(v -> stopRecording());
        bgBtn.setOnClickListener(v -> moveTaskToBack(true));
    }

    private void buildSettingsCard(LinearLayout card) {
        card.addView(Ui.text(this, "Qeyd ayarları", 18, Ui.TEXT, true));

        addLabel(card, "Kamera mənbəyi");
        card.addView(new Ui.Segmented(this, new String[]{"Salon", "Face ID / DMS"},
                prefs.source() == Prefs.SRC_DMS ? 1 : 0,
                i -> prefs.setSource(i == 1 ? Prefs.SRC_DMS : Prefs.SRC_SALON)));

        addLabel(card, "Video hissəsinin müddəti");
        card.addView(new Ui.Segmented(this, new String[]{"1 dəq", "3 dəq", "5 dəq"},
                indexOf(SEG_VALUES, prefs.segmentMinutes()),
                i -> prefs.setSegmentMinutes(SEG_VALUES[i])));

        addLabel(card, "Yaddaş limiti");
        card.addView(new Ui.Segmented(this, new String[]{"512 MB", "1 GB", "1.5 GB", "2 GB"},
                indexOf(LIMIT_VALUES, prefs.limitMb()),
                i -> prefs.setLimitMb(LIMIT_VALUES[i])));

        audioSw = addSwitchRow(card, "Səsi də videoya yaz", prefs.audio());
        audioSw.setOnCheckedChangeListener((b, on) -> {
            prefs.setAudio(on);
            if (on && Build.VERSION.SDK_INT >= 23 && !hasPermission(Manifest.permission.RECORD_AUDIO)) {
                permissionForAudioOnly = true;
                requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_PERM);
            }
        });

        Switch autoSw = addSwitchRow(card, "Cihaz açılanda avtomatik başlat", prefs.autoStart());
        autoSw.setOnCheckedChangeListener((b, on) -> prefs.setAutoStart(on));

        addLabel(card, "Kamera ID (boş qalsa avtomatik)");
        EditText camId = new EditText(this);
        camId.setText(prefs.manualCameraId());
        camId.setHint("məs. 2");
        camId.setHintTextColor(Ui.MUTED);
        camId.setTextColor(Ui.TEXT);
        camId.setTextSize(15);
        camId.setSingleLine(true);
        camId.setInputType(InputType.TYPE_CLASS_TEXT);
        camId.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 10));
        camId.setBackground(Ui.box(this, Ui.FIELD, Ui.STROKE, 10));
        camId.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                prefs.setManualCameraId(s.toString());
            }
        });
        card.addView(camId, lp(MATCH, WRAP, 0f));

        String cams;
        try {
            cams = CameraHelper.describe(this);
        } catch (Exception e) {
            cams = "Kameralar yoxlana bilmədi";
        }
        TextView camInfo = Ui.text(this, cams, 12, Ui.MUTED, false);
        LinearLayout.LayoutParams camInfoLp = lp(MATCH, WRAP, 0f);
        camInfoLp.topMargin = Ui.dp(this, 6);
        card.addView(camInfo, camInfoLp);

        storageView = Ui.text(this, "", 12, Ui.MUTED, false);
        LinearLayout.LayoutParams stLp = lp(MATCH, WRAP, 0f);
        stLp.topMargin = Ui.dp(this, 14);
        card.addView(storageView, stLp);

        Button videosBtn = Ui.button(this, "Çəkiliş videolarına bax", Ui.FIELD, Ui.BLUE, Ui.BLUE);
        LinearLayout.LayoutParams vbLp = lp(MATCH, WRAP, 0f);
        vbLp.topMargin = Ui.dp(this, 10);
        card.addView(videosBtn, vbLp);
        videosBtn.setOnClickListener(v -> startActivity(new Intent(this, VideosActivity.class)));
    }

    private void addLabel(LinearLayout parent, String label) {
        TextView t = Ui.text(this, label, 13, Ui.MUTED, false);
        LinearLayout.LayoutParams p = lp(MATCH, WRAP, 0f);
        p.topMargin = Ui.dp(this, 16);
        p.bottomMargin = Ui.dp(this, 6);
        parent.addView(t, p);
    }

    private Switch addSwitchRow(LinearLayout parent, String label, boolean checked) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(Ui.text(this, label, 15, Ui.TEXT, false), lp(0, WRAP, 1f));
        Switch s = new Switch(this);
        s.setChecked(checked);
        row.addView(s);
        LinearLayout.LayoutParams p = lp(MATCH, WRAP, 0f);
        p.topMargin = Ui.dp(this, 16);
        parent.addView(row, p);
        return s;
    }

    private static int indexOf(int[] arr, int v) {
        for (int i = 0; i < arr.length; i++) {
            if (arr[i] == v) {
                return i;
            }
        }
        return 0;
    }

    // ------------------------------------------------------------------ vəziyyətin yenilənməsi

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            refresh();
            ui.postDelayed(this, 500);
        }
    };

    private void refresh() {
        int st = RecorderService.state;
        boolean busy = st != RecorderService.STATE_IDLE;

        if (st == RecorderService.STATE_RECORDING) {
            long s = (SystemClock.elapsedRealtime() - RecorderService.startedAt) / 1000L;
            timerView.setText(clock(s));
            statusView.setText("Qeyd gedir");
            statusView.setTextColor(Ui.RED);
            String f = RecorderService.currentFile;
            fileView.setText(f == null ? "" : f);
            chipView.setText("● Qeyd gedir");
            chipView.setBackground(Ui.box(this, Ui.RED, 0, 20));
        } else if (st == RecorderService.STATE_STARTING) {
            timerView.setText("00:00");
            statusView.setText("Kamera açılır…");
            statusView.setTextColor(Ui.MUTED);
            fileView.setText("Hələ aktiv fayl yoxdur");
            chipView.setText("Başlayır…");
            chipView.setBackground(Ui.box(this, Ui.BLUE, 0, 20));
        } else {
            timerView.setText("00:00");
            statusView.setText("Qeyd dayandırılıb");
            statusView.setTextColor(Ui.MUTED);
            fileView.setText("Hələ aktiv fayl yoxdur");
            chipView.setText("Dayandırılıb");
            chipView.setBackground(Ui.box(this, Ui.FIELD, Ui.STROKE, 20));
        }

        startBtn.setEnabled(!busy);
        startBtn.setAlpha(busy ? 0.4f : 1f);
        stopBtn.setEnabled(busy);
        stopBtn.setAlpha(busy ? 1f : 0.4f);

        String err = RecorderService.lastError;
        errorView.setVisibility(err == null ? View.GONE : View.VISIBLE);
        errorView.setText(err == null ? "" : err);

        File[] videos = Storage.list(this);
        long total = 0;
        for (File v : videos) {
            total += v.length();
        }
        storageView.setText(String.format(Locale.US, "Saxlanılan: %d video · %s / %s",
                videos.length, Storage.human(total), Storage.human(prefs.limitMb() * 1024L * 1024L)));
    }

    private static String clock(long s) {
        long h = s / 3600;
        long m = (s % 3600) / 60;
        long sec = s % 60;
        if (h > 0) {
            return String.format(Locale.US, "%d:%02d:%02d", h, m, sec);
        }
        return String.format(Locale.US, "%02d:%02d", m, sec);
    }

    // ------------------------------------------------------------------ qeydin idarəsi

    private boolean hasPermission(String p) {
        return Build.VERSION.SDK_INT < 23 || checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED;
    }

    private void onStartClicked() {
        if (Build.VERSION.SDK_INT >= 23) {
            List<String> need = new ArrayList<>();
            if (!hasPermission(Manifest.permission.CAMERA)) {
                need.add(Manifest.permission.CAMERA);
            }
            if (prefs.audio() && !hasPermission(Manifest.permission.RECORD_AUDIO)) {
                need.add(Manifest.permission.RECORD_AUDIO);
            }
            if (!need.isEmpty()) {
                permissionForAudioOnly = false;
                requestPermissions(need.toArray(new String[0]), REQ_PERM);
                return;
            }
        }
        startRecording();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != REQ_PERM) {
            return;
        }
        boolean cameraOk = true;
        for (int i = 0; i < permissions.length; i++) {
            boolean ok = i < grantResults.length && grantResults[i] == PackageManager.PERMISSION_GRANTED;
            if (Manifest.permission.CAMERA.equals(permissions[i])) {
                cameraOk = ok;
            }
            if (Manifest.permission.RECORD_AUDIO.equals(permissions[i]) && !ok) {
                prefs.setAudio(false);
                audioSw.setChecked(false);
                toast("Mikrofon icazəsi verilmədi, səs yazılmayacaq");
            }
        }
        boolean audioOnly = permissionForAudioOnly;
        permissionForAudioOnly = false;
        if (audioOnly) {
            return;
        }
        if (!cameraOk) {
            toast("Kamera icazəsi olmadan qeyd mümkün deyil");
            return;
        }
        startRecording();
    }

    private void startRecording() {
        if (RecorderService.state != RecorderService.STATE_IDLE) {
            return;
        }
        Intent i = new Intent(this, RecorderService.class).setAction(RecorderService.ACTION_START);
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                startForegroundService(i);
            } else {
                startService(i);
            }
        } catch (Exception e) {
            toast("Qeyd başladıla bilmədi: " + e.getMessage());
        }
    }

    private void stopRecording() {
        try {
            startService(new Intent(this, RecorderService.class).setAction(RecorderService.ACTION_STOP));
        } catch (Exception e) {
            toast("Dayandırıla bilmədi: " + e.getMessage());
        }
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show();
    }
}
