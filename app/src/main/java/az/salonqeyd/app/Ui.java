package az.salonqeyd.app;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Kodla qurulan interfeys üçün kiçik köməkçi alətlər (XML layout istifadə olunmur). */
final class Ui {
    static final int BG = 0xFF0A1428;
    static final int CARD = 0xFF0F1E3C;
    static final int FIELD = 0xFF14284F;
    static final int STROKE = 0xFF1E3A6E;
    static final int TEXT = 0xFFE8EEFB;
    static final int MUTED = 0xFF8FA3C7;
    static final int BLUE = 0xFF1E88FF;
    static final int GREEN = 0xFF2EE66B;
    static final int RED = 0xFFE5365B;
    static final int DARK = 0xFF06101F;

    private Ui() {
    }

    static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    static GradientDrawable box(Context c, int fill, int stroke, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(c, radiusDp));
        if (stroke != 0) {
            g.setStroke(dp(c, 1), stroke);
        }
        return g;
    }

    static Drawable ripple(Context c, int fill, int stroke, float radiusDp) {
        return new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), box(c, fill, stroke, radiusDp), null);
    }

    static TextView text(Context c, CharSequence s, float sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) {
            t.setTypeface(Typeface.DEFAULT_BOLD);
        }
        return t;
    }

    static LinearLayout card(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        int p = dp(c, 18);
        l.setPadding(p, p, p, p);
        l.setBackground(box(c, CARD, STROKE, 16));
        return l;
    }

    static Button button(Context c, String label, int fill, int fg, int stroke) {
        Button b = new Button(c);
        b.setAllCaps(false);
        b.setText(label);
        b.setTextColor(fg);
        b.setTextSize(16);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setBackground(ripple(c, fill, stroke, 12));
        b.setStateListAnimator(null);
        b.setMinHeight(dp(c, 52));
        b.setMinimumHeight(dp(c, 52));
        return b;
    }

    /** Yan-yana düymələrdən ibarət seçim sətri. */
    static final class Segmented extends LinearLayout {
        interface OnPick {
            void onPick(int index);
        }

        private final TextView[] items;

        Segmented(Context c, String[] labels, int selected, final OnPick cb) {
            super(c);
            setOrientation(HORIZONTAL);
            items = new TextView[labels.length];
            for (int i = 0; i < labels.length; i++) {
                TextView t = text(c, labels[i], 14, TEXT, true);
                t.setGravity(Gravity.CENTER);
                t.setPadding(dp(c, 6), dp(c, 12), dp(c, 6), dp(c, 12));
                final int idx = i;
                t.setOnClickListener(v -> {
                    select(idx);
                    if (cb != null) {
                        cb.onPick(idx);
                    }
                });
                LayoutParams lp = new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f);
                lp.setMargins(dp(c, 3), 0, dp(c, 3), 0);
                addView(t, lp);
                items[i] = t;
            }
            select(selected);
        }

        void select(int index) {
            for (int j = 0; j < items.length; j++) {
                boolean on = j == index;
                items[j].setBackground(box(getContext(), on ? BLUE : FIELD, on ? BLUE : STROKE, 10));
                items[j].setTextColor(on ? Color.WHITE : MUTED);
            }
        }
    }
}
