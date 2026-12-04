package id.desa.presensi;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import java.util.List;

/** Bangunan visual bersama: kartu, chip, badge, bar navigasi. Tanpa library eksternal. */
final class UiKit {

    static final int PAPER = Color.parseColor("#F6F4EF");
    static final int CARD = Color.parseColor("#FFFFFF");
    static final int LINE = Color.parseColor("#E5E1D8");
    static final int LINE_STRONG = Color.parseColor("#DCD8CE");
    static final int INK = Color.parseColor("#16211C");
    static final int INK_SOFT = Color.parseColor("#56625B");
    static final int GREEN = Color.parseColor("#1F6B4A");
    static final int GREEN_DARK = Color.parseColor("#175239");
    static final int GREEN_SOFT = Color.parseColor("#E6F0EA");
    static final int GREEN_LINE = Color.parseColor("#C9E2D3");
    static final int AMBER = Color.parseColor("#8A6100");
    static final int AMBER_SOFT = Color.parseColor("#FDF1D6");
    static final int AMBER_ACCENT = Color.parseColor("#D99B1E");
    static final int RED = Color.parseColor("#A2331F");
    static final int RED_SOFT = Color.parseColor("#FBE9E5");
    static final int RED_ACCENT = Color.parseColor("#D64531");
    static final int BLUE = Color.parseColor("#1D4E89");
    static final int BLUE_SOFT = Color.parseColor("#E6EFFA");
    static final int BLUE_ACCENT = Color.parseColor("#2F6FBD");
    static final int PURPLE = Color.parseColor("#5C3D8F");
    static final int PURPLE_SOFT = Color.parseColor("#F0EBF8");
    static final int PURPLE_ACCENT = Color.parseColor("#7D56B8");
    static final int NEUTRAL = Color.parseColor("#ECEAE3");
    static final int NEUTRAL_ACCENT = Color.parseColor("#B5BDB7");
    static final int NEUTRAL_INK = Color.parseColor("#4C554E");
    static final int FIELD_BG = Color.parseColor("#FCFBF8");
    static final int STRIP_BG = Color.parseColor("#F1EFE9");
    private static final int RIPPLE = Color.parseColor("#1F6B4A22");

    interface Tap { void onTap(View v); }
    interface NavSelect { void onSelected(String id); }

    static final class NavItem {
        final String id;
        final String label;
        final int iconRes;
        NavItem(String id, String label, int iconRes) {
            this.id = id;
            this.label = label;
            this.iconRes = iconRes;
        }
    }

    private final Activity act;

    UiKit(Activity act) {
        this.act = act;
    }

    int dp(float v) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, v, act.getResources().getDisplayMetrics()));
    }

    // --- Bentuk dasar --------------------------------------------------------

    GradientDrawable box(int bg, int border, float radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(bg);
        d.setCornerRadius(dp(radiusDp));
        if (border != Color.TRANSPARENT) {
            d.setStroke(dp(1), border);
        }
        return d;
    }

    GradientDrawable vgrad(int from, int to, float radiusDp) {
        GradientDrawable d = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM, new int[]{from, to});
        d.setCornerRadius(dp(radiusDp));
        return d;
    }

    GradientDrawable solid(int color, float radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radiusDp));
        return d;
    }

    /** Titik kecil warna solid, dipakai indikator live dan badge status. */
    View solidDot(int color, float sizeDp) {
        View v = new View(act);
        v.setBackground(solid(color, sizeDp / 2f));
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp)));
        return v;
    }

    /** Pil lembut tanpa ikon, untuk checklist bukti privasi. */
    LinearLayout solidBadge(String label, int fg, int bg) {
        LinearLayout l = row();
        l.setPadding(dp(10), dp(5), dp(10), dp(5));
        l.setBackground(solid(bg, 13f));
        l.addView(text(label, fg, 11.5f, true));
        return l;
    }

    /** Badge status: titik warna + label. */
    LinearLayout statusBadge(String label, int fg, int bg) {
        LinearLayout l = row();
        l.setPadding(dp(10), 0, dp(10), 0);
        l.setMinimumHeight(dp(26));
        l.setBackground(solid(bg, 13f));
        l.addView(solidDot(fg, 7f));
        l.addView(hspace(5));
        TextView tv = text(label, fg, 11.5f, true);
        tv.setSingleLine(true);
        l.addView(tv);
        return l;
    }

    /** Sel pada segmented pill; label di luar agar bisa diwarnai ulang. */
    LinearLayout segmentCell(TextView label, boolean on, Tap handler) {
        LinearLayout l = row();
        l.setGravity(Gravity.CENTER);
        l.setMinimumHeight(dp(42));
        l.setBackground(on ? vgrad(GREEN, GREEN_DARK, 999f) : solid(Color.TRANSPARENT, 999f));
        if (on) {
            l.setElevation(dp(2f));
        }
        weight(l, 0);
        l.addView(label);
        l.setTag(label);
        tap(l, handler);
        return l;
    }

    void styleSegment(TextView label, boolean on) {
        LinearLayout cell = (LinearLayout) label.getParent();
        cell.setBackground(on ? vgrad(GREEN, GREEN_DARK, 999f) : solid(Color.TRANSPARENT, 999f));
        cell.setElevation(on ? dp(2f) : 0f);
        label.setTextColor(on ? Color.WHITE : INK_SOFT);
        label.setTypeface(null, on ? Typeface.BOLD : Typeface.NORMAL);
    }

    /** Kartu dengan garis aksen vertikal di tepi kiri, ujung membulat. */
    private Drawable accentBox(int accent) {
        GradientDrawable bg = box(CARD, LINE, 16f);
        LayerDrawable layers = new LayerDrawable(new Drawable[]{bg, solid(accent, 2f)});
        layers.setLayerInset(1, dp(1), dp(9), dp(-3), dp(9));
        layers.setLayerSize(1, dp(4), -1);
        return layers;
    }

    Drawable ripple(Drawable content) {
        return new RippleDrawable(ColorStateList.valueOf(RIPPLE), content, content);
    }

    Drawable ripple(int bg, int border, float radiusDp) {
        GradientDrawable d = box(bg, border, radiusDp);
        return new RippleDrawable(ColorStateList.valueOf(RIPPLE), d, d);
    }

    void tap(View v, final Tap handler) {
        if (handler == null) {
            return;
        }
        v.setClickable(true);
        v.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View source) { handler.onTap(source); }
        });
    }

    /** Label teks di dalam tombol yang disusun bertumpuk ikon + teks. */
    static TextView labelOf(LinearLayout container) {
        for (int i = 0; i < container.getChildCount(); i++) {
            View child = container.getChildAt(i);
            if (child instanceof TextView) {
                return (TextView) child;
            }
        }
        return null;
    }

    // --- Teks ----------------------------------------------------------------

    TextView text(String s, int color, float sp, boolean bold) {
        TextView tv = new TextView(act);
        tv.setText(s);
        tv.setTextColor(color);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        if (bold) {
            tv.setTypeface(null, Typeface.BOLD);
        }
        return tv;
    }

    TextView caption(String s, int color) {
        TextView tv = text(s, color, 12f, false);
        tv.setLineSpacing(0f, 1.15f);
        return tv;
    }

    TextView sectionTitle(String s) {
        TextView tv = text(s, INK_SOFT, 11.5f, true);
        tv.setAllCaps(true);
        tv.setLetterSpacing(0.06f);
        return tv;
    }

    ImageView icon(int resId, int color, float sizeDp) {
        ImageView iv = new ImageView(act);
        iv.setImageResource(resId);
        iv.setColorFilter(color);
        iv.setLayoutParams(new LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp)));
        return iv;
    }

    // --- Kontainer -----------------------------------------------------------

    LinearLayout col() {
        LinearLayout l = new LinearLayout(act);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return l;
    }

    LinearLayout row() {
        LinearLayout l = new LinearLayout(act);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    /** Ruang kosong vertikal antar elemen dalam kolom. */
    View space(float dpValue) {
        View v = new View(act);
        v.setLayoutParams(new LinearLayout.LayoutParams(1, dp(dpValue)));
        return v;
    }

    /** Ruang kosong horizontal antar elemen dalam baris. */
    View hspace(float dpValue) {
        View v = new View(act);
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(dpValue), 1));
        return v;
    }

    /** Mengisi sisa lebar sehingga pasangan baris rata kiri-kanan. */
    void weight(View child, float startMarginDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.leftMargin = dp(startMarginDp);
        child.setLayoutParams(lp);
    }

    LinearLayout card() {
        LinearLayout l = col();
        l.setBackground(box(CARD, LINE, 16f));
        l.setPadding(dp(14), dp(14), dp(14), dp(14));
        l.setElevation(dp(1.5f));
        return l;
    }

    LinearLayout accentCard(int accent) {
        LinearLayout l = col();
        l.setBackground(accentBox(accent));
        l.setPadding(dp(15), dp(13), dp(13), dp(13));
        l.setElevation(dp(1.5f));
        return l;
    }

    View divider(int color) {
        View v = new View(act);
        v.setBackgroundColor(color);
        v.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(1)));
        return v;
    }

    // --- Komponen ------------------------------------------------------------

    TextView chip(String label, boolean on, Tap handler) {
        TextView tv = text(label, on ? Color.WHITE : INK_SOFT, 12.5f, true);
        tv.setGravity(Gravity.CENTER);
        tv.setBackground(ripple(on ? GREEN : CARD, on ? GREEN : LINE_STRONG, 20f));
        tv.setPadding(dp(14), 0, dp(14), 0);
        tv.setMinimumHeight(dp(40));
        tv.setSingleLine(true);
        tv.setTag(label);
        tap(tv, handler);
        return tv;
    }

    LinearLayout chipRow(List<String> labels, int activeIndex, Tap handler) {
        LinearLayout l = row();
        l.setPadding(0, dp(2), 0, dp(2));
        for (int i = 0; i < labels.size(); i++) {
            if (i > 0) {
                l.addView(hspace(8));
            }
            l.addView(chip(labels.get(i), i == activeIndex, handler));
        }
        return l;
    }

    /** Avatar inisial dengan ring warna status. */
    TextView avatar(String initials, int fg, int bg, int ring, float sizeDp) {
        TextView tv = text(initials, fg, sizeDp >= 46 ? 15f : 14f, true);
        tv.setGravity(Gravity.CENTER);
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(bg);
        d.setStroke(dp(2), ring);
        tv.setBackground(d);
        tv.setLayoutParams(new LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp)));
        return tv;
    }

    static String initials(String nama) {
        String bersih = nama.replaceAll(",.*$", "").trim();
        String[] part = bersih.split("\\s+");
        if (part.length == 0 || part[0].isEmpty()) {
            return "?";
        }
        if (part.length == 1) {
            return part[0].substring(0, 1).toUpperCase();
        }
        return ("" + Character.toUpperCase(part[0].charAt(0))
                + Character.toUpperCase(part[1].charAt(0)));
    }

    /** [teksBadge, latar, aksenGaris, ringAvatar] untuk satu status efektif. */
    int[] statusColors(String statusEfektif, boolean expired) {
        if (!expired && "hadir".equals(statusEfektif)) {
            return new int[]{GREEN_DARK, GREEN_SOFT, GREEN, GREEN_LINE};
        }
        if (!expired && "dinas_luar".equals(statusEfektif)) {
            return new int[]{AMBER, AMBER_SOFT, AMBER_ACCENT, AMBER_ACCENT};
        }
        if (!expired && "izin".equals(statusEfektif)) {
            return new int[]{BLUE, BLUE_SOFT, BLUE_ACCENT, BLUE_ACCENT};
        }
        if (!expired && "sakit".equals(statusEfektif)) {
            return new int[]{PURPLE, PURPLE_SOFT, PURPLE_ACCENT, PURPLE_ACCENT};
        }
        if (!expired && "tidak".equals(statusEfektif)) {
            return new int[]{RED, RED_SOFT, RED_ACCENT, RED_ACCENT};
        }
        return new int[]{NEUTRAL_INK, NEUTRAL, NEUTRAL_ACCENT, NEUTRAL_ACCENT};
    }

    String statusBadgeLabel(String statusEfektif, boolean expired, String fallback) {
        if (expired || statusEfektif == null || statusEfektif.isEmpty()) {
            return "Belum Update";
        }
        if ("hadir".equals(statusEfektif)) return "Ada di Balai";
        if ("dinas_luar".equals(statusEfektif)) return "Dinas Luar";
        if ("izin".equals(statusEfektif)) return "Izin";
        if ("sakit".equals(statusEfektif)) return "Sakit";
        if ("tidak".equals(statusEfektif)) return "Tidak Ada";
        return fallback == null || fallback.isEmpty() ? "Belum Update" : fallback;
    }

    LinearLayout primaryButton(String label, int iconRes, Tap handler) {
        LinearLayout l = row();
        l.setGravity(Gravity.CENTER);
        l.setBackground(ripple(vgrad(GREEN, GREEN_DARK, 14f)));
        l.setMinimumHeight(dp(50));
        l.setPadding(dp(16), dp(12), dp(16), dp(12));
        if (iconRes != 0) {
            l.addView(icon(iconRes, Color.WHITE, 21f));
            l.addView(hspace(9));
        }
        TextView tv = text(label, Color.WHITE, 15f, true);
        tv.setSingleLine(true);
        l.addView(tv);
        l.setElevation(dp(2f));
        tap(l, handler);
        return l;
    }

    LinearLayout secondaryButton(String label, int iconRes, int fg, int border, Tap handler) {
        LinearLayout l = row();
        l.setGravity(Gravity.CENTER);
        l.setBackground(ripple(CARD, border, 14f));
        l.setMinimumHeight(dp(46));
        l.setPadding(dp(14), dp(11), dp(14), dp(11));
        if (iconRes != 0) {
            l.addView(icon(iconRes, fg, 19f));
            l.addView(hspace(9));
        }
        TextView tv = text(label, fg, 14f, true);
        tv.setSingleLine(true);
        l.addView(tv);
        tap(l, handler);
        return l;
    }

    /** Label di atas, lalu input apa pun yang sudah diberi isi. */
    LinearLayout field(String label, View input) {
        LinearLayout l = col();
        l.addView(text(label, INK_SOFT, 12f, true));
        l.addView(space(5));
        input.setBackground(box(FIELD_BG, LINE_STRONG, 12f));
        input.setMinimumHeight(dp(48));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        input.setLayoutParams(lp);
        l.addView(input);
        return l;
    }

    /** Baris kunci: nilai untuk panel diagnostik dan jam layanan. */
    LinearLayout kvRow(String key, String value) {
        LinearLayout l = row();
        l.setPadding(0, dp(8), 0, dp(8));
        TextView k = text(key, INK_SOFT, 12.5f, false);
        k.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView v = text(value, INK, 12.5f, true);
        v.setGravity(Gravity.END);
        l.addView(k);
        l.addView(v);
        return l;
    }

    LinearLayout menuRow(int iconRes, String title, String sub, Tap handler) {
        LinearLayout l = row();
        l.setMinimumHeight(dp(56));
        l.setPadding(dp(14), dp(12), dp(14), dp(12));
        l.setBackground(ripple(CARD, Color.TRANSPARENT, 14f));
        l.addView(icon(iconRes, GREEN, 21f));
        l.addView(hspace(12));
        LinearLayout mid = col();
        mid.addView(text(title, INK, 14.5f, true));
        if (sub != null && !sub.isEmpty()) {
            mid.addView(text(sub, INK_SOFT, 12f, false));
        }
        weight(mid, 0);
        l.addView(mid);
        l.addView(icon(R.drawable.ic_chevron, INK_SOFT, 18f));
        tap(l, handler);
        return l;
    }

    LinearLayout emptyState(int iconRes, String title, String sub) {
        LinearLayout l = col();
        l.setGravity(Gravity.CENTER);
        l.setPadding(dp(14), dp(28), dp(14), dp(28));
        ImageView iv = new ImageView(act);
        iv.setImageResource(iconRes);
        iv.setColorFilter(Color.parseColor("#8A938B"));
        iv.setBackground(solid(NEUTRAL, 28f));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(56), dp(56));
        lp.gravity = Gravity.CENTER;
        lp.bottomMargin = dp(10);
        iv.setLayoutParams(lp);
        iv.setPadding(dp(15), dp(15), dp(15), dp(15));
        l.addView(iv);
        l.addView(text(title, INK, 13.5f, true));
        l.addView(text(sub, INK_SOFT, 12f, false));
        return l;
    }

    ProgressBar thinProgress() {
        ProgressBar pb = new ProgressBar(act, null, android.R.attr.progressBarStyleHorizontal);
        pb.setIndeterminate(true);
        pb.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(4)));
        return pb;
    }

    // --- Kerangka layar ------------------------------------------------------

    private LinearLayout barIcon(int iconRes, Tap handler) {
        LinearLayout l = row();
        l.setGravity(Gravity.CENTER);
        l.setBackground(ripple(Color.TRANSPARENT, Color.TRANSPARENT, 24f));
        l.setLayoutParams(new LinearLayout.LayoutParams(dp(48), dp(48)));
        l.addView(icon(iconRes, GREEN, 22f));
        if (handler == null) {
            l.setVisibility(View.INVISIBLE);
        } else {
            tap(l, handler);
        }
        return l;
    }

    /** Top app bar: judul di kiri, maksimal dua ikon aksi di kanan. */
    LinearLayout topBar(TextView titleView, Tap shield, Tap settings) {
        LinearLayout bar = row();
        bar.setMinimumHeight(dp(56));
        bar.setPadding(dp(6), 0, dp(8), 0);
        bar.setBackgroundColor(CARD);
        bar.setElevation(dp(3));
        weight(titleView, 0);
        bar.addView(titleView);
        bar.addView(barIcon(R.drawable.ic_shield, shield));
        bar.addView(barIcon(R.drawable.ic_settings, settings));
        return bar;
    }

    /** Header lembut untuk halaman Janji Temu dan Jadwal. */
    LinearLayout pageHeader(String title, String sub, int iconRes, Tap refresh) {
        LinearLayout l = row();
        l.setBackground(new GradientDrawable(
                GradientDrawable.Orientation.BL_TR, new int[]{PAPER, Color.parseColor("#E3EFE8")}));
        l.setPadding(dp(14), dp(10), dp(8), dp(6));
        LinearLayout tile = row();
        tile.setGravity(Gravity.CENTER);
        tile.setBackground(box(GREEN_SOFT, GREEN_LINE, 14f));
        tile.setLayoutParams(new LinearLayout.LayoutParams(dp(44), dp(44)));
        tile.addView(icon(iconRes, GREEN_DARK, 22f));
        l.addView(tile);
        l.addView(hspace(12));
        LinearLayout mid = col();
        mid.addView(text(title, INK, 19f, true));
        mid.addView(text(sub, INK_SOFT, 12f, false));
        weight(mid, 0);
        l.addView(mid);
        l.addView(barIcon(R.drawable.ic_refresh, refresh));
        return l;
    }

    /** Badge status janji: ikon + label. */
    LinearLayout iconBadge(String label, int fg, int bg, int iconRes) {
        LinearLayout l = row();
        l.setPadding(dp(10), dp(4), dp(10), dp(4));
        l.setBackground(solid(bg, 13f));
        l.addView(icon(iconRes, fg, 12f));
        l.addView(hspace(5));
        TextView tv = text(label, fg, 11.5f, true);
        tv.setSingleLine(true);
        l.addView(tv);
        return l;
    }

    LinearLayout bottomNav(List<NavItem> items, String activeId, final NavSelect select) {
        LinearLayout bar = row();
        bar.setPadding(dp(6), dp(6), dp(6), dp(8));
        bar.setBackgroundColor(CARD);
        bar.setElevation(dp(8));
        for (NavItem item : items) {
            LinearLayout col = col();
            col.setGravity(Gravity.CENTER);
            col.setMinimumHeight(dp(48));
            col.setPadding(0, dp(5), 0, dp(4));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMargins(dp(2), 0, dp(2), 0);
            col.setLayoutParams(lp);
            boolean on = item.id.equals(activeId);
            col.setBackground(ripple(on ? GREEN_SOFT : Color.TRANSPARENT, Color.TRANSPARENT, 12f));
            ImageView iv = new ImageView(act);
            iv.setImageResource(item.iconRes);
            iv.setColorFilter(on ? GREEN_DARK : INK_SOFT);
            iv.setLayoutParams(new LinearLayout.LayoutParams(dp(22), dp(22)));
            col.addView(iv);
            col.addView(space(3));
            TextView tv = text(item.label, on ? GREEN_DARK : INK_SOFT, 11f, on);
            tv.setSingleLine(true);
            col.addView(tv);
            final String id = item.id;
            col.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { select.onSelected(id); }
            });
            bar.addView(col);
        }
        return bar;
    }

    /** Menempel atau melepas angka badge pada tab navigasi. */
    void setNavBadge(LinearLayout navBar, int itemIndex, int count) {
        View item = navBar.getChildAt(itemIndex);
        if (!(item instanceof LinearLayout)) {
            return;
        }
        LinearLayout col = (LinearLayout) item;
        TextView existing = null;
        for (int i = 0; i < col.getChildCount(); i++) {
            View c = col.getChildAt(i);
            if ("badge".equals(c.getTag())) {
                existing = (TextView) c;
            }
        }
        if (count <= 0) {
            if (existing != null) {
                existing.setVisibility(View.GONE);
            }
            return;
        }
        if (existing == null) {
            existing = new TextView(act);
            existing.setTag("badge");
            existing.setTextColor(Color.WHITE);
            existing.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
            existing.setTypeface(null, Typeface.BOLD);
            existing.setGravity(Gravity.CENTER);
            existing.setBackground(solid(RED, 8.5f));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(17), dp(17));
            lp.gravity = Gravity.TOP | Gravity.END;
            lp.topMargin = dp(1);
            lp.rightMargin = dp(6);
            existing.setLayoutParams(lp);
            col.addView(existing);
        }
        existing.setText(String.valueOf(count));
        existing.setVisibility(View.VISIBLE);
    }

    /** Kotak catatan pada kartu janji. */
    LinearLayout noteBox(String title, String body, boolean positif) {
        LinearLayout l = row();
        l.setGravity(Gravity.TOP);
        l.setBackground(solid(positif ? GREEN_SOFT : RED_SOFT, 12f));
        l.setPadding(dp(11), dp(10), dp(11), dp(10));
        l.addView(icon(R.drawable.ic_chat, positif ? GREEN_DARK : RED, 16f));
        l.addView(hspace(9));
        LinearLayout mid = col();
        mid.addView(text(title, positif ? GREEN_DARK : RED, 12f, true));
        mid.addView(text(body, positif ? Color.parseColor("#123F2C") : Color.parseColor("#7C2717"),
                12f, false));
        weight(mid, 0);
        l.addView(mid);
        return l;
    }

    /** Strip indikator sensor satu baris. */
    LinearLayout sensorStrip(boolean gpsSiap, boolean wifiCocok, boolean bleAktif, Tap detail) {
        LinearLayout l = row();
        l.setMinimumHeight(dp(42));
        l.setBackground(box(STRIP_BG, LINE, 12f));
        l.setPadding(dp(12), dp(8), dp(10), dp(8));
        l.addView(sensorLabel("GPS: " + (gpsSiap ? "Siap" : "Belum"), gpsSiap));
        l.addView(hspace(6));
        l.addView(sensorLabel("Wi-Fi: " + (wifiCocok ? "Cocok" : "Beda"), wifiCocok));
        l.addView(hspace(6));
        l.addView(sensorLabel("BLE: " + (bleAktif ? "Aktif" : "Off"), false));
        l.addView(hspace(6));
        TextView more = text("Detail", GREEN_DARK, 12f, true);
        weight(more, 0);
        more.setGravity(Gravity.END);
        l.addView(more);
        if (detail != null) {
            tap(l, detail);
            tap(more, detail);
        }
        return l;
    }

    private TextView sensorLabel(String s, boolean aktif) {
        TextView tv = text(s, aktif ? GREEN_DARK : INK_SOFT, 11.5f, true);
        tv.setSingleLine(true);
        return tv;
    }

    /** Kartu aksi status 2x2, mengisi setengah lebar baris. */
    LinearLayout quickAction(int iconRes, String label, String sub, int iconColor, Tap handler) {
        LinearLayout l = col();
        l.setGravity(Gravity.CENTER);
        l.setMinimumHeight(dp(58));
        l.setPadding(dp(8), dp(8), dp(8), dp(8));
        l.setBackground(ripple(CARD, LINE_STRONG, 14f));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        l.setLayoutParams(lp);
        l.addView(icon(iconRes, iconColor, 19f));
        l.addView(space(2));
        l.addView(text(label, INK, 13f, true));
        l.addView(text(sub, INK_SOFT, 11f, false));
        tap(l, handler);
        return l;
    }

    Drawable greenTile(float radiusDp) {
        return vgrad(GREEN, GREEN_DARK, radiusDp);
    }
}
