package id.desa.presensi;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothManager;
import android.bluetooth.le.BluetoothLeScanner;
import android.bluetooth.le.ScanCallback;
import android.bluetooth.le.ScanFilter;
import android.bluetooth.le.ScanResult;
import android.bluetooth.le.ScanSettings;
import android.content.Context;
import android.content.DialogInterface;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelUuid;
import android.text.InputType;
import android.text.TextUtils;
import android.text.method.PasswordTransformationMethod;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.inputmethod.EditorInfo;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadLocalRandom;

public class MainActivity extends Activity {

    private static final int REQ_LOCATION = 101;
    private static final String PREFS_NAME = "presensi_desa_prefs";
    private static final String KEY_BASE_URL = "base_url";
    private static final String KEY_STAFF = "selected_staff";
    private static final String KEY_QUEUE = "offline_queue";
    private static final String KEY_WARGA_CACHE = "warga_cache";
    private static final String KEY_WARGA_TIME = "warga_cache_time";
    private static final String KEY_ROLE = "selected_role";
    private static final String KEY_STAFF_TOKEN = "staff_token";
    private static final String KEY_STAFF_NAMA = "staff_nama_auth";
    private static final String KEY_STAFF_JABATAN = "staff_jabatan_auth";
    private static final String KEY_TOKEN_EXPIRES = "token_expires";
    private static final String KEY_OFFICE_BLE_UUID = "office_ble_uuid";
    private static final String KEY_MY_APPT = "my_appointments";

    // Server demo daring. Ganti dengan alamat server sendiri bila punya.
    private static final String ONLINE_BASE_URL = "https://Salim653.pythonanywhere.com";

    private static final int REQ_BLE_SCAN = 102;


    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private SharedPreferences prefs;
    private LocationManager locationManager;
    private LocationListener locationListener;

    // Kerangka layar
    private UiKit ui;
    private LinearLayout navBar;
    private TextView tvBarTitle;
    private View screenRoot;
    private LinearLayout panelPresensi, panelBeranda, panelJanjiWarga, panelJadwal, panelTim, panelAkun;
    private String activeTab = "";
    private int wargaFilter = 0;
    private int jadwalFilter = 0;
    private boolean apptModeSaya = false;

    // Server & diagnostik
    private EditText etBaseUrl;
    private TextView tvConnStatus;
    private TextView tvPrivacyJson;
    private LinearLayout diagSensorRows;
    private LinearLayout diagPresetRow;
    private LinearLayout diagStatusRow;

    // Presensi petugas
    private String manualStatus = "";
    private LinearLayout selfBadgeRow;
    private TextView tvSelfUpdated;
    private LinearLayout detectBanner;
    private ImageView detIcon;
    private LinearLayout detTextCol;
    private TextView tvDetectTitle;
    private TextView tvDetectSub;
    private LinearLayout sensorStrip;
    private LinearLayout presensiCta;
    private TextView tvCtaLabel;
    private TextView tvResult;
    private LinearLayout queueBanner;
    private TextView tvQueueText;
    private LinearLayout btnQueueSend;

    // Beranda warga dan tim petugas
    private TextView tvWargaMeta;
    private TextView tvHeroRatio;
    private TextView tvHeroCount;
    private TextView tvHeroHours;
    private TextView tvHeroUpdated;
    private LinearLayout heroPeopleRow;
    private LinearLayout wargaChipRow;
    private LinearLayout wargaListRows;
    private LinearLayout timListRows;
    private String wargaJsonCache = "";

    // Janji warga
    private TextView segAjukan, segSaya;
    private LinearLayout apptPill;
    private LinearLayout apptFormPanel, apptMinePanel;
    private TextView tvApptStaff;
    private EditText etApptNama;
    private EditText etApptKontak;
    private EditText etApptKeperluan;
    private TextView tvApptTanggal;
    private TextView tvApptWaktu;
    private TextView tvApptResult;
    private LinearLayout mineListRows;
    private String apptTanggal = "";
    private String apptWaktu = "09:00";
    private String apptStaff = "";

    // Jadwal petugas
    private LinearLayout jadwalChipRow;
    private LinearLayout janjiListContainer;
    private TextView tvJanjiMeta;
    private String janjiJsonCache = "";
    private ProgressBar loginProgress;

    // Akun
    private TextView tvAkunName;
    private TextView tvAkunRole;
    private TextView tvAkunStatus;
    private LinearLayout akunRows;

    // BLE
    private TextView tvBleStatus;
    private BluetoothLeScanner bleScanner;
    private boolean bleMatched = false;
    private String officeBleUuid = "";

    // Role / auth
    private String currentRole = "";
    private String authToken = "";
    private String authNama = "";
    private String authJabatan = "";
    private String lanIp = "";

    // State
    private String baseUrl = "";
    private final List<String> staffNames = new ArrayList<>();
    private double officeLat = -7.9666;
    private double officeLon = 112.6324;
    private double radiusM = 100.0;
    private String officeBssidRaw = "";
    private String jamBuka = "07:30";
    private String jamTutup = "16:00";
    private int toleransiMenit = 30;
    private boolean abaikanJamKerja = true;

    private boolean configReady = false;
    private boolean gpsReady = false;
    private double lastDistM = -1;
    private float lastAccuracyM = -1;
    private boolean lastIsMock = false;
    private String currentBssid = "";
    private String currentSsid = "";
    private boolean wifiMatched = false;
    private boolean sending = false;
    private int retryAttempt = 0;

    private final Runnable retryRunnable = new Runnable() {
        @Override
        public void run() {
            flushQueue(true);
        }
    };

    private final Runnable wargaRefreshRunnable = new Runnable() {
        @Override
        public void run() {
            boolean liveList = "beranda".equals(activeTab) || "tim".equals(activeTab);
            if (liveList && !baseUrl.isEmpty()) {
                fetchWargaDaftar(false);
                mainHandler.postDelayed(this, 5000);
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        locationManager = (LocationManager) getSystemService(LOCATION_SERVICE);

        currentRole = prefs.getString(KEY_ROLE, "");
        authToken = prefs.getString(KEY_STAFF_TOKEN, "");
        authNama = prefs.getString(KEY_STAFF_NAMA, "");
        authJabatan = prefs.getString(KEY_STAFF_JABATAN, "");

        if (currentRole.isEmpty()) {
            showRoleChooser();
            return;
        }
        if ("petugas".equals(currentRole) && !isTokenValid()) {
            showLoginScreen();
            return;
        }
        buildMainApp();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        mainHandler.removeCallbacks(retryRunnable);
        mainHandler.removeCallbacks(wargaRefreshRunnable);
        stopBleScan();
        if (locationManager != null && locationListener != null) {
            try {
                locationManager.removeUpdates(locationListener);
            } catch (Exception ignored) {}
        }
        executor.shutdownNow();
    }

    // --- Role, login, and session -------------------------------------------

    private boolean isTokenValid() {
        String token = prefs.getString(KEY_STAFF_TOKEN, "");
        if (token.isEmpty()) {
            return false;
        }
        try {
            long expires = Long.parseLong(prefs.getString(KEY_TOKEN_EXPIRES, "0"));
            return System.currentTimeMillis() < expires;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    /** Edge-to-edge: inset status bar dan navigation bar dibagi ke bar yang tepat. */
    private void applySafeInsets(final View root, final View topView, final View bottomView) {
        final int[] rb = pad(root);
        final int[] tb = pad(topView);
        final int[] bb = pad(bottomView);
        root.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public WindowInsets onApplyWindowInsets(View v, WindowInsets ins) {
                int top = ins.getSystemWindowInsetTop();
                int bot = ins.getSystemWindowInsetBottom();
                if (topView != null) {
                    topView.setPadding(tb[0], tb[1] + top, tb[2], tb[3]);
                } else {
                    root.setPadding(rb[0], rb[1] + top, rb[2], root.getPaddingBottom());
                }
                if (bottomView != null) {
                    bottomView.setPadding(bb[0], bb[1], bb[2], bb[3] + bot);
                } else {
                    root.setPadding(root.getPaddingLeft(), root.getPaddingTop(),
                            root.getPaddingRight(), rb[3] + bot);
                }
                return ins;
            }
        });
        root.requestApplyInsets();
    }

    private static int[] pad(View v) {
        return v == null
                ? new int[]{0, 0, 0, 0}
                : new int[]{v.getPaddingLeft(), v.getPaddingTop(), v.getPaddingRight(), v.getPaddingBottom()};
    }

    private LinearLayout.LayoutParams centered(int wDp, int hDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ui.dp(wDp), ui.dp(hDp));
        lp.gravity = Gravity.CENTER_HORIZONTAL;
        return lp;
    }

    private LinearLayout roleCard(int iconRes, int tileBg, int iconColor,
                                  String title, String desc, UiKit.Tap handler) {
        LinearLayout card = ui.row();
        card.setPadding(ui.dp(16), ui.dp(16), ui.dp(14), ui.dp(16));
        card.setMinimumHeight(ui.dp(78));
        card.setBackground(ui.ripple(UiKit.CARD, UiKit.GREEN_LINE, 16f));
        card.setElevation(ui.dp(1.5f));
        LinearLayout tile = ui.row();
        tile.setGravity(Gravity.CENTER);
        tile.setBackground(ui.box(tileBg, tileBg, 14f));
        tile.setLayoutParams(new LinearLayout.LayoutParams(ui.dp(46), ui.dp(46)));
        tile.addView(ui.icon(iconRes, iconColor, 23f));
        card.addView(tile);
        card.addView(ui.hspace(13));
        LinearLayout mid = ui.col();
        mid.addView(ui.text(title, UiKit.INK, 16f, true));
        mid.addView(ui.text(desc, UiKit.INK_SOFT, 12.5f, false));
        ui.weight(mid, 0);
        card.addView(mid);
        card.addView(ui.icon(R.drawable.ic_chevron, UiKit.INK_SOFT, 20f));
        ui.tap(card, handler);
        return card;
    }

    private void showRoleChooser() {
        ui = new UiKit(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(UiKit.PAPER);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_VERTICAL);
        col.setPadding(ui.dp(20), ui.dp(24), ui.dp(20), ui.dp(24));
        scroll.addView(col);
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout tileBox = ui.row();
        tileBox.setGravity(Gravity.CENTER);
        tileBox.setBackground(ui.greenTile(22f));
        tileBox.setLayoutParams(centered(68, 68));
        tileBox.setElevation(ui.dp(6));
        tileBox.addView(ui.icon(R.drawable.ic_building, Color.WHITE, 32f));
        col.addView(tileBox);
        col.addView(ui.space(18));

        TextView title = ui.text("Presensi Perangkat Desa", UiKit.INK, 23f, true);
        title.setGravity(Gravity.CENTER);
        col.addView(title);
        col.addView(ui.space(28));

        col.addView(roleCard(R.drawable.ic_work, UiKit.GREEN_SOFT, UiKit.GREEN_DARK,
                "Perangkat Desa (Petugas)", "Masuk untuk kirim presensi dan kelola jadwal janji",
                new UiKit.Tap() {
                    @Override public void onTap(View v) {
                        prefs.edit().putString(KEY_ROLE, "petugas").apply();
                        currentRole = "petugas";
                        showLoginScreen();
                    }
                }));
        col.addView(ui.space(12));

        col.addView(roleCard(R.drawable.ic_person, UiKit.BLUE_SOFT, UiKit.BLUE,
                "Warga / Masyarakat", "Cek kehadiran perangkat desa dan buat janji temu",
                new UiKit.Tap() {
                    @Override public void onTap(View v) {
                        prefs.edit().putString(KEY_ROLE, "warga").apply();
                        currentRole = "warga";
                        buildMainApp();
                    }
                }));
        col.addView(ui.space(26));

        TextView serverChip = ui.chip("Pengaturan Server (Demo)", false, new UiKit.Tap() {
            @Override public void onTap(View v) { serverSettingsDialog(); }
        });
        serverChip.setTextColor(UiKit.BLUE);
        serverChip.setBackground(ui.ripple(UiKit.BLUE_SOFT, Color.parseColor("#C6D6E8"), 20f));
        col.addView(serverChip, centeredWrap());

        setContentView(root);
        applySafeInsets(root, null, null);
    }

    private LinearLayout.LayoutParams centeredWrap() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.gravity = Gravity.CENTER_HORIZONTAL;
        return lp;
    }

    /** Dialog pemilihan server: dipakai lagi dari layar Akun dan Diagnostik. */
    private void serverSettingsDialog() {
        final EditText input = new EditText(this);
        input.setText(baseUrl.isEmpty() ? defaultBaseUrl() : baseUrl);
        input.setSingleLine(true);
        input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        input.setPadding(ui.dp(13), ui.dp(12), ui.dp(13), ui.dp(12));
        input.setBackground(ui.box(UiKit.FIELD_BG, UiKit.LINE_STRONG, 12f));

        LinearLayout body = ui.col();
        body.setPadding(ui.dp(18), ui.dp(10), ui.dp(18), 0);
        body.addView(input);
        body.addView(ui.space(12));

        LinearLayout presets = ui.row();
        String[] labels = {"Online (PA)", "Emulator", "Wi-Fi LAN"};
        String[] presetUrls = {ONLINE_BASE_URL, "http://10.0.2.2:5000", "http://" + lanAddress() + ":5000"};
        for (int i = 0; i < labels.length; i++) {
            if (i > 0) {
                presets.addView(ui.hspace(6));
            }
            final TextView chip = ui.chip(labels[i], false, null);
            final String url = presetUrls[i];
            chip.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { input.setText(url); }
            });
            presets.addView(chip);
        }
        body.addView(presets);

        new AlertDialog.Builder(this)
                .setTitle("Pengaturan Server")
                .setView(body)
                .setPositiveButton("Simpan", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) {
                        String raw = input.getText().toString().trim();
                        if (!raw.startsWith("http://") && !raw.startsWith("https://")) {
                            Toast.makeText(MainActivity.this,
                                    "URL harus diawali http:// atau https://", Toast.LENGTH_LONG).show();
                            return;
                        }
                        baseUrl = raw.replaceAll("/+$", "");
                        prefs.edit().putString(KEY_BASE_URL, baseUrl).apply();
                        if ("petugas".equals(currentRole) && !isTokenValid()) {
                            showLoginScreen();
                        } else if (!currentRole.isEmpty()) {
                            buildMainApp();
                        }
                    }
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    private void showLoginScreen() {
        ui = new UiKit(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(UiKit.PAPER);

        LinearLayout bar = ui.row();
        bar.setMinimumHeight(ui.dp(56));
        bar.setPadding(ui.dp(4), 0, ui.dp(8), 0);
        bar.setBackgroundColor(UiKit.CARD);
        bar.setElevation(ui.dp(3));
        LinearLayout back = ui.row();
        back.setGravity(Gravity.CENTER);
        back.setBackground(ui.ripple(Color.TRANSPARENT, Color.TRANSPARENT, 24f));
        back.setLayoutParams(new LinearLayout.LayoutParams(ui.dp(48), ui.dp(48)));
        back.addView(ui.icon(R.drawable.ic_back, UiKit.GREEN, 22f));
        ui.tap(back, new UiKit.Tap() {
            @Override public void onTap(View v) {
                prefs.edit().remove(KEY_ROLE).apply();
                currentRole = "";
                showRoleChooser();
            }
        });
        bar.addView(back);
        TextView barTitle = ui.text("Masuk Petugas", UiKit.INK, 17f, true);
        barTitle.setPadding(ui.dp(10), 0, 0, 0);
        ui.weight(barTitle, 0);
        bar.addView(barTitle);
        root.addView(bar);

        ScrollView scroll = new ScrollView(this);
        LinearLayout body = ui.col();
        body.setPadding(ui.dp(14), ui.dp(18), ui.dp(14), ui.dp(28));
        scroll.addView(body);
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout card = ui.card();
        card.addView(ui.text("Akun perangkat desa", UiKit.INK, 16f, true));
        card.addView(ui.space(8));
        card.addView(ui.divider(UiKit.LINE));
        card.addView(ui.space(12));

        final EditText etUser = new EditText(this);
        etUser.setHint("Nama pengguna");
        etUser.setSingleLine(true);
        etUser.setImeOptions(EditorInfo.IME_ACTION_NEXT);
        etUser.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        etUser.setBackground(null);
        card.addView(ui.field("Nama pengguna", etUser));
        card.addView(ui.space(12));

        final EditText etPass = new EditText(this);
        etPass.setHint("Kata sandi");
        etPass.setSingleLine(true);
        etPass.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        etPass.setImeOptions(EditorInfo.IME_ACTION_DONE);
        etPass.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        etPass.setTransformationMethod(PasswordTransformationMethod.getInstance());
        etPass.setBackground(null);

        final ImageView eye = ui.icon(R.drawable.ic_eye, UiKit.INK_SOFT, 22f);
        LinearLayout passRow = ui.row();
        passRow.setPadding(ui.dp(13), 0, ui.dp(5), 0);
        passRow.setMinimumHeight(ui.dp(48));
        passRow.setBackground(ui.box(UiKit.FIELD_BG, UiKit.LINE_STRONG, 12f));
        ui.weight(etPass, 0);
        passRow.addView(etPass);
        LinearLayout eyeBox = ui.row();
        eyeBox.setGravity(Gravity.CENTER);
        eyeBox.setLayoutParams(new LinearLayout.LayoutParams(ui.dp(44), ui.dp(44)));
        eyeBox.setBackground(ui.ripple(Color.TRANSPARENT, Color.TRANSPARENT, 22f));
        eyeBox.addView(eye);
        passRow.addView(eyeBox);
        final boolean[] shown = {false};
        ui.tap(eyeBox, new UiKit.Tap() {
            @Override public void onTap(View v) {
                shown[0] = !shown[0];
                if (shown[0]) {
                    etPass.setTransformationMethod(null);
                    eye.setImageResource(R.drawable.ic_eye_off);
                } else {
                    etPass.setTransformationMethod(PasswordTransformationMethod.getInstance());
                    eye.setImageResource(R.drawable.ic_eye);
                }
                etPass.setSelection(etPass.getText().length());
            }
        });
        card.addView(ui.field("Kata sandi", passRow));
        card.addView(ui.space(14));

        final TextView tvLoginStatus = ui.caption("", UiKit.INK_SOFT);
        tvLoginStatus.setGravity(Gravity.CENTER);

        final LinearLayout btnLogin = ui.primaryButton("Masuk", R.drawable.ic_upload,
                new UiKit.Tap() {
                    @Override public void onTap(View v) {
                        doStaffLogin(etUser.getText().toString().trim(),
                                etPass.getText().toString(), tvLoginStatus);
                    }
                });
        card.addView(btnLogin);
        card.addView(ui.space(10));
        loginProgress = ui.thinProgress();
        loginProgress.setVisibility(View.GONE);
        card.addView(loginProgress);
        card.addView(ui.space(8));
        card.addView(tvLoginStatus);

        etPass.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView v, int actionId, KeyEvent event) {
                btnLogin.performClick();
                return true;
            }
        });
        body.addView(card);
        body.addView(ui.space(12));

        LinearLayout serverCard = ui.card();
        LinearLayout serverLeft = ui.col();
        serverLeft.addView(ui.sectionTitle("Server aktif"));
        serverLeft.addView(ui.space(4));
        TextView serverName = ui.text(serverLabel(baseUrl), UiKit.INK, 14f, true);
        serverLeft.addView(serverName);
        serverLeft.addView(ui.space(2));
        serverLeft.addView(ui.caption(serverHost(baseUrl), UiKit.INK_SOFT));
        ui.weight(serverLeft, 0);
        LinearLayout serverRow = ui.row();
        serverRow.addView(serverLeft);
        TextView ubah = ui.chip("Ubah", false, new UiKit.Tap() {
            @Override public void onTap(View v) { serverSettingsDialog(); }
        });
        ubah.setMinimumHeight(ui.dp(36));
        serverRow.addView(ubah);
        serverCard.addView(serverRow);
        body.addView(serverCard);

        setContentView(root);
        applySafeInsets(root, bar, null);
    }

    private String serverLabel(String url) {
        if (url.isEmpty()) return "Belum dipilih";
        if (url.equals(ONLINE_BASE_URL)) return "Online (PA)";
        if (url.contains("10.0.2.2")) return "Emulator";
        if (url.startsWith("http://192.168") || url.startsWith("http://10.193")) return "Wi-Fi LAN";
        return "URL khusus";
    }

    private String serverHost(String url) {
        return url.replaceFirst("^https?://", "").replaceAll("/+$", "");
    }

    private void doStaffLogin(String username, String password, final TextView statusTv) {
        if (username.isEmpty() || password.isEmpty()) {
            statusTv.setText("Nama pengguna dan kata sandi wajib diisi.");
            statusTv.setTextColor(UiKit.RED);
            return;
        }
        final String server = baseUrl.isEmpty() ? defaultBaseUrl() : baseUrl;
        statusTv.setText("Menghubungi server...");
        statusTv.setTextColor(UiKit.INK_SOFT);

        final JSONObject body = new JSONObject();
        try {
            body.put("username", username);
            body.put("password", password);
        } catch (Exception ignored) {}

        executor.execute(() -> {
            try {
                HttpResult res = httpPostJson(server + "/api/auth/staff", body.toString());
                if (res.code >= 200 && res.code < 300) {
                    JSONObject obj = new JSONObject(res.body);
                    String token = obj.optString("token", "");
                    String nama = obj.optString("nama", "");
                    String jabatan = obj.optString("jabatan", "");
                    if (token.isEmpty()) {
                        throw new Exception("Token kosong");
                    }
                    long expires = System.currentTimeMillis() + 8L * 60L * 60L * 1000L;
                    prefs.edit()
                            .putString(KEY_STAFF_TOKEN, token)
                            .putString(KEY_STAFF_NAMA, nama)
                            .putString(KEY_STAFF_JABATAN, jabatan)
                            .putString(KEY_TOKEN_EXPIRES, String.valueOf(expires))
                            .apply();
                    mainHandler.post(() -> {
                        authToken = token;
                        authNama = nama;
                        authJabatan = jabatan;
                        baseUrl = server;
                        prefs.edit().putString(KEY_BASE_URL, server).apply();
                        buildMainApp();
                    });
                } else {
                    String msg = res.body;
                    try {
                        msg = new JSONObject(res.body).optString("error", msg);
                    } catch (Exception ignored) {}
                    final String err = msg;
                    mainHandler.post(() -> {
                        statusTv.setText(err.isEmpty() ? "Username atau password salah." : err);
                        statusTv.setTextColor(UiKit.RED);
                    });
                }
            } catch (Exception e) {
                mainHandler.post(() -> {
                    statusTv.setText("Gagal terhubung ke server: " + e.getMessage());
                    statusTv.setTextColor(UiKit.AMBER);
                });
            }
        });
    }

    private String defaultBaseUrl() {
        return isEmulatorDevice() ? "http://10.0.2.2:5000" : "http://" + lanAddress() + ":5000";
    }

    /**
     * Alamat LAN server. Dijawab server lewat /api/config supaya tidak perlu
     * menulis IP manual di aplikasi.
     */
    private String lanAddress() {
        if (!lanIp.isEmpty()) {
            return lanIp;
        }
        if (baseUrl.startsWith("http://")) {
            String rest = baseUrl.substring(7);
            int slash = rest.indexOf('/');
            String host = slash >= 0 ? rest.substring(0, slash) : rest;
            int colon = host.indexOf(':');
            String ip = colon >= 0 ? host.substring(0, colon) : host;
            if (!ip.isEmpty() && !"10.0.2.2".equals(ip)) {
                lanIp = ip;
                return lanIp;
            }
        }
        return "192.168.1.10";
    }

    private void clearRoleAndRestart() {
        prefs.edit().remove(KEY_ROLE).remove(KEY_STAFF_TOKEN)
                .remove(KEY_STAFF_NAMA).remove(KEY_STAFF_JABATAN)
                .remove(KEY_TOKEN_EXPIRES).apply();
        authToken = "";
        authNama = "";
        authJabatan = "";
        currentRole = "";
        showRoleChooser();
    }

    // --- UI Construction ----------------------------------------------------

    private void buildMainApp() {
        ui = new UiKit(this);
        final boolean staffMode = "petugas".equals(currentRole);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(UiKit.PAPER);
        screenRoot = root;

        tvBarTitle = ui.text("", UiKit.INK, 17f, true);
        tvBarTitle.setSingleLine(true);
        tvBarTitle.setPadding(ui.dp(10), 0, 0, 0);
        LinearLayout bar = ui.topBar(tvBarTitle,
                new UiKit.Tap() {
                    @Override public void onTap(View v) { showDiagnostik(); }
                },
                new UiKit.Tap() {
                    @Override public void onTap(View v) { serverSettingsDialog(); }
                });
        root.addView(bar);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout content = ui.col();
        content.setPadding(ui.dp(14), ui.dp(12), ui.dp(14), ui.dp(20));
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        panelBeranda = buildBerandaPanel();
        panelPresensi = buildPresensiPanel();
        panelJanjiWarga = buildJanjiWargaPanel();
        panelJadwal = buildJadwalPanel();
        panelTim = buildTimPanel();
        panelAkun = buildAkunPanel();
        content.addView(panelBeranda);
        content.addView(panelPresensi);
        content.addView(panelJanjiWarga);
        content.addView(panelJadwal);
        content.addView(panelTim);
        content.addView(panelAkun);

        List<UiKit.NavItem> tabs = new ArrayList<>();
        if (staffMode) {
            tabs.add(new UiKit.NavItem("presensi", "Presensi", R.drawable.ic_location));
            tabs.add(new UiKit.NavItem("jadwal", "Jadwal", R.drawable.ic_calendar));
            tabs.add(new UiKit.NavItem("tim", "Tim", R.drawable.ic_group));
            tabs.add(new UiKit.NavItem("akun", "Akun", R.drawable.ic_person));
        } else {
            tabs.add(new UiKit.NavItem("beranda", "Beranda", R.drawable.ic_building));
            tabs.add(new UiKit.NavItem("janji", "Janji Temu", R.drawable.ic_calendar));
            tabs.add(new UiKit.NavItem("info", "Info", R.drawable.ic_info));
        }
        navBar = ui.bottomNav(tabs, staffMode ? "presensi" : "beranda", new UiKit.NavSelect() {
            @Override public void onSelected(String id) { switchTab(id); }
        });
        root.addView(navBar);

        setContentView(root);
        applySafeInsets(root, bar, navBar);

        loadSavedPrefs();
        switchTab(staffMode ? "presensi" : "beranda");
        if (!baseUrl.isEmpty()) {
            connectToServer();
        }
    }

    // --- Panel: Beranda warga ------------------------------------------------

    private LinearLayout buildBerandaPanel() {
        LinearLayout panel = ui.col();
        panel.setVisibility(View.GONE);

        LinearLayout hero = ui.col();
        hero.setBackground(ui.box(UiKit.CARD, UiKit.LINE, 18f));
        hero.setElevation(ui.dp(3));

        float r = ui.dp(18f);
        GradientDrawable heroTop = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT, new int[]{UiKit.GREEN, UiKit.GREEN_DARK});
        heroTop.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        LinearLayout topRow = ui.row();
        topRow.setBackground(heroTop);
        topRow.setPadding(ui.dp(14), ui.dp(12), ui.dp(12), ui.dp(12));
        topRow.addView(ui.icon(R.drawable.ic_building, Color.WHITE, 20f));
        topRow.addView(ui.hspace(10));
        topRow.addView(vertLine(Color.parseColor("#52FFFFFF"), 16));
        topRow.addView(ui.hspace(10));
        TextView brand = ui.text("Kehadiran Perangkat", Color.WHITE, 14.5f, true);
        ui.weight(brand, 0);
        topRow.addView(brand);
        LinearLayout live = ui.row();
        live.setPadding(ui.dp(10), ui.dp(4), ui.dp(10), ui.dp(4));
        live.setBackground(ui.solid(Color.parseColor("#29FFFFFF"), 999f));
        live.addView(ui.solidDot(Color.parseColor("#6EE7A0"), 7));
        live.addView(ui.hspace(6));
        live.addView(ui.text("Live", Color.WHITE, 11.5f, true));
        topRow.addView(live);
        hero.addView(topRow);

        LinearLayout mid = ui.row();
        mid.setPadding(ui.dp(14), ui.dp(14), ui.dp(14), ui.dp(13));
        LinearLayout ratio = ui.col();
        ratio.setPadding(0, 0, ui.dp(14), 0);
        tvHeroRatio = ui.text("-/-", UiKit.GREEN_DARK, 32f, true);
        ratio.addView(tvHeroRatio);
        ratio.addView(ui.space(4));
        ratio.addView(ui.text("Perangkat Hadir", UiKit.INK, 12f, true));
        mid.addView(ratio);
        mid.addView(vertLine(UiKit.LINE, 44));
        mid.addView(ui.hspace(14));
        LinearLayout vis = ui.col();
        heroPeopleRow = ui.row();
        vis.addView(heroPeopleRow);
        vis.addView(ui.space(8));
        tvHeroCount = ui.text("Memuat daftar perangkat...", UiKit.INK, 12f, true);
        vis.addView(tvHeroCount);
        ui.weight(vis, 0);
        mid.addView(vis);
        hero.addView(mid);

        LinearLayout foot = ui.row();
        foot.setBackground(ui.solid(UiKit.GREEN_SOFT, 0f));
        foot.setPadding(ui.dp(12), ui.dp(9), ui.dp(12), ui.dp(9));
        foot.addView(ui.icon(R.drawable.ic_clock, UiKit.GREEN_DARK, 14f));
        foot.addView(ui.hspace(5));
        tvHeroHours = ui.text("07.30 - 16.00", UiKit.GREEN_DARK, 11.5f, true);
        foot.addView(tvHeroHours);
        foot.addView(ui.hspace(8));
        foot.addView(vertLine(Color.parseColor("#BFD7C9"), 13));
        foot.addView(ui.hspace(8));
        foot.addView(ui.icon(R.drawable.ic_refresh, UiKit.GREEN_DARK, 14f));
        foot.addView(ui.hspace(5));
        tvHeroUpdated = ui.text("Diperbarui: -", UiKit.GREEN_DARK, 11.5f, true);
        foot.addView(tvHeroUpdated);
        hero.addView(foot);

        panel.addView(hero);
        panel.addView(ui.space(11));

        wargaChipRow = ui.row();
        panel.addView(wargaChipRow);
        panel.addView(ui.space(11));

        wargaListRows = ui.col();
        panel.addView(wargaListRows);
        return panel;
    }

    private View vertLine(int color, int heightDp) {
        View v = new View(this);
        v.setBackgroundColor(color);
        v.setLayoutParams(new LinearLayout.LayoutParams(ui.dp(1), ui.dp(heightDp)));
        return v;
    }

    // --- Panel: Presensi petugas ---------------------------------------------

    private LinearLayout buildPresensiPanel() {
        LinearLayout panel = ui.col();
        panel.setVisibility(View.GONE);

        LinearLayout prof = ui.accentCard(UiKit.GREEN);
        LinearLayout profRow = ui.row();
        profRow.addView(ui.avatar(UiKit.initials(authNama), UiKit.GREEN_DARK, UiKit.GREEN_SOFT,
                UiKit.GREEN_LINE, 46f));
        profRow.addView(ui.hspace(12));
        LinearLayout profMid = ui.col();
        profMid.addView(ui.text(authNama, UiKit.INK, 16f, true));
        profMid.addView(ui.text(authJabatan, UiKit.INK_SOFT, 12f, false));
        ui.weight(profMid, 0);
        profRow.addView(profMid);
        prof.addView(profRow);
        prof.addView(ui.space(11));
        prof.addView(ui.divider(UiKit.LINE));
        prof.addView(ui.space(11));
        selfBadgeRow = ui.row();
        tvSelfUpdated = ui.text("", UiKit.INK_SOFT, 12f, false);
        tvSelfUpdated.setGravity(Gravity.END);
        ui.weight(tvSelfUpdated, 0);
        selfBadgeRow.addView(ui.statusBadge("Memeriksa...", UiKit.NEUTRAL_INK, UiKit.NEUTRAL));
        selfBadgeRow.addView(tvSelfUpdated);
        prof.addView(selfBadgeRow);
        panel.addView(prof);
        panel.addView(ui.space(11));

        detectBanner = ui.row();
        detectBanner.setGravity(Gravity.TOP);
        detectBanner.setPadding(ui.dp(13), ui.dp(12), ui.dp(13), ui.dp(12));
        detectBanner.setBackground(ui.box(UiKit.NEUTRAL, UiKit.NEUTRAL, 16f));
        detIcon = ui.icon(R.drawable.ic_location, UiKit.NEUTRAL_INK, 21f);
        detectBanner.addView(detIcon);
        detectBanner.addView(ui.hspace(11));
        detTextCol = ui.col();
        tvDetectTitle = ui.text("Menyiapkan sensor...", UiKit.NEUTRAL_INK, 13.5f, true);
        tvDetectSub = ui.text("Hubungkan ke server untuk mulai mendeteksi.",
                UiKit.NEUTRAL_INK, 12f, false);
        detTextCol.addView(tvDetectTitle);
        detTextCol.addView(tvDetectSub);
        ui.weight(detTextCol, 0);
        detectBanner.addView(detTextCol);
        LinearLayout detRefresh = ui.row();
        detRefresh.setGravity(Gravity.CENTER);
        detRefresh.setLayoutParams(new LinearLayout.LayoutParams(ui.dp(40), ui.dp(40)));
        detRefresh.setBackground(ui.ripple(Color.TRANSPARENT, Color.TRANSPARENT, 20f));
        detRefresh.addView(ui.icon(R.drawable.ic_refresh, UiKit.NEUTRAL_INK, 20f));
        ui.tap(detRefresh, new UiKit.Tap() {
            @Override public void onTap(View v) { refreshSensorsNow(); }
        });
        detectBanner.addView(detRefresh);
        panel.addView(detectBanner);
        panel.addView(ui.space(11));

        sensorStrip = ui.sensorStrip(false, false, false, new UiKit.Tap() {
            @Override public void onTap(View v) { showDiagnostik(); }
        });
        panel.addView(sensorStrip);
        panel.addView(ui.space(12));

        presensiCta = ui.primaryButton("Check-in: Ada di Balai Desa", R.drawable.ic_upload,
                new UiKit.Tap() {
                    @Override public void onTap(View v) {
                        manualStatus = "";
                        submitPresence();
                    }
                });
        tvCtaLabel = UiKit.labelOf(presensiCta);
        panel.addView(presensiCta);
        panel.addView(ui.space(12));
        panel.addView(ui.sectionTitle("Atau pilih status lain"));
        panel.addView(ui.space(8));

        LinearLayout grid1 = ui.row();
        LinearLayout dinas = ui.quickAction(R.drawable.ic_car, "Dinas Luar", "Tugas di luar",
                UiKit.AMBER_ACCENT, new UiKit.Tap() {
                    @Override public void onTap(View v) { sendManual("dinas_luar"); }
                });
        LinearLayout izin = ui.quickAction(R.drawable.ic_calendar, "Izin", "Berhalangan",
                UiKit.BLUE_ACCENT, new UiKit.Tap() {
                    @Override public void onTap(View v) { sendManual("izin"); }
                });
        grid1.addView(dinas);
        grid1.addView(ui.hspace(10));
        grid1.addView(izin);
        panel.addView(grid1);
        panel.addView(ui.space(10));

        LinearLayout grid2 = ui.row();
        LinearLayout sakit = ui.quickAction(R.drawable.ic_heart, "Sakit", "Istirahat sakit",
                UiKit.PURPLE_ACCENT, new UiKit.Tap() {
                    @Override public void onTap(View v) { sendManual("sakit"); }
                });
        LinearLayout tidak = ui.quickAction(R.drawable.ic_close, "Tidak Ada", "Sudah pulang",
                UiKit.RED_ACCENT, new UiKit.Tap() {
                    @Override public void onTap(View v) { sendManual("tidak"); }
                });
        grid2.addView(sakit);
        grid2.addView(ui.hspace(10));
        grid2.addView(tidak);
        panel.addView(grid2);
        panel.addView(ui.space(12));

        queueBanner = ui.row();
        queueBanner.setGravity(Gravity.TOP);
        queueBanner.setPadding(ui.dp(13), ui.dp(12), ui.dp(13), ui.dp(12));
        queueBanner.setVisibility(View.GONE);
        queueBanner.addView(ui.icon(R.drawable.ic_warning, UiKit.AMBER, 20f));
        queueBanner.addView(ui.hspace(11));
        LinearLayout qText = ui.col();
        tvQueueText = ui.text("", UiKit.AMBER, 13.5f, true);
        qText.addView(tvQueueText);
        qText.addView(ui.text("Jaringan putus. Tersimpan aman di HP.", UiKit.AMBER, 12f, false));
        ui.weight(qText, 0);
        queueBanner.addView(qText);
        btnQueueSend = ui.row();
        btnQueueSend.setGravity(Gravity.CENTER);
        btnQueueSend.setMinimumHeight(ui.dp(36));
        btnQueueSend.setPadding(ui.dp(14), 0, ui.dp(14), 0);
        btnQueueSend.setBackground(ui.ripple(UiKit.GREEN, UiKit.GREEN, 18f));
        btnQueueSend.addView(ui.text("Kirim", Color.WHITE, 12.5f, true));
        ui.tap(btnQueueSend, new UiKit.Tap() {
            @Override public void onTap(View v) { flushQueue(false); }
        });
        queueBanner.addView(btnQueueSend);
        panel.addView(queueBanner);

        tvResult = ui.caption("", UiKit.INK_SOFT);
        tvResult.setPadding(0, ui.dp(8), 0, 0);
        panel.addView(tvResult);
        return panel;
    }

    // --- Panel: Janji warga ---------------------------------------------------

    private LinearLayout buildJanjiWargaPanel() {
        LinearLayout panel = ui.col();
        panel.setVisibility(View.GONE);

        panel.addView(ui.pageHeader("Janji Temu", "Ajukan jadwal dengan perangkat desa",
                R.drawable.ic_calendar_plus, new UiKit.Tap() {
                    @Override public void onTap(View v) {
                        if (apptModeSaya) {
                            fetchTrackedAppointments();
                        }
                    }
                }));
        panel.addView(ui.space(12));

        segAjukan = ui.text("Ajukan Janji", Color.WHITE, 13f, true);
        segAjukan.setSingleLine(true);
        segSaya = ui.text("Janji Saya", UiKit.INK_SOFT, 13f, true);
        segSaya.setSingleLine(true);
        apptPill = ui.row();
        apptPill.setBackground(ui.solid(Color.parseColor("#E9E6DF"), 999f));
        apptPill.setPadding(ui.dp(4), ui.dp(4), ui.dp(4), ui.dp(4));
        View segA = ui.segmentCell(segAjukan, true, new UiKit.Tap() {
            @Override public void onTap(View v) { setApptMode(false); }
        });
        View segB = ui.segmentCell(segSaya, false, new UiKit.Tap() {
            @Override public void onTap(View v) { setApptMode(true); }
        });
        apptPill.addView(segA);
        apptPill.addView(ui.hspace(4));
        apptPill.addView(segB);
        panel.addView(apptPill);
        panel.addView(ui.space(12));

        apptFormPanel = ui.card();
        apptFormPanel.addView(ui.field("Perangkat yang dituju", staffPickerCell()));
        apptFormPanel.addView(ui.space(12));
        etApptNama = formInput("Nama Anda", InputType.TYPE_CLASS_TEXT, false);
        apptFormPanel.addView(ui.field("Nama Anda", etApptNama));
        apptFormPanel.addView(ui.space(12));
        etApptKontak = formInput("08xxxxxxxxxx", InputType.TYPE_CLASS_PHONE, false);
        apptFormPanel.addView(ui.field("Nomor WA / Telepon", etApptKontak));
        apptFormPanel.addView(ui.space(12));

        LinearLayout waktuRow = ui.row();
        LinearLayout tanggalBox = ui.col();
        tanggalBox.addView(ui.text("Tanggal", UiKit.INK_SOFT, 12f, true));
        tanggalBox.addView(ui.space(5));
        View tanggalCell = pickerCell("Pilih tanggal", R.drawable.ic_calendar, new UiKit.Tap() {
            @Override public void onTap(View v) { pickApptDate(); }
        });
        ui.weight(tanggalCell, 0);
        tanggalBox.addView(tanggalCell);
        LinearLayout jamBox = ui.col();
        jamBox.addView(ui.text("Jam", UiKit.INK_SOFT, 12f, true));
        jamBox.addView(ui.space(5));
        View jamCell = pickerCell("Pilih jam", R.drawable.ic_clock, new UiKit.Tap() {
            @Override public void onTap(View v) { pickApptTime(); }
        });
        ui.weight(jamCell, 0);
        jamBox.addView(jamCell);
        waktuRow.addView(tanggalBox);
        waktuRow.addView(ui.hspace(10));
        waktuRow.addView(jamBox);
        tvApptTanggal = (TextView) tanggalCell.getTag();
        tvApptWaktu = (TextView) jamCell.getTag();
        apptFormPanel.addView(waktuRow);
        apptFormPanel.addView(ui.space(12));

        etApptKeperluan = formInput("Uraian keperluan", InputType.TYPE_CLASS_TEXT, true);
        apptFormPanel.addView(ui.field("Keperluan", etApptKeperluan));
        apptFormPanel.addView(ui.space(14));
        apptFormPanel.addView(ui.primaryButton("Kirim Janji Temu", 0, new UiKit.Tap() {
            @Override public void onTap(View v) { submitAppointment(); }
        }));
        apptFormPanel.addView(ui.space(10));
        tvApptResult = ui.caption("", UiKit.INK_SOFT);
        tvApptResult.setGravity(Gravity.CENTER);
        apptFormPanel.addView(tvApptResult);
        apptFormPanel.addView(ui.space(8));
        apptFormPanel.addView(ui.caption(
                "Nomor HP hanya dapat dilihat admin, tidak dibagikan ke publik.", UiKit.INK_SOFT));
        panel.addView(apptFormPanel);

        apptMinePanel = ui.col();
        apptMinePanel.setVisibility(View.GONE);
        mineListRows = ui.col();
        apptMinePanel.addView(mineListRows);
        panel.addView(apptMinePanel);
        return panel;
    }

    /** Baris pilihan perangkat, memakai dialog petugas dari server. */
    private LinearLayout staffPickerCell() {
        LinearLayout cell = pickerCell("Pilih perangkat", R.drawable.ic_chevron_down,
                new UiKit.Tap() {
                    @Override public void onTap(View v) { pickApptStaff(); }
                });
        tvApptStaff = (TextView) cell.getTag();
        return cell;
    }

    private LinearLayout pickerCell(String label, int iconRes, UiKit.Tap handler) {
        LinearLayout cell = ui.row();
        cell.setMinimumHeight(ui.dp(48));
        cell.setPadding(ui.dp(13), 0, ui.dp(8), 0);
        cell.setBackground(ui.ripple(UiKit.FIELD_BG, UiKit.LINE_STRONG, 12f));
        TextView tv = ui.text(label, UiKit.INK, 14f, true);
        tv.setSingleLine(true);
        ui.weight(tv, 0);
        cell.addView(tv);
        cell.addView(ui.icon(iconRes, UiKit.GREEN, 19f));
        cell.setTag(tv);
        ui.tap(cell, handler);
        return cell;
    }

    private EditText formInput(String hint, int inputType, boolean multiline) {
        EditText et = new EditText(this);
        et.setHint(hint);
        et.setInputType(inputType);
        et.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        et.setBackground(null);
        if (multiline) {
            et.setMinLines(3);
            et.setMaxLines(4);
            et.setGravity(Gravity.TOP | Gravity.START);
            et.setPadding(ui.dp(13), ui.dp(12), ui.dp(13), ui.dp(12));
        } else {
            et.setSingleLine(true);
            et.setPadding(ui.dp(13), 0, ui.dp(13), 0);
        }
        return et;
    }

    private void setApptMode(boolean saya) {
        apptModeSaya = saya;
        apptFormPanel.setVisibility(saya ? View.GONE : View.VISIBLE);
        apptMinePanel.setVisibility(saya ? View.VISIBLE : View.GONE);
        ui.styleSegment(segAjukan, !saya);
        ui.styleSegment(segSaya, saya);
        if (saya) {
            fetchTrackedAppointments();
        }
    }

    // --- Panel: Jadwal petugas --------------------------------------------------

    private LinearLayout buildJadwalPanel() {
        LinearLayout panel = ui.col();
        panel.setVisibility(View.GONE);

        panel.addView(ui.pageHeader("Jadwal Janji", "Permintaan janji temu untuk Anda",
                R.drawable.ic_calendar, new UiKit.Tap() {
                    @Override public void onTap(View v) { fetchMyAppointments(); }
                }));
        panel.addView(ui.space(12));

        jadwalChipRow = ui.row();
        panel.addView(jadwalChipRow);
        panel.addView(ui.space(11));

        tvJanjiMeta = ui.caption("", UiKit.INK_SOFT);
        panel.addView(tvJanjiMeta);
        panel.addView(ui.space(8));

        janjiListContainer = ui.col();
        panel.addView(janjiListContainer);
        return panel;
    }

    // --- Panel: Tim petugas -----------------------------------------------------

    private LinearLayout buildTimPanel() {
        LinearLayout panel = ui.col();
        panel.setVisibility(View.GONE);

        panel.addView(ui.pageHeader("Tim Perangkat Desa", "Kehadiran tercatat hari ini",
                R.drawable.ic_group, new UiKit.Tap() {
                    @Override public void onTap(View v) { fetchWargaDaftar(true); }
                }));
        panel.addView(ui.space(12));
        timListRows = ui.col();
        panel.addView(timListRows);
        return panel;
    }

    // --- Panel: Akun / Info -----------------------------------------------------

    private LinearLayout buildAkunPanel() {
        LinearLayout panel = ui.col();
        panel.setVisibility(View.GONE);
        final boolean staffMode = "petugas".equals(currentRole);

        LinearLayout prof = ui.card();
        LinearLayout row = ui.row();
        row.addView(ui.avatar(staffMode ? UiKit.initials(authNama) : "W",
                UiKit.GREEN_DARK, UiKit.GREEN_SOFT, UiKit.GREEN_LINE, 48f));
        row.addView(ui.hspace(12));
        LinearLayout mid = ui.col();
        mid.addView(ui.text(staffMode ? authNama : "Warga / Masyarakat", UiKit.INK, 16f, true));
        mid.addView(ui.text(staffMode ? authJabatan : "Melihat status dan mengajukan janji",
                UiKit.INK_SOFT, 12f, false));
        ui.weight(mid, 0);
        row.addView(mid);
        prof.addView(row);
        panel.addView(prof);
        panel.addView(ui.space(12));

        LinearLayout jam = ui.card();
        jam.addView(ui.sectionTitle("Jam Layanan Balai Desa"));
        jam.addView(ui.space(8));
        jam.addView(ui.kvRow("Senin - Jumat", jamBuka + " - " + jamTutup + " WIB"));
        jam.addView(ui.divider(UiKit.LINE));
        jam.addView(ui.kvRow("Toleransi sistem", toleransiMenit + " menit"));
        jam.addView(ui.divider(UiKit.LINE));
        jam.addView(ui.kvRow("Radius balai", Math.round(radiusM) + " m"));
        panel.addView(jam);
        panel.addView(ui.space(12));

        LinearLayout menu = ui.card();
        menu.setPadding(0, 0, 0, 0);
        menu.addView(ui.menuRow(R.drawable.ic_shield, "Diagnostik & Bukti Privasi",
                "Sensor lokal dan payload tanpa koordinat", new UiKit.Tap() {
                    @Override public void onTap(View v) { showDiagnostik(); }
                }));
        menu.addView(ui.divider(UiKit.LINE));
        menu.addView(ui.menuRow(R.drawable.ic_settings, "Pengaturan Server (Demo)",
                serverLabel(baseUrl) + " · " + serverHost(baseUrl), new UiKit.Tap() {
                    @Override public void onTap(View v) { serverSettingsDialog(); }
                }));
        panel.addView(menu);
        panel.addView(ui.space(14));

        panel.addView(ui.secondaryButton(staffMode ? "Keluar" : "Ganti Peran",
                R.drawable.ic_back, UiKit.RED, Color.parseColor("#F2CFC6"),
                new UiKit.Tap() {
                    @Override public void onTap(View v) { clearRoleAndRestart(); }
                }));
        return panel;
    }

    // --- Layar Diagnostik -------------------------------------------------------

    private void showDiagnostik() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(UiKit.PAPER);

        LinearLayout bar = ui.row();
        bar.setMinimumHeight(ui.dp(56));
        bar.setPadding(ui.dp(4), 0, ui.dp(8), 0);
        bar.setBackgroundColor(UiKit.GREEN_DARK);
        bar.setElevation(ui.dp(3));
        LinearLayout back = ui.row();
        back.setGravity(Gravity.CENTER);
        back.setLayoutParams(new LinearLayout.LayoutParams(ui.dp(48), ui.dp(48)));
        back.setBackground(ui.ripple(Color.TRANSPARENT, Color.TRANSPARENT, 24f));
        back.addView(ui.icon(R.drawable.ic_back, Color.WHITE, 22f));
        ui.tap(back, new UiKit.Tap() {
            @Override public void onTap(View v) {
                buildMainApp();
                switchTab(activeTab);
            }
        });
        bar.addView(back);
        TextView t = ui.text("Diagnostik Demo", Color.WHITE, 17f, true);
        t.setPadding(ui.dp(10), 0, 0, 0);
        ui.weight(t, 0);
        bar.addView(t);
        root.addView(bar);

        ScrollView scroll = new ScrollView(this);
        LinearLayout body = ui.col();
        body.setPadding(ui.dp(14), ui.dp(12), ui.dp(14), ui.dp(24));
        scroll.addView(body);
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout srv = ui.card();
        srv.addView(ui.sectionTitle("Alamat Server"));
        srv.addView(ui.space(8));
        etBaseUrl = new EditText(this);
        etBaseUrl.setText(baseUrl);
        etBaseUrl.setSingleLine(true);
        etBaseUrl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        etBaseUrl.setPadding(ui.dp(13), ui.dp(12), ui.dp(13), ui.dp(12));
        etBaseUrl.setBackground(ui.box(UiKit.FIELD_BG, UiKit.LINE_STRONG, 12f));
        srv.addView(etBaseUrl);
        srv.addView(ui.space(10));
        srv.addView(presetRow());
        srv.addView(ui.space(10));
        srv.addView(ui.secondaryButton("Simpan & Uji Koneksi", 0, UiKit.GREEN_DARK,
                UiKit.LINE_STRONG, new UiKit.Tap() {
                    @Override public void onTap(View v) { connectToServer(); }
                }));
        srv.addView(ui.space(10));
        tvConnStatus = ui.caption("", UiKit.INK_SOFT);
        srv.addView(tvConnStatus);
        body.addView(srv);
        body.addView(ui.space(12));

        LinearLayout sensors = ui.card();
        sensors.addView(ui.sectionTitle("Sensor Lokal (Hanya Petugas)"));
        sensors.addView(ui.space(6));
        diagSensorRows = ui.col();
        sensors.addView(diagSensorRows);
        body.addView(sensors);
        body.addView(ui.space(12));

        updateDiagSensorRows();

        LinearLayout priv = ui.card();
        priv.addView(ui.sectionTitle("Inspektur Privasi - Body JSON"));
        priv.addView(ui.space(8));
        priv.addView(ui.caption("Header: Authorization: Bearer <token>", UiKit.INK_SOFT));
        priv.addView(ui.space(8));
        tvPrivacyJson = ui.caption("{}", Color.parseColor("#BFE3CE"));
        tvPrivacyJson.setTypeface(Typeface.MONOSPACE, Typeface.NORMAL);
        tvPrivacyJson.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        tvPrivacyJson.setBackground(ui.box(Color.parseColor("#0F1512"),
                Color.parseColor("#0F1512"), 12f));
        tvPrivacyJson.setPadding(ui.dp(12), ui.dp(11), ui.dp(12), ui.dp(11));
        priv.addView(tvPrivacyJson);
        priv.addView(ui.space(10));
        priv.addView(ui.solidBadge("Tanpa latitude / longitude", UiKit.GREEN_DARK, UiKit.GREEN_SOFT));
        priv.addView(ui.space(6));
        priv.addView(ui.solidBadge("Tanpa BSSID Wi-Fi", UiKit.GREEN_DARK, UiKit.GREEN_SOFT));
        priv.addView(ui.space(6));
        priv.addView(ui.solidBadge("Tanpa UUID BLE", UiKit.GREEN_DARK, UiKit.GREEN_SOFT));
        body.addView(priv);

        setContentView(root);
        applySafeInsets(root, bar, null);
        updatePrivacyPreview();
    }

    private LinearLayout presetRow() {
        LinearLayout row = ui.row();
        String[] labels = {"Online (PA)", "Emulator", "Wi-Fi LAN"};
        String[] urls = {ONLINE_BASE_URL, "http://10.0.2.2:5000", "http://" + lanAddress() + ":5000"};
        for (int i = 0; i < labels.length; i++) {
            if (i > 0) {
                row.addView(ui.hspace(6));
            }
            final TextView chip = ui.chip(labels[i], urls[i].equals(baseUrl), null);
            chip.setMinimumHeight(ui.dp(34));
            final String url = urls[i];
            chip.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    etBaseUrl.setText(url);
                    for (int j = 0; j < row.getChildCount(); j++) {
                        if (row.getChildAt(j) instanceof TextView) {
                            TextView c = (TextView) row.getChildAt(j);
                            boolean on = c == chip;
                            c.setTextColor(on ? Color.WHITE : UiKit.INK_SOFT);
                            c.setBackground(ui.ripple(on ? UiKit.GREEN : UiKit.CARD,
                                    on ? UiKit.GREEN : UiKit.LINE_STRONG, 20f));
                        }
                    }
                }
            });
            row.addView(chip);
        }
        return row;
    }

    private void updateDiagSensorRows() {
        if (diagSensorRows == null) {
            return;
        }
        diagSensorRows.removeAllViews();
        diagSensorRows.addView(ui.kvRow("Jarak Haversine",
                lastDistM < 0 ? "Belum terbaca" : Math.round(lastDistM) + " m dari pusat balai"));
        diagSensorRows.addView(ui.divider(UiKit.LINE));
        diagSensorRows.addView(ui.kvRow("Akurasi GPS",
                lastAccuracyM < 0 ? "Belum terbaca"
                        : Math.round(lastAccuracyM) + " m (batas 75 m)"));
        diagSensorRows.addView(ui.divider(UiKit.LINE));
        diagSensorRows.addView(ui.kvRow("Wi-Fi terhubung",
                wifiMatched ? "BSSID cocok balai"
                        : (currentBssid.isEmpty() ? "Belum terhubung Wi-Fi" : "BSSID berbeda")));
        diagSensorRows.addView(ui.divider(UiKit.LINE));
        diagSensorRows.addView(ui.kvRow("Beacon BLE", bleMatched ? "Ditemukan" : "Belum aktif"));
        diagSensorRows.addView(ui.divider(UiKit.LINE));
        diagSensorRows.addView(ui.kvRow("Mock GPS", lastIsMock ? "Terdeteksi" : "Tidak terdeteksi"));
        diagSensorRows.addView(ui.divider(UiKit.LINE));
        diagSensorRows.addView(ui.kvRow("Radius balai", Math.round(radiusM) + " m"));
    }

    /** Perbarui strip indikator sensor tanpa membangun ulang seluruh panel. */
    private void refreshSensorStrip() {
        if (sensorStrip == null || presensiCta == null) {
            return;
        }
        ViewGroup parent = (ViewGroup) sensorStrip.getParent();
        if (parent == null) {
            return;
        }
        int index = parent.indexOfChild(sensorStrip);
        parent.removeViewAt(index);
        sensorStrip = ui.sensorStrip(gpsReady, wifiMatched, bleMatched, new UiKit.Tap() {
            @Override public void onTap(View v) { showDiagnostik(); }
        });
        parent.addView(sensorStrip, index);
        updateDetectBanner();
    }

    private void updateDetectBanner() {
        if (detectBanner == null) {
            return;
        }
        int bg;
        int fg;
        String title;
        String sub;
        if (baseUrl.isEmpty() || !configReady) {
            bg = UiKit.NEUTRAL;
            fg = UiKit.NEUTRAL_INK;
            title = "Menyiapkan server dan sensor...";
            sub = "Pilih server lewat ikon Pengaturan bila belum terhubung.";
        } else if (wifiMatched) {
            bg = UiKit.GREEN_SOFT;
            fg = Color.parseColor("#123F2C");
            title = "Anda terdeteksi di area Balai Desa";
            sub = "Sumber: Wi-Fi balai desa";
        } else if (bleMatched) {
            bg = UiKit.GREEN_SOFT;
            fg = Color.parseColor("#123F2C");
            title = "Anda terdeteksi di area Balai Desa";
            sub = "Sumber: Beacon BLE balai";
        } else if (lastIsMock) {
            bg = UiKit.AMBER_SOFT;
            fg = Color.parseColor("#6B4A00");
            title = "Lokasi simulasi terdeteksi";
            sub = "Pakai Wi-Fi balai atau pilih status manual.";
        } else if (gpsReady && lastDistM >= 0 && lastDistM <= radiusM) {
            bg = UiKit.GREEN_SOFT;
            fg = Color.parseColor("#123F2C");
            title = "Anda terdeteksi di area Balai Desa";
            sub = "Sumber: GPS akurat";
        } else if (gpsReady) {
            bg = UiKit.RED_SOFT;
            fg = Color.parseColor("#7C2717");
            title = "Anda berada di luar area Balai Desa";
            sub = "Masih bisa kirim status manual.";
        } else {
            bg = UiKit.AMBER_SOFT;
            fg = Color.parseColor("#6B4A00");
            title = "Mendeteksi lokasi...";
            sub = "Izin lokasi diperlukan untuk deteksi otomatis.";
        }
        detectBanner.setBackground(ui.box(bg, bg, 16f));
        detIcon.setColorFilter(fg);
        tvDetectTitle.setText(title);
        tvDetectTitle.setTextColor(fg);
        tvDetectSub.setText(sub);
        tvDetectSub.setTextColor(fg);
        ((ImageView) ((LinearLayout) detectBanner.getChildAt(3)).getChildAt(0))
                .setColorFilter(fg);
        updateSelfBadge();
    }

    private void updateSelfBadge() {
        if (selfBadgeRow == null) {
            return;
        }
        String status = lastSentStatus.isEmpty() ? computeStatusAndSource()[0] : lastSentStatus;
        boolean hadir = "hadir".equals(status);
        selfBadgeRow.removeAllViews();
        selfBadgeRow.addView(ui.statusBadge(badgeLabelFor(status),
                hadir ? UiKit.GREEN_DARK : UiKit.NEUTRAL_INK,
                hadir ? UiKit.GREEN_SOFT : UiKit.NEUTRAL));
        tvSelfUpdated = ui.text("Diperbarui " + nowClock(), UiKit.INK_SOFT, 12f, false);
        tvSelfUpdated.setGravity(Gravity.END);
        ui.weight(tvSelfUpdated, 0);
        selfBadgeRow.addView(tvSelfUpdated);
        tvCtaLabel.setText(hadir ? "Check-in: Ada di Balai Desa" : "Konfirmasi Hadir Manual");
    }

    private String badgeLabelFor(String status) {
        if ("hadir".equals(status)) return "Ada di Balai Desa";
        if ("dinas_luar".equals(status)) return "Dinas Luar";
        if ("izin".equals(status)) return "Izin";
        if ("sakit".equals(status)) return "Sakit";
        if ("tidak".equals(status)) return "Tidak Ada";
        return "Belum tercatat";
    }

    private static String nowClock() {
        return LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"));
    }

    private void refreshSensorsNow() {
        pullLastKnownLocation();
        updateWifiStatus();
        startBleScan();
        updatePrivacyPreview();
        Toast.makeText(this, "Sensor diperbarui", Toast.LENGTH_SHORT).show();
    }

    private void sendManual(String status) {
        manualStatus = status;
        submitPresence();
    }

    /** Ganti satu baris chip dengan versi baru yang angkanya sudah diperbarui. */
    private LinearLayout parentSwap(View oldView, LinearLayout replacement) {
        ViewGroup parent = (ViewGroup) oldView.getParent();
        if (parent == null) {
            return replacement;
        }
        int index = parent.indexOfChild(oldView);
        parent.removeViewAt(index);
        parent.addView(replacement, index);
        return replacement;
    }

    private void switchTab(String which) {
        activeTab = which;
        boolean staffMode = "petugas".equals(currentRole);
        panelPresensi.setVisibility("presensi".equals(which) ? View.VISIBLE : View.GONE);
        panelBeranda.setVisibility("beranda".equals(which) ? View.VISIBLE : View.GONE);
        panelJanjiWarga.setVisibility("janji".equals(which) ? View.VISIBLE : View.GONE);
        panelJadwal.setVisibility("jadwal".equals(which) ? View.VISIBLE : View.GONE);
        panelTim.setVisibility("tim".equals(which) ? View.VISIBLE : View.GONE);
        panelAkun.setVisibility(("akun".equals(which) || "info".equals(which))
                ? View.VISIBLE : View.GONE);

        if (tvBarTitle != null) {
            if ("presensi".equals(which)) tvBarTitle.setText("Presensi");
            else if ("beranda".equals(which)) tvBarTitle.setText("Balai Desa");
            else if ("jadwal".equals(which)) tvBarTitle.setText("Jadwal Janji");
            else if ("tim".equals(which)) tvBarTitle.setText("Tim");
            else if ("janji".equals(which)) tvBarTitle.setText("Janji Temu");
            else tvBarTitle.setText(staffMode ? "Akun & Layanan" : "Info & Layanan");
        }

        mainHandler.removeCallbacks(wargaRefreshRunnable);
        if ("beranda".equals(which) || "tim".equals(which)) {
            fetchWargaDaftar(false);
            mainHandler.postDelayed(wargaRefreshRunnable, 5000);
        }
        if ("jadwal".equals(which)) {
            fetchMyAppointments();
        }
        if ("presensi".equals(which)) {
            updateSelfBadge();
        }
        if (navBar != null && staffMode) {
            ui.setNavBadge(navBar, 1, pendingJanjiCount());
        }
        if (staffMode && "petugas".equals(currentRole)) {
            if ("presensi".equals(which)) {
                ensureLocationPermissionAndStart();
            } else {
                stopLocationAndBle();
            }
        }
    }

    private int pendingJanjiCount() {
        try {
            JSONObject root = new JSONObject(janjiJsonCache);
            JSONArray list = root.optJSONArray("janji");
            if (list == null) {
                list = root.optJSONArray("appointments");
            }
            if (list == null) {
                return 0;
            }
            int n = 0;
            for (int i = 0; i < list.length(); i++) {
                if ("pending".equals(list.getJSONObject(i).optString("status", ""))) {
                    n++;
                }
            }
            return n;
        } catch (Exception e) {
            return 0;
        }
    }

    // --- Preferences & Defaults ---------------------------------------------

    private boolean isEmulatorDevice() {
        String fp = Build.FINGERPRINT != null ? Build.FINGERPRINT.toLowerCase(Locale.US) : "";
        String model = Build.MODEL != null ? Build.MODEL.toLowerCase(Locale.US) : "";
        return fp.contains("generic") || fp.contains("emulator") || model.contains("sdk_gphone") || model.contains("emulator");
    }

    private void loadSavedPrefs() {
        String saved = prefs.getString(KEY_BASE_URL, "");
        if (saved.isEmpty()) {
            saved = isEmulatorDevice() ? "http://10.0.2.2:5000" : defaultBaseUrl();
        }
        baseUrl = saved;
    }

    // --- Server Config & Location -------------------------------------------

    private void connectToServer() {
        if (etBaseUrl != null) {
            String raw = etBaseUrl.getText().toString().trim();
            if (!raw.startsWith("http://") && !raw.startsWith("https://")) {
                setConnStatus("URL harus diawali http:// atau https://", UiKit.RED);
                return;
            }
            baseUrl = raw.replaceAll("/+$", "");
            prefs.edit().putString(KEY_BASE_URL, baseUrl).apply();
        }
        if (baseUrl.isEmpty()) {
            setConnStatus("Belum ada alamat server.", UiKit.RED);
            return;
        }
        setConnStatus("Menghubungi " + baseUrl + " ...", UiKit.INK_SOFT);

        final String targetUrl = baseUrl + "/api/config";
        executor.execute(() -> {
            try {
                HttpResult res = httpGet(targetUrl);
                if (res.code >= 200 && res.code < 300) {
                    JSONObject obj = new JSONObject(res.body);
                    double lat = obj.optDouble("office_lat", -7.9666);
                    double lon = obj.optDouble("office_lon", 112.6324);
                    double rad = obj.optDouble("office_radius_m", 100.0);
                    String bssids = obj.optString("office_bssid", "");
                    String bleUuid = obj.optString("office_ble_uuid", "");
                    String buka = obj.optString("jam_buka", "07:30");
                    String tutup = obj.optString("jam_tutup", "16:00");
                    int tol = obj.optInt("toleransi_menit", 30);
                    boolean ignoreHours = obj.optBoolean("abaikan_jam_kerja", true);
                    JSONArray arr = obj.optJSONArray("petugas");
                    List<String> names = new ArrayList<>();
                    if (arr != null) {
                        for (int i = 0; i < arr.length(); i++) {
                            names.add(arr.getString(i));
                        }
                    }
                    mainHandler.post(() -> onConfigLoaded(lat, lon, rad, bssids, bleUuid, buka, tutup, tol, ignoreHours, names, obj.optString("lan_ip", "")));
                } else {
                    mainHandler.post(() -> setConnStatus(
                            "Gagal memuat konfigurasi (HTTP " + res.code + ").", UiKit.RED));
                }
            } catch (Exception e) {
                mainHandler.post(() -> setConnStatus(
                        "Offline / gagal terhubung: " + e.getMessage(), UiKit.AMBER));
            }
        });
    }

    private void onConfigLoaded(double lat, double lon, double rad, String bssids, String bleUuid,
                                String buka, String tutup, int tol, boolean ignoreHours, List<String> names,
                                String serverLanIp) {
        officeLat = lat;
        officeLon = lon;
        radiusM = rad;
        officeBssidRaw = bssids;
        officeBleUuid = bleUuid == null ? "" : bleUuid.trim();
        prefs.edit().putString(KEY_OFFICE_BLE_UUID, officeBleUuid).apply();
        if (serverLanIp != null && !serverLanIp.isEmpty()) {
            lanIp = serverLanIp;
        }
        jamBuka = buka;
        jamTutup = tutup;
        toleransiMenit = tol;
        abaikanJamKerja = ignoreHours;
        configReady = true;

        staffNames.clear();
        staffNames.addAll(names);

        setConnStatus("Terhubung ke " + baseUrl + " pada " + nowSeconds(), UiKit.GREEN_DARK);
        rebuildAkunRows();
        if ("petugas".equals(currentRole)) {
            updateWifiStatus();
            ensureLocationPermissionAndStart();
            startBleScan();
            flushQueue(false);
        }
        refreshSensorStrip();
        updatePrivacyPreview();
        updateSendButtonState();
    }

    private void setConnStatus(String text, int color) {
        if (tvConnStatus == null) {
            return;
        }
        tvConnStatus.setText(text);
        tvConnStatus.setTextColor(color);
    }

    private static String nowSeconds() {
        return LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss"));
    }

    /** Baris jam layanan di tab Akun ikut konfigurasi server. */
    private void rebuildAkunRows() {
        if (akunRows == null) {
            return;
        }
        akunRows.removeAllViews();
        akunRows.addView(ui.kvRow("Senin - Jumat", jamBuka + " - " + jamTutup + " WIB"));
        akunRows.addView(ui.divider(UiKit.LINE));
        akunRows.addView(ui.kvRow("Toleransi sistem", toleransiMenit + " menit"));
        akunRows.addView(ui.divider(UiKit.LINE));
        akunRows.addView(ui.kvRow("Radius balai", Math.round(radiusM) + " m"));
        akunRows.addView(ui.divider(UiKit.LINE));
        akunRows.addView(ui.kvRow("Mode jam kerja",
                abaikanJamKerja ? "Demo 24 jam aktif" : "Hanya dalam jam layanan"));
    }

    /** Warga tidak pernah menyalakan GPS: hanya petugas yang butuh geofence. */
    private void ensureLocationPermissionAndStart() {
        if (!"petugas".equals(currentRole)) {
            return;
        }
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            gpsReady = false;
            refreshSensorStrip();
            requestPermissions(
                    new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION},
                    REQ_LOCATION
            );
        } else {
            startLocationUpdates();
        }
    }

    /** Hentikan radio sensor saat layar lain aktif atau aplikasi di belakang. */
    private void stopLocationAndBle() {
        if (locationManager != null && locationListener != null) {
            try {
                locationManager.removeUpdates(locationListener);
            } catch (Exception ignored) {}
        }
        stopBleScan();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!"petugas".equals(currentRole)) {
            return;
        }
        if ("presensi".equals(activeTab)) {
            ensureLocationPermissionAndStart();
            startBleScan();
            mainHandler.postDelayed(new Runnable() {
                @Override public void run() { refreshSensorStrip(); }
            }, 1500L);
        }
        if ("beranda".equals(activeTab) || "tim".equals(activeTab)) {
            mainHandler.postDelayed(wargaRefreshRunnable, 5000);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        mainHandler.removeCallbacks(wargaRefreshRunnable);
        stopLocationAndBle();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_LOCATION) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                startLocationUpdates();
                updateWifiStatus();
            } else {
                gpsReady = false;
            }
            refreshSensorStrip();
            updateSendButtonState();
        } else if (requestCode == REQ_BLE_SCAN) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                startBleScan();
            } else {
                bleMatched = false;
                refreshSensorStrip();
            }
        }
    }

    private void startLocationUpdates() {
        if (locationManager == null) return;
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED
                && checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            return;
        }
        if (locationListener == null) {
            locationListener = new LocationListener() {
                @Override
                public void onLocationChanged(Location location) {
                    handleLocation(location);
                }
                @Override public void onStatusChanged(String provider, int status, Bundle extras) {}
                @Override public void onProviderEnabled(String provider) {}
                @Override public void onProviderDisabled(String provider) {}
            };
        }
        try {
            if (locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                locationManager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 2000L, 0f, locationListener);
            }
        } catch (Exception ignored) {}
        try {
            if (locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                locationManager.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 3000L, 0f, locationListener);
            }
        } catch (Exception ignored) {}

        pullLastKnownLocation();
    }

    private void pullLastKnownLocation() {
        if (locationManager == null) return;
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED
                && checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            return;
        }
        Location best = null;
        try {
            Location gps = locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER);
            Location net = locationManager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER);
            if (gps != null && net != null) {
                best = gps.getTime() >= net.getTime() ? gps : net;
            } else {
                best = gps != null ? gps : net;
            }
        } catch (Exception ignored) {}
        if (best != null) {
            handleLocation(best);
        } else {
            gpsReady = false;
            refreshSensorStrip();
        }
    }

    private void handleLocation(Location loc) {
        if (loc == null) return;
        lastDistM = haversineM(loc.getLatitude(), loc.getLongitude(), officeLat, officeLon);
        lastAccuracyM = loc.hasAccuracy() ? loc.getAccuracy() : 0f;
        lastIsMock = Build.VERSION.SDK_INT >= 31 ? loc.isMock() : loc.isFromMockProvider();

        boolean accuracyOk = lastAccuracyM <= 75f;
        gpsReady = accuracyOk;
        refreshSensorStrip();
        updatePrivacyPreview();
        updateSendButtonState();
    }

    private void updateWifiStatus() {
        String bssid = "";
        String ssid = "";
        try {
            ConnectivityManager cm = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
            if (cm != null && Build.VERSION.SDK_INT >= 29) {
                Network net = cm.getActiveNetwork();
                if (net != null) {
                    NetworkCapabilities caps = cm.getNetworkCapabilities(net);
                    if (caps != null && caps.getTransportInfo() instanceof WifiInfo) {
                        WifiInfo wi = (WifiInfo) caps.getTransportInfo();
                        if (wi.getBSSID() != null) bssid = wi.getBSSID();
                        if (wi.getSSID() != null) ssid = wi.getSSID();
                    }
                }
            }
            if (bssid.isEmpty()) {
                WifiManager wm = (WifiManager) getApplicationContext().getSystemService(WIFI_SERVICE);
                if (wm != null) {
                    WifiInfo wi = wm.getConnectionInfo();
                    if (wi != null) {
                        if (wi.getBSSID() != null) bssid = wi.getBSSID();
                        if (wi.getSSID() != null) ssid = wi.getSSID();
                    }
                }
            }
        } catch (SecurityException ignored) {}

        currentBssid = bssid == null ? "" : bssid.trim().toLowerCase(Locale.US);
        currentSsid = ssid == null ? "" : ssid.replace("\"", "").trim();

        boolean usable = !currentBssid.isEmpty() && !currentBssid.equals("02:00:00:00:00:00");
        List<String> allowed = new ArrayList<>();
        for (String item : officeBssidRaw.split(",")) {
            String t = item.trim().toLowerCase(Locale.US);
            if (!t.isEmpty()) allowed.add(t);
        }
        wifiMatched = usable && allowed.contains(currentBssid);
        refreshSensorStrip();
        updateSendButtonState();
    }

    private boolean isWithinWorkHoursNow() {
        if (abaikanJamKerja) return true;
        try {
            LocalTime start = LocalTime.parse(padTime(jamBuka)).minusMinutes(toleransiMenit);
            LocalTime end = LocalTime.parse(padTime(jamTutup)).plusMinutes(toleransiMenit);
            LocalTime now = LocalTime.now();
            return !now.isBefore(start) && !now.isAfter(end);
        } catch (Exception e) {
            return true;
        }
    }

    private String padTime(String t) {
        String[] p = t.trim().split(":");
        if (p.length == 2 && p[0].length() == 1) return "0" + p[0] + ":" + p[1];
        return t.trim();
    }

    // --- Status decision & privacy preview -----------------------------------

    /**
     * Status yang akan dikirim: pilihan tombol cepat menang, selain itu aturan
     * otomatis (Wi-Fi ATAU BLE ATAU GPS dalam radius). Mock GPS tidak boleh
     * menyatakan hadir.
     */
    private String[] computeStatusAndSource() {
        if (!manualStatus.isEmpty()) {
            return new String[]{manualStatus, "manual_hp"};
        }
        if (wifiMatched) {
            return new String[]{"hadir", "wifi_lokal"};
        }
        if (bleMatched) {
            return new String[]{"hadir", "ble_lokal"};
        }
        if (lastIsMock) {
            return new String[]{"tidak", "gps_mock_terdeteksi"};
        }
        if (gpsReady && lastDistM >= 0 && lastDistM <= radiusM) {
            return new String[]{"hadir", "gps_lokal"};
        }
        return new String[]{"tidak", "gps_lokal"};
    }

    private JSONObject buildPayloadJson() {
        JSONObject obj = new JSONObject();
        try {
            String[] st = computeStatusAndSource();
            String nowIso = OffsetDateTime.now().withNano(0).format(DateTimeFormatter.ISO_OFFSET_DATE_TIME);
            obj.put("nama", authNama);
            obj.put("status", st[0]);
            obj.put("sumber", st[1]);
            obj.put("waktu_kejadian", nowIso);
        } catch (Exception ignored) {}
        return obj;
    }

    private void updatePrivacyPreview() {
        if (tvPrivacyJson == null) {
            return;
        }
        try {
            tvPrivacyJson.setText(payloadToPretty(buildPayloadJson()));
        } catch (Exception e) {
            tvPrivacyJson.setText("{}");
        }
    }

    private void updateSendButtonState() {
        if (presensiCta == null) {
            return;
        }
        boolean autoReady = wifiMatched || bleMatched || (gpsReady && !lastIsMock);
        boolean ready = !sending && configReady && !authNama.isEmpty() && autoReady;
        presensiCta.setAlpha(ready || !configReady ? 1f : 0.65f);
        tvCtaLabel.setText(sending ? "Mengirim..."
                : (autoReady ? "Check-in: Ada di Balai Desa" : "Konfirmasi Hadir Manual"));
    }

    // --- BLE beacon (sinyal cadangan, hasil boolean saja) --------------------

    private String bleNote = "UUID beacon balai belum dikonfigurasi.";

    private void startBleScan() {
        if (officeBleUuid.isEmpty()) {
            bleMatched = false;
            bleNote = "UUID beacon balai belum dikonfigurasi di Panel Admin.";
            refreshSensorStrip();
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                && checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN) != PackageManager.PERMISSION_GRANTED) {
            bleNote = "Izin pindai Bluetooth belum diberikan.";
            requestPermissions(new String[]{Manifest.permission.BLUETOOTH_SCAN}, REQ_BLE_SCAN);
            refreshSensorStrip();
            return;
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S
                && checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            bleNote = "Izin lokasi diperlukan untuk pindai Bluetooth lama.";
            refreshSensorStrip();
            return;
        }

        BluetoothManager manager = (BluetoothManager) getSystemService(Context.BLUETOOTH_SERVICE);
        BluetoothAdapter adapter = manager != null ? manager.getAdapter() : null;
        if (adapter == null || !adapter.isEnabled()) {
            bleMatched = false;
            bleNote = "Bluetooth mati di perangkat ini.";
            refreshSensorStrip();
            return;
        }

        bleScanner = adapter.getBluetoothLeScanner();
        if (bleScanner == null) {
            bleNote = "Pemindai BLE tidak tersedia.";
            refreshSensorStrip();
            return;
        }

        ScanFilter filter;
        try {
            filter = new ScanFilter.Builder()
                    .setServiceUuid(new ParcelUuid(ParcelUuid.fromString(officeBleUuid).getUuid()))
                    .build();
        } catch (Exception e) {
            bleNote = "UUID beacon tidak valid.";
            refreshSensorStrip();
            return;
        }

        ScanSettings settings = new ScanSettings.Builder()
                .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                .build();

        bleMatched = false;
        bleNote = "Memindai beacon balai selama 5 detik...";
        try {
            bleScanner.startScan(new ArrayList<>(Arrays.asList(filter)), settings, bleScanCallback);
            mainHandler.postDelayed(bleScanStopRunnable, 5000L);
        } catch (SecurityException e) {
            bleNote = "Izin pindai Bluetooth ditolak.";
        }
        refreshSensorStrip();
    }

    private void stopBleScan() {
        if (bleScanner != null) {
            try {
                bleScanner.stopScan(bleScanCallback);
            } catch (SecurityException ignored) {}
        }
        mainHandler.removeCallbacks(bleScanStopRunnable);
    }

    private final ScanCallback bleScanCallback = new ScanCallback() {
        @Override
        public void onScanResult(int callbackType, ScanResult result) {
            // Hanya kecocokan yang dipakai; MAC, RSSI, dan nama perangkat tidak disimpan.
            bleMatched = true;
        }

        @Override
        public void onBatchScanResults(List<ScanResult> results) {
            if (results != null && !results.isEmpty()) {
                bleMatched = true;
            }
        }

        @Override
        public void onScanFailed(int errorCode) {
            bleMatched = false;
            bleNote = "Pindai BLE gagal (kode " + errorCode + ").";
        }
    };

    private final Runnable bleScanStopRunnable = new Runnable() {
        @Override
        public void run() {
            stopBleScan();
            bleNote = bleMatched ? "Beacon balai desa terdeteksi." : "Beacon balai tidak terdeteksi.";
            refreshSensorStrip();
            updatePrivacyPreview();
            updateSendButtonState();
        }
    };

    // --- Janji temu warga ------------------------------------------------------

    private void pickApptStaff() {
        if (staffNames.isEmpty()) {
            Toast.makeText(this, "Daftar perangkat belum dimuat dari server.", Toast.LENGTH_SHORT).show();
            fetchWargaDaftar(true);
            return;
        }
        final String[] items = staffNames.toArray(new String[0]);
        new AlertDialog.Builder(this)
                .setTitle("Perangkat yang dituju")
                .setItems(items, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) {
                        apptStaff = items[which];
                        tvApptStaff.setText(apptStaff);
                        tvApptStaff.setTextColor(UiKit.INK);
                    }
                })
                .show();
    }

    private void pickApptDate() {
        Calendar cal = Calendar.getInstance();
        DatePickerDialog dialog = new DatePickerDialog(this,
                new DatePickerDialog.OnDateSetListener() {
                    @Override public void onDateSet(android.widget.DatePicker view, int year, int month, int day) {
                        apptTanggal = String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, day);
                        tvApptTanggal.setText(shortDate(apptTanggal));
                        tvApptTanggal.setTextColor(UiKit.INK);
                    }
                },
                cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH));
        dialog.getDatePicker().setMinDate(System.currentTimeMillis() - 1000L);
        dialog.show();
    }

    private void pickApptTime() {
        String[] parts = apptWaktu.split(":");
        int hh = parts.length == 2 ? Integer.parseInt(parts[0]) : 9;
        int mm = parts.length == 2 ? Integer.parseInt(parts[1]) : 0;
        new TimePickerDialog(this, new TimePickerDialog.OnTimeSetListener() {
            @Override public void onTimeSet(android.widget.TimePicker view, int hour, int minute) {
                apptWaktu = String.format(Locale.US, "%02d:%02d", hour, minute);
                tvApptWaktu.setText(apptWaktu);
                tvApptWaktu.setTextColor(UiKit.INK);
            }
        }, hh, mm, true).show();
    }

    private String shortDate(String iso) {
        try {
            java.time.LocalDate d = java.time.LocalDate.parse(iso);
            return d.format(DateTimeFormatter.ofPattern("dd MMM yyyy", new Locale("id", "ID")));
        } catch (Exception e) {
            return iso;
        }
    }

    private void submitAppointment() {
        if (tvApptResult == null) {
            return;
        }
        String nama = etApptNama.getText().toString().trim();
        String kontak = etApptKontak.getText().toString().trim();
        String keperluan = etApptKeperluan.getText().toString().trim();

        if (apptStaff.isEmpty() || nama.isEmpty() || kontak.isEmpty() || keperluan.isEmpty()) {
            tvApptResult.setText("Lengkapi perangkat, nama, kontak, dan keperluan.");
            tvApptResult.setTextColor(UiKit.RED);
            return;
        }
        if (apptTanggal.isEmpty()) {
            tvApptResult.setText("Pilih tanggal lebih dulu.");
            tvApptResult.setTextColor(UiKit.RED);
            return;
        }

        JSONObject body = new JSONObject();
        try {
            body.put("citizen_nama", nama);
            body.put("citizen_contact", kontak);
            body.put("staff_nama", apptStaff);
            body.put("tanggal", apptTanggal);
            body.put("waktu", apptWaktu);
            body.put("keperluan", keperluan);
        } catch (Exception ignored) {}

        tvApptResult.setText("Mengirim janji...");
        tvApptResult.setTextColor(UiKit.INK_SOFT);
        final String jsonText = body.toString();

        executor.execute(() -> {
            try {
                HttpResult res = httpPostJson(baseUrl + "/api/appointments", jsonText);
                if (res.code >= 200 && res.code < 300) {
                    JSONObject obj = new JSONObject(res.body);
                    long id = obj.optLong("id", obj.optLong("janji_id", 0));
                    rememberMyAppointment(id, apptStaff, apptTanggal, apptWaktu, keperluan);
                    mainHandler.post(() -> {
                        tvApptResult.setText("Janji terkirim. Pantau statusnya di tab Janji Saya.");
                        tvApptResult.setTextColor(UiKit.GREEN_DARK);
                        etApptNama.setText("");
                        etApptKontak.setText("");
                        etApptKeperluan.setText("");
                        setApptMode(true);
                    });
                } else {
                    String msg = res.body;
                    try {
                        msg = new JSONObject(res.body).optString("error", msg);
                    } catch (Exception ignored) {}
                    final String err = msg;
                    mainHandler.post(() -> {
                        tvApptResult.setText(err.isEmpty() ? "Gagal mengirim janji." : err);
                        tvApptResult.setTextColor(UiKit.RED);
                    });
                }
            } catch (Exception e) {
                mainHandler.post(() -> {
                    tvApptResult.setText("Gagal terhubung ke server: " + e.getMessage());
                    tvApptResult.setTextColor(UiKit.AMBER);
                });
            }
        });
    }

    /** ID janji yang pernah diajukan warga ini, disimpan lokal demi privasi. */
    private void rememberMyAppointment(long id, String staff, String tanggal, String waktu, String keperluan) {
        if (id <= 0) {
            return;
        }
        try {
            JSONArray mine = new JSONArray(prefs.getString(KEY_MY_APPT, "[]"));
            JSONObject item = new JSONObject();
            item.put("id", id);
            item.put("staff", staff);
            item.put("tanggal", tanggal);
            item.put("waktu", waktu);
            item.put("keperluan", keperluan);
            mine.put(item);
            while (mine.length() > 20) {
                mine.remove(0);
            }
            prefs.edit().putString(KEY_MY_APPT, mine.toString()).apply();
        } catch (Exception ignored) {}
    }

    private void fetchTrackedAppointments() {
        mineListRows.removeAllViews();
        JSONArray mine;
        try {
            mine = new JSONArray(prefs.getString(KEY_MY_APPT, "[]"));
        } catch (Exception e) {
            mine = new JSONArray();
        }
        if (mine.length() == 0) {
            mineListRows.addView(ui.emptyState(R.drawable.ic_calendar,
                    "Belum ada janji yang Anda ajukan",
                    "Isi formulir Ajukan Janji untuk membuat janji pertama."));
            return;
        }
        StringBuilder ids = new StringBuilder();
        for (int i = 0; i < mine.length(); i++) {
            JSONObject item = mine.optJSONObject(i);
            if (item == null || item.optLong("id", 0) <= 0) {
                continue;
            }
            if (ids.length() > 0) {
                ids.append(",");
            }
            ids.append(item.optLong("id", 0));
        }
        if (ids.length() == 0) {
            mineListRows.addView(ui.emptyState(R.drawable.ic_calendar,
                    "Belum ada janji yang Anda ajukan",
                    "Isi formulir Ajukan Janji untuk membuat janji pertama."));
            return;
        }
        final JSONArray local = mine;
        executor.execute(() -> {
            String tracked = "{}";
            try {
                HttpResult res = httpGet(baseUrl + "/api/appointments/track?ids=" + ids);
                if (res.code >= 200 && res.code < 300) {
                    tracked = res.body;
                }
            } catch (Exception ignored) {}
            final String remote = tracked;
            mainHandler.post(() -> renderMineJson(local, remote));
        });
    }

    private void renderMineJson(JSONArray local, String remoteJson) {
        JSONObject byId = new JSONObject();
        try {
            JSONObject root = new JSONObject(remoteJson);
            JSONArray list = root.optJSONArray("janji");
            if (list == null) {
                list = root.optJSONArray("appointments");
            }
            if (list != null) {
                for (int i = 0; i < list.length(); i++) {
                    JSONObject j = list.getJSONObject(i);
                    byId.put(String.valueOf(j.optLong("id", 0)), j);
                }
            }
        } catch (Exception ignored) {}

        mineListRows.removeAllViews();
        for (int i = 0; i < local.length(); i++) {
            JSONObject item = local.optJSONObject(i);
            if (item == null) {
                continue;
            }
            long id = item.optLong("id", 0);
            JSONObject live = byId.optJSONObject(String.valueOf(id));
            String status = live != null ? live.optString("status", "pending") : "pending";
            String catatan = live != null ? live.optString("catatan", "") : "";
            String staff = item.optString("staff", "-");
            String tanggal = item.optString("tanggal", "-");
            String waktu = item.optString("waktu", "-");
            String keperluan = item.optString("keperluan", "-");

            int fg;
            int bg;
            int accent;
            int icon;
            String label;
            if ("accepted".equals(status)) {
                fg = UiKit.GREEN_DARK; bg = UiKit.GREEN_SOFT; accent = UiKit.GREEN;
                icon = R.drawable.ic_check; label = "Diterima";
            } else if ("rejected".equals(status)) {
                fg = UiKit.RED; bg = UiKit.RED_SOFT; accent = UiKit.RED_ACCENT;
                icon = R.drawable.ic_x_circle; label = "Ditolak";
            } else {
                fg = UiKit.BLUE; bg = UiKit.BLUE_SOFT; accent = UiKit.BLUE_ACCENT;
                icon = R.drawable.ic_clock; label = "Menunggu";
            }

            LinearLayout card = ui.accentCard(accent);
            LinearLayout head = ui.row();
            head.addView(ui.avatar(UiKit.initials(staff), fg, bg, accent, 44f));
            head.addView(ui.hspace(12));
            LinearLayout info = ui.col();
            LinearLayout nameRow = ui.row();
            TextView nm = ui.text(staff, UiKit.INK, 14.5f, true);
            nm.setSingleLine(true);
            ui.weight(nm, 0);
            nameRow.addView(nm);
            nameRow.addView(ui.iconBadge(label, fg, bg, icon));
            info.addView(nameRow);
            info.addView(ui.space(4));
            info.addView(metaLine(R.drawable.ic_person, jabatanFor(staff)));
            info.addView(metaLine(R.drawable.ic_calendar, dayName(tanggal) + " · " + waktu));
            info.addView(ui.space(4));
            info.addView(ui.caption(keperluan, UiKit.INK_SOFT));
            ui.weight(info, 0);
            head.addView(info);
            card.addView(head);
            if (!catatan.isEmpty()) {
                card.addView(ui.space(10));
                card.addView(ui.noteBox("Catatan Petugas", catatan, !"rejected".equals(status)));
            }
            mineListRows.addView(card);
            mineListRows.addView(ui.space(10));
        }
    }

    private String jabatanFor(String nama) {
        return jabatanCache.get(nama) == null ? "Perangkat Desa" : jabatanCache.get(nama);
    }

    private final java.util.HashMap<String, String> jabatanCache = new java.util.HashMap<>();

    private String dayName(String isoDate) {
        try {
            java.time.LocalDate d = java.time.LocalDate.parse(isoDate);
            String[] hari = {"Senin", "Selasa", "Rabu", "Kamis", "Jumat", "Sabtu", "Minggu"};
            return hari[d.getDayOfWeek().getValue() - 1] + ", "
                    + d.format(DateTimeFormatter.ofPattern("dd MMM yyyy", new Locale("id", "ID")));
        } catch (Exception e) {
            return isoDate;
        }
    }

    private LinearLayout metaLine(int iconRes, String text) {
        LinearLayout l = ui.row();
        l.addView(ui.icon(iconRes, UiKit.INK_SOFT, 13f));
        l.addView(ui.hspace(5));
        TextView tv = ui.text(text, UiKit.INK_SOFT, 12f, false);
        tv.setSingleLine(true);
        l.addView(tv);
        return l;
    }

    // --- Jadwal janji petugas --------------------------------------------------

    private void fetchMyAppointments() {
        if (authToken.isEmpty()) {
            showLoginScreen();
            return;
        }
        tvJanjiMeta.setText("Memuat jadwal janji...");
        tvJanjiMeta.setTextColor(UiKit.INK_SOFT);
        executor.execute(() -> {
            try {
                HttpResult res = httpGetAuth(baseUrl + "/api/appointments/mine", authToken);
                if (res.code >= 200 && res.code < 300) {
                    mainHandler.post(() -> {
                        janjiJsonCache = res.body;
                        renderJanjiJson(res.body);
                        if (navBar != null && "petugas".equals(currentRole)) {
                            ui.setNavBadge(navBar, 1, pendingJanjiCount());
                        }
                    });
                } else if (res.code == 401) {
                    mainHandler.post(this::expireSession);
                } else {
                    mainHandler.post(() -> {
                        tvJanjiMeta.setText("Gagal memuat jadwal (HTTP " + res.code + ").");
                        tvJanjiMeta.setTextColor(UiKit.RED);
                        janjiListContainer.removeAllViews();
                    });
                }
            } catch (Exception e) {
                mainHandler.post(() -> {
                    tvJanjiMeta.setText("Gagal memuat jadwal: " + e.getMessage());
                    tvJanjiMeta.setTextColor(UiKit.RED);
                    janjiListContainer.removeAllViews();
                });
            }
        });
    }

    private void expireSession() {
        Toast.makeText(this, "Sesi petugas berakhir. Silakan masuk ulang.", Toast.LENGTH_LONG).show();
        prefs.edit().remove(KEY_STAFF_TOKEN).remove(KEY_TOKEN_EXPIRES).apply();
        authToken = "";
        showLoginScreen();
    }

    private void renderJanjiJson(String jsonStr) {
        JSONArray list;
        try {
            JSONObject root = new JSONObject(jsonStr);
            list = root.optJSONArray("janji");
            if (list == null) {
                list = root.optJSONArray("appointments");
            }
            if (list == null) {
                list = new JSONArray();
            }
        } catch (Exception e) {
            tvJanjiMeta.setText("Gagal membaca data jadwal.");
            tvJanjiMeta.setTextColor(UiKit.RED);
            return;
        }

        int menunggu = 0;
        int diterima = 0;
        int ditolak = 0;
        for (int i = 0; i < list.length(); i++) {
            String s = list.optJSONObject(i).optString("status", "pending");
            if ("accepted".equals(s)) diterima++;
            else if ("rejected".equals(s)) ditolak++;
            else menunggu++;
        }
        List<String> labels = Arrays.asList(
                "Semua (" + list.length() + ")",
                "Menunggu (" + menunggu + ")",
                "Diterima (" + diterima + ")",
                "Ditolak (" + ditolak + ")");
        jadwalChipRow = parentSwap(jadwalChipRow, ui.chipRow(labels, jadwalFilter, new UiKit.Tap() {
            @Override public void onTap(View v) {
                jadwalFilter = jadwalFilterIndexOf(String.valueOf(v.getTag()));
                renderJanjiJson(janjiJsonCache);
            }
        }));
        tvJanjiMeta.setText(list.length() + " janji tercatat.");
        tvJanjiMeta.setTextColor(UiKit.INK_SOFT);

        janjiListContainer.removeAllViews();
        int shown = 0;
        for (int i = 0; i < list.length(); i++) {
            JSONObject j = list.optJSONObject(i);
            String status = j.optString("status", "pending");
            if (!janjiMatchesFilter(status)) {
                continue;
            }
            shown++;
            final long id = j.optLong("id", 0);
            String warga = j.optString("citizen_nama", "-");
            String tanggal = j.optString("tanggal", "-");
            String waktu = j.optString("waktu", "-");
            String keperluan = j.optString("keperluan", "-");
            String catatan = j.optString("catatan", "");

            int accent;
            int fg;
            int bg;
            int icon;
            String label;
            if ("accepted".equals(status)) {
                accent = UiKit.GREEN; fg = UiKit.GREEN_DARK; bg = UiKit.GREEN_SOFT;
                icon = R.drawable.ic_check; label = "Diterima";
            } else if ("rejected".equals(status)) {
                accent = UiKit.RED_ACCENT; fg = UiKit.RED; bg = UiKit.RED_SOFT;
                icon = R.drawable.ic_x_circle; label = "Ditolak";
            } else {
                accent = UiKit.BLUE_ACCENT; fg = UiKit.BLUE; bg = UiKit.BLUE_SOFT;
                icon = R.drawable.ic_clock; label = "Menunggu";
            }

            LinearLayout card = ui.accentCard(accent);
            LinearLayout head = ui.row();
            TextView nm = ui.text(warga, UiKit.INK, 15f, true);
            nm.setSingleLine(true);
            ui.weight(nm, 0);
            head.addView(nm);
            head.addView(ui.iconBadge(label, fg, bg, icon));
            card.addView(head);
            card.addView(ui.space(4));
            card.addView(metaLine(R.drawable.ic_calendar, dayName(tanggal) + " · " + waktu));
            card.addView(ui.space(9));
            card.addView(ui.divider(UiKit.LINE));
            card.addView(ui.space(9));
            card.addView(ui.caption(keperluan, UiKit.INK));
            if (!catatan.isEmpty()) {
                card.addView(ui.space(9));
                card.addView(ui.noteBox("Catatan Anda", catatan, !"rejected".equals(status)));
            }
            if ("pending".equals(status)) {
                card.addView(ui.space(10));
                LinearLayout actions = ui.row();
                LinearLayout tolak = ui.secondaryButton("Tolak", 0, UiKit.RED,
                        Color.parseColor("#F2CFC6"), new UiKit.Tap() {
                            @Override public void onTap(View v) {
                                confirmJanji(id, "rejected", warga, tanggal, waktu);
                            }
                        });
                ui.weight(tolak, 0);
                LinearLayout terima = ui.primaryButton("Terima", 0, new UiKit.Tap() {
                    @Override public void onTap(View v) {
                        confirmJanji(id, "accepted", warga, tanggal, waktu);
                    }
                });
                ui.weight(terima, 0);
                actions.addView(tolak);
                actions.addView(ui.hspace(10));
                actions.addView(terima);
                card.addView(actions);
            }
            janjiListContainer.addView(card);
            janjiListContainer.addView(ui.space(10));
        }
        if (shown == 0) {
            janjiListContainer.addView(ui.emptyState(R.drawable.ic_calendar,
                    "Tidak ada janji di filter ini",
                    "Janji baru dari warga akan muncul di sini."));
        }
    }

    private boolean janjiMatchesFilter(String status) {
        if (jadwalFilter == 1) return "pending".equals(status);
        if (jadwalFilter == 2) return "accepted".equals(status);
        if (jadwalFilter == 3) return "rejected".equals(status);
        return true;
    }

    private int jadwalFilterIndexOf(String label) {
        if (label.startsWith("Menunggu")) return 1;
        if (label.startsWith("Diterima")) return 2;
        if (label.startsWith("Ditolak")) return 3;
        return 0;
    }

    /** Dialog konfirmasi dengan catatan opsional untuk warga. */
    private void confirmJanji(final long id, final String status, String warga, String tanggal, String waktu) {
        final EditText input = new EditText(this);
        input.setHint("Catatan untuk warga (opsional), mis. Silakan datang jam 10.00");
        input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        input.setMinLines(2);
        input.setPadding(ui.dp(13), ui.dp(12), ui.dp(13), ui.dp(12));
        input.setBackground(ui.box(UiKit.FIELD_BG, UiKit.LINE_STRONG, 12f));

        LinearLayout body = ui.col();
        body.setPadding(ui.dp(18), ui.dp(6), ui.dp(18), 0);
        body.addView(ui.caption(dayName(tanggal) + " · " + waktu, UiKit.INK_SOFT));
        body.addView(ui.space(10));
        body.addView(input);

        new AlertDialog.Builder(this)
                .setTitle(("accepted".equals(status) ? "Terima janji " : "Tolak janji ") + warga + "?")
                .setView(body)
                .setPositiveButton("Konfirmasi", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) {
                        updateAppointment(id, status, input.getText().toString().trim());
                    }
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    private void updateAppointment(long id, String status, String catatan) {
        executor.execute(() -> {
            JSONObject body = new JSONObject();
            try {
                body.put("status", status);
                body.put("catatan", catatan);
            } catch (Exception ignored) {}
            try {
                HttpResult res = httpPatchJson(
                        baseUrl + "/api/appointments/" + id, body.toString(), authToken);
                final boolean ok = res.code >= 200 && res.code < 300;
                final int code = res.code;
                mainHandler.post(() -> {
                    if (ok) {
                        Toast.makeText(this, "Janji diperbarui", Toast.LENGTH_SHORT).show();
                        fetchMyAppointments();
                    } else if (code == 401) {
                        expireSession();
                    } else {
                        Toast.makeText(this, "Gagal memperbarui janji (HTTP " + code + ")",
                                Toast.LENGTH_SHORT).show();
                    }
                });
            } catch (Exception e) {
                mainHandler.post(() -> Toast.makeText(
                        this, "Gagal terhubung: " + e.getMessage(), Toast.LENGTH_SHORT).show());
            }
        });
    }

    // --- Pengiriman presensi & antrean offline ---------------------------------

    private void submitPresence() {
        if (sending || !configReady || authNama.isEmpty()) {
            return;
        }
        if (!isWithinWorkHoursNow()) {
            tvResult.setText("Ditolak: di luar jam kerja balai desa (" + jamBuka + " sampai " + jamTutup + ").");
            tvResult.setTextColor(UiKit.RED);
            return;
        }
        final JSONObject payload = buildPayloadJson();
        final String jsonText = payload.toString();

        sending = true;
        updateSendButtonState();
        tvResult.setText("Mengirim status ke server...");
        tvResult.setTextColor(UiKit.INK_SOFT);

        executor.execute(() -> {
            try {
                HttpResult res = httpPostJsonAuth(baseUrl + "/api/status", jsonText, authToken);
                if (res.code >= 200 && res.code < 300) {
                    JSONObject body = new JSONObject(res.body);
                    final String label = body.optString("status_label", body.optString("status", "ok"));
                    final String nama = body.optString("nama", "");
                    final String sent = payload.optString("status", "");
                    mainHandler.post(() -> {
                        sending = false;
                        retryAttempt = 0;
                        manualStatus = "";
                        lastSentStatus = sent;
                        updateSendButtonState();
                        tvResult.setText("Tercatat: " + nama + " · " + label);
                        tvResult.setTextColor(UiKit.GREEN_DARK);
                        updateSelfBadge();
                        flushQueue(false);
                    });
                } else if (res.code == 401) {
                    enqueuePayload(payload);
                    mainHandler.post(() -> {
                        sending = false;
                        updateSendButtonState();
                        updateQueueBanner();
                        expireSession();
                    });
                } else if (res.code >= 400 && res.code < 500) {
                    mainHandler.post(() -> {
                        sending = false;
                        manualStatus = "";
                        updateSendButtonState();
                        tvResult.setText("Gagal (HTTP " + res.code + "): " + res.body);
                        tvResult.setTextColor(UiKit.RED);
                    });
                } else {
                    throw new Exception("HTTP " + res.code);
                }
            } catch (Exception e) {
                enqueuePayload(payload);
                mainHandler.post(() -> {
                    sending = false;
                    manualStatus = "";
                    updateSendButtonState();
                    updateQueueBanner();
                    tvResult.setText("Offline/timeout (" + e.getMessage()
                            + "). Disimpan ke antrean lokal dengan waktu kejadian asli.");
                    tvResult.setTextColor(UiKit.AMBER);
                    scheduleBackoffRetry();
                });
            }
        });
    }

    private String lastSentStatus = "";

    private synchronized void enqueuePayload(JSONObject payload) {
        try {
            JSONArray q = new JSONArray(prefs.getString(KEY_QUEUE, "[]"));
            q.put(payload);
            prefs.edit().putString(KEY_QUEUE, q.toString()).apply();
        } catch (Exception ignored) {}
    }

    private synchronized JSONArray readQueue() {
        try {
            return new JSONArray(prefs.getString(KEY_QUEUE, "[]"));
        } catch (Exception e) {
            return new JSONArray();
        }
    }

    private synchronized void saveQueue(JSONArray arr) {
        prefs.edit().putString(KEY_QUEUE, arr.toString()).apply();
    }

    /** Banner antrean hanya muncul saat benar-benar ada yang tertahan. */
    private void updateQueueBanner() {
        if (queueBanner == null) {
            return;
        }
        int count = readQueue().length();
        if (count == 0) {
            queueBanner.setVisibility(View.GONE);
            return;
        }
        queueBanner.setVisibility(View.VISIBLE);
        queueBanner.setBackground(ui.box(UiKit.AMBER_SOFT, Color.parseColor("#F0DCA8"), 16f));
        tvQueueText.setText(count + " presensi menunggu dikirim");
    }

    private void scheduleBackoffRetry() {
        mainHandler.removeCallbacks(retryRunnable);
        if (readQueue().length() == 0) return;
        long delayMs = Math.min(30000L, 2000L << Math.min(retryAttempt, 4));
        delayMs += ThreadLocalRandom.current().nextLong(1000L);
        retryAttempt++;
        mainHandler.postDelayed(retryRunnable, delayMs);
    }

    private void flushQueue(boolean fromTimer) {
        if (baseUrl.isEmpty() || authToken.isEmpty()) return;
        if (readQueue().length() == 0) {
            retryAttempt = 0;
            updateQueueBanner();
            return;
        }
        executor.execute(() -> {
            JSONArray current = readQueue();
            int sent = 0;
            boolean sessionExpired = false;
            while (current.length() > 0) {
                JSONObject head = current.optJSONObject(0);
                if (head == null) {
                    current.remove(0);
                    continue;
                }
                try {
                    HttpResult res = httpPostJsonAuth(baseUrl + "/api/status", head.toString(), authToken);
                    if (res.code >= 200 && res.code < 300) {
                        current.remove(0);
                        sent++;
                    } else if (res.code == 401) {
                        // Token kedaluwarsa: antrean utuh, kirim ulang setelah login.
                        sessionExpired = true;
                        break;
                    } else if (res.code == 400 || res.code == 403 || res.code == 404) {
                        current.remove(0);
                    } else {
                        break;
                    }
                } catch (Exception e) {
                    break;
                }
            }
            saveQueue(current);
            final int totalSent = sent;
            final int remaining = current.length();
            final boolean expired = sessionExpired;
            mainHandler.post(() -> {
                updateQueueBanner();
                if (totalSent > 0 && remaining == 0) {
                    retryAttempt = 0;
                    tvResult.setText(totalSent + " status dari antrean offline berhasil terkirim.");
                    tvResult.setTextColor(UiKit.GREEN_DARK);
                } else if (expired) {
                    expireSession();
                } else if (remaining > 0 && fromTimer) {
                    scheduleBackoffRetry();
                }
            });
        });
    }

    // --- Daftar kehadiran perangkat ---------------------------------------------

    private void fetchWargaDaftar(boolean showToast) {
        if (baseUrl.isEmpty()) {
            renderWargaFromCache("Hubungkan ke server lewat Pengaturan Server.");
            return;
        }
        executor.execute(() -> {
            try {
                HttpResult res = httpGet(baseUrl + "/api/status/daftar");
                if (res.code >= 200 && res.code < 300) {
                    String nowTime = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss"));
                    prefs.edit()
                            .putString(KEY_WARGA_CACHE, res.body)
                            .putString(KEY_WARGA_TIME, nowTime)
                            .apply();
                    mainHandler.post(() -> {
                        if (showToast) {
                            Toast.makeText(this, "Daftar diperbarui", Toast.LENGTH_SHORT).show();
                        }
                        renderWargaJson(res.body, "Diperbarui: " + nowTime);
                    });
                } else {
                    mainHandler.post(() -> renderWargaFromCache("Gagal HTTP " + res.code + ", memakai cache"));
                }
            } catch (Exception e) {
                mainHandler.post(() -> renderWargaFromCache("Mode offline, memakai data terakhir"));
            }
        });
    }

    private void renderWargaFromCache(String prefix) {
        String cached = prefs.getString(KEY_WARGA_CACHE, "");
        String time = prefs.getString(KEY_WARGA_TIME, "-");
        if (cached.isEmpty()) {
            tvHeroRatio.setText("-/-");
            tvHeroCount.setText(prefix);
            tvHeroUpdated.setText("Diperbarui: belum ada data");
            wargaListRows.removeAllViews();
            timListRows.removeAllViews();
            timListRows.addView(ui.emptyState(R.drawable.ic_group,
                    "Belum ada data tersimpan", prefix));
            return;
        }
        renderWargaJson(cached, prefix + " (pukul " + time + ")");
    }

    private void renderWargaJson(String jsonStr, String metaText) {
        if (jsonStr == null || jsonStr.isEmpty()) {
            return;
        }
        wargaJsonCache = jsonStr;
        int hadir = 0;
        int total = 0;
        List<Object[]> rows = new ArrayList<>();
        try {
            JSONObject root = new JSONObject(jsonStr);
            JSONObject ringkasan = root.optJSONObject("ringkasan");
            hadir = ringkasan != null ? ringkasan.optInt("hadir", 0) : 0;
            total = ringkasan != null ? ringkasan.optInt("total", 0) : 0;

            JSONArray petugas = root.optJSONArray("petugas");
            JSONObject statusMap = root.optJSONObject("status");
            if (petugas != null) {
                for (int i = 0; i < petugas.length(); i++) {
                    JSONObject p = petugas.getJSONObject(i);
                    String nama = p.optString("nama", "");
                    String jabatan = p.optString("jabatan", "");
                    jabatanCache.put(nama, jabatan);
                    JSONObject st = statusMap != null ? statusMap.optJSONObject(nama) : null;
                    String efektif = st != null ? st.optString("status_efektif", "") : "";
                    boolean expired = st == null || st.optBoolean("expired", false);
                    rows.add(new Object[]{nama, jabatan, efektif, expired, st});
                }
            }
        } catch (Exception e) {
            tvHeroCount.setText("Gagal membaca data status.");
            return;
        }

        rows.sort(new java.util.Comparator<Object[]>() {
            @Override public int compare(Object[] a, Object[] b) {
                return Integer.signum(orderOf((String) a[2], (Boolean) a[3])
                        - orderOf((String) b[2], (Boolean) b[3]));
            }
        });

        int cntHadir = 0;
        int cntIstimewa = 0;
        int cntLain = 0;
        for (Object[] r : rows) {
            int order = orderOf((String) r[2], (Boolean) r[3]);
            if (order == 0) cntHadir++;
            else if (order == 1) cntIstimewa++;
            else cntLain++;
        }

        tvHeroRatio.setText(hadir + "/" + total);
        tvHeroCount.setText(hadir + " hadir dari " + total + " perangkat");
        tvHeroHours.setText(jamBuka.replace(":", ".") + " - " + jamTutup.replace(":", "."));
        tvHeroUpdated.setText(metaText.startsWith("Diperbarui") || metaText.startsWith("Mode")
                ? metaText : "Diperbarui: " + metaText);

        heroPeopleRow.removeAllViews();
        for (int i = 0; i < total; i++) {
            if (i > 0) {
                heroPeopleRow.addView(ui.hspace(4));
            }
            heroPeopleRow.addView(ui.icon(R.drawable.ic_person_filled,
                    i < hadir ? UiKit.GREEN : Color.parseColor("#CBD3CE"), 24f));
        }

        List<String> labels = Arrays.asList(
                "Semua (" + rows.size() + ")",
                "Hadir (" + cntHadir + ")",
                "Dinas/Izin (" + cntIstimewa + ")",
                "Belum/Tidak (" + cntLain + ")");
        wargaChipRow = parentSwap(wargaChipRow, ui.chipRow(labels, wargaFilter, new UiKit.Tap() {
            @Override public void onTap(View v) {
                wargaFilter = berandaFilterIndexOf(String.valueOf(v.getTag()));
                renderWargaJson(wargaJsonCache, tvHeroUpdated.getText().toString());
            }
        }));

        wargaListRows.removeAllViews();
        timListRows.removeAllViews();
        for (Object[] r : rows) {
            String nama = (String) r[0];
            String jabatan = (String) r[1];
            String efektif = (String) r[2];
            boolean expired = (Boolean) r[3];
            JSONObject st = (JSONObject) r[4];
            int order = orderOf(efektif, expired);
            if (wargaFilter != 0 && order + 1 != wargaFilter) {
                continue;
            }
            wargaListRows.addView(staffCard(nama, jabatan, efektif, expired, st, true));
            wargaListRows.addView(ui.space(10));
            timListRows.addView(staffCard(nama, jabatan, efektif, expired, st, false));
            timListRows.addView(ui.space(10));
        }
        if (wargaListRows.getChildCount() == 0) {
            wargaListRows.addView(ui.emptyState(R.drawable.ic_group,
                    "Tidak ada perangkat di filter ini", "Coba pilih filter lain."));
        }
    }

    /** hadir=0, dinas/izin/sakit=1, tidak/belum=2. */
    private int orderOf(String efektif, boolean expired) {
        if (expired || efektif.isEmpty()) return 2;
        if ("hadir".equals(efektif)) return 0;
        if ("tidak".equals(efektif)) return 2;
        return 1;
    }

    private int berandaFilterIndexOf(String label) {
        if (label.startsWith("Hadir")) return 1;
        if (label.startsWith("Dinas/Izin")) return 2;
        if (label.startsWith("Belum/Tidak")) return 3;
        return 0;
    }

    private LinearLayout staffCard(String nama, String jabatan, String efektif,
                                   boolean expired, JSONObject st, boolean bolehJanji) {
        int[] c = ui.statusColors(efektif, expired);
        LinearLayout card = ui.accentCard(c[2]);
        LinearLayout row = ui.row();
        row.addView(ui.avatar(UiKit.initials(nama), c[0], c[1], c[3], 44f));
        row.addView(ui.hspace(11));
        LinearLayout mid = ui.col();
        TextView nm = ui.text(nama, UiKit.INK, 14.5f, true);
        nm.setSingleLine(true);
        mid.addView(nm);
        mid.addView(ui.space(3));
        mid.addView(metaLine(R.drawable.ic_work, jabatan));
        mid.addView(ui.space(2));
        mid.addView(metaLine(R.drawable.ic_clock, waktuTeks(st, expired)));
        ui.weight(mid, 0);
        row.addView(mid);
        row.addView(ui.hspace(8));
        LinearLayout right = ui.col();
        right.addView(ui.statusBadge(ui.statusBadgeLabel(efektif, expired,
                st != null ? st.optString("label", "") : ""), c[0], c[1]));
        if (bolehJanji) {
            right.addView(ui.space(8));
            right.addView(janjiButton(nama, c[0] == UiKit.GREEN_DARK && c[1] == UiKit.GREEN_SOFT));
        }
        row.addView(right);
        card.addView(row);
        return card;
    }

    private String waktuTeks(JSONObject st, boolean expired) {
        if (st == null || expired) {
            return "Belum ada pembaruan";
        }
        String sejak = st.optString("sejak_teks", "");
        String jam = st.optString("jam_kejadian", "");
        if (sejak.isEmpty() && jam.isEmpty()) {
            return "Belum ada pembaruan";
        }
        if (sejak.toLowerCase().startsWith("di balai")) {
            return sejak;
        }
        return "Pembaruan " + (jam.isEmpty() ? sejak : jam);
    }

    /** Tombol Buat Janji: hijau solid untuk yang hadir, lembut untuk lainnya. */
    private LinearLayout janjiButton(final String nama, boolean hadir) {
        LinearLayout b = ui.row();
        b.setMinimumHeight(ui.dp(36));
        b.setPadding(ui.dp(12), 0, ui.dp(12), 0);
        b.setBackground(hadir
                ? ui.ripple(ui.vgrad(UiKit.GREEN, UiKit.GREEN_DARK, 18f))
                : ui.ripple(UiKit.GREEN_SOFT, UiKit.GREEN_LINE, 18f));
        b.addView(ui.icon(R.drawable.ic_calendar_plus, hadir ? Color.WHITE : UiKit.GREEN_DARK, 14f));
        b.addView(ui.hspace(6));
        b.addView(ui.text("Buat Janji", hadir ? Color.WHITE : UiKit.GREEN_DARK, 12f, true));
        ui.tap(b, new UiKit.Tap() {
            @Override public void onTap(View v) { openJanjiFor(nama); }
        });
        return b;
    }

    /** Lompat ke tab Janji dengan perangkat sudah terpilih. */
    private void openJanjiFor(String nama) {
        apptStaff = nama;
        if (tvApptStaff != null) {
            tvApptStaff.setText(nama);
            tvApptStaff.setTextColor(UiKit.INK);
        }
        setApptMode(false);
        switchTab("janji");
    }

    // --- Math & HTTP Helpers ------------------------------------------------

    private static double haversineM(double lat1, double lon1, double lat2, double lon2) {
        double r = 6371000.0;
        double p1 = Math.toRadians(lat1);
        double p2 = Math.toRadians(lat2);
        double dp = p2 - p1;
        double dl = Math.toRadians(lon2 - lon1);
        double a = Math.pow(Math.sin(dp / 2), 2) + Math.cos(p1) * Math.cos(p2) * Math.pow(Math.sin(dl / 2), 2);
        return 2 * r * Math.asin(Math.sqrt(Math.min(1.0, Math.max(0.0, a))));
    }

    private static class HttpResult {
        final int code;
        final String body;
        HttpResult(int code, String body) { this.code = code; this.body = body; }
    }

    private static HttpResult httpGet(String urlStr) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setRequestMethod("GET");
        conn.setConnectTimeout(5000);
        conn.setReadTimeout(6000);
        return readResponse(conn);
    }

    private static HttpResult httpPostJson(String urlStr, String jsonBody) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setRequestMethod("POST");
        conn.setDoOutput(true);
        conn.setConnectTimeout(5000);
        conn.setReadTimeout(6000);
        conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
        try (OutputStream os = conn.getOutputStream()) {
            os.write(jsonBody.getBytes(StandardCharsets.UTF_8));
        }
        return readResponse(conn);
    }

    private static HttpResult httpGetAuth(String urlStr, String token) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setRequestMethod("GET");
        conn.setConnectTimeout(5000);
        conn.setReadTimeout(6000);
        conn.setRequestProperty("Authorization", "Bearer " + token);
        return readResponse(conn);
    }

    private static HttpResult httpPostJsonAuth(String urlStr, String jsonBody, String token) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setRequestMethod("POST");
        conn.setDoOutput(true);
        conn.setConnectTimeout(5000);
        conn.setReadTimeout(6000);
        conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
        conn.setRequestProperty("Authorization", "Bearer " + token);
        try (OutputStream os = conn.getOutputStream()) {
            os.write(jsonBody.getBytes(StandardCharsets.UTF_8));
        }
        return readResponse(conn);
    }

    private static HttpResult httpPatchJson(String urlStr, String jsonBody, String token) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setRequestMethod("PATCH");
        conn.setDoOutput(true);
        conn.setConnectTimeout(5000);
        conn.setReadTimeout(6000);
        conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
        conn.setRequestProperty("Authorization", "Bearer " + token);
        try (OutputStream os = conn.getOutputStream()) {
            os.write(jsonBody.getBytes(StandardCharsets.UTF_8));
        }
        return readResponse(conn);
    }

    private static HttpResult readResponse(HttpURLConnection conn) throws Exception {
        int code = conn.getResponseCode();
        InputStream stream = code >= 400 ? conn.getErrorStream() : conn.getInputStream();
        StringBuilder sb = new StringBuilder();
        if (stream != null) {
            try (BufferedReader br = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
                String line;
                while ((line = br.readLine()) != null) sb.append(line);
            }
        }
        conn.disconnect();
        return new HttpResult(code, sb.toString());
    }

    private static String payloadToPretty(JSONObject obj) {
        try { return obj.toString(2); } catch (Exception e) { return obj.toString(); }
    }

}
