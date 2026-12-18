package az.salonqeyd.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Çəkilmiş videoların siyahısı. Toxun: izlə. Uzun bas: sil. */
public class VideosActivity extends Activity {
    private final List<File> files = new ArrayList<>();
    private BaseAdapter adapter;
    private TextView summary;
    private TextView empty;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        final int pad = Ui.dp(this, 20);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.BG);
        root.setPadding(pad, pad, pad, pad);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(android.view.Gravity.CENTER_VERTICAL);
        Button back = Ui.button(this, "‹ Geri", Ui.FIELD, Ui.TEXT, Ui.STROKE);
        back.setMinWidth(Ui.dp(this, 90));
        header.addView(back);
        TextView title = Ui.text(this, "Çəkiliş videoları", 22, Ui.TEXT, true);
        title.setPadding(Ui.dp(this, 16), 0, 0, 0);
        header.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button clear = Ui.button(this, "Hamısını sil", Ui.FIELD, Ui.RED, Ui.RED);
        header.addView(clear);
        root.addView(header);

        summary = Ui.text(this, "", 13, Ui.MUTED, false);
        LinearLayout.LayoutParams sumLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sumLp.topMargin = Ui.dp(this, 12);
        sumLp.bottomMargin = Ui.dp(this, 8);
        root.addView(summary, sumLp);

        empty = Ui.text(this, "Hələ heç bir video yoxdur.", 15, Ui.MUTED, false);
        empty.setPadding(0, Ui.dp(this, 24), 0, 0);
        root.addView(empty);

        ListView list = new ListView(this);
        list.setDivider(new ColorDrawable(Color.TRANSPARENT));
        list.setDividerHeight(Ui.dp(this, 8));
        adapter = new VideoAdapter(this);
        list.setAdapter(adapter);
        root.addView(list, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        list.setOnItemClickListener((parent, view, position, id) -> {
            File f = files.get(position);
            if (isBeingWritten(f)) {
                Toast.makeText(this, "Bu video hazırda yazılır. Qeydi dayandırın.", Toast.LENGTH_SHORT).show();
                return;
            }
            Intent i = new Intent(this, PlayerActivity.class).putExtra(PlayerActivity.EXTRA_PATH, f.getAbsolutePath());
            startActivity(i);
        });
        list.setOnItemLongClickListener((parent, view, position, id) -> {
            confirmDelete(files.get(position));
            return true;
        });

        back.setOnClickListener(v -> finish());
        clear.setOnClickListener(v -> confirmDeleteAll());

        setContentView(root);
    }

    @Override
    protected void onResume() {
        super.onResume();
        reload();
    }

    private boolean isBeingWritten(File f) {
        return RecorderService.state == RecorderService.STATE_RECORDING
                && f.getName().equals(RecorderService.currentFile);
    }

    private void reload() {
        files.clear();
        files.addAll(Arrays.asList(Storage.list(this)));
        long total = 0;
        for (File f : files) {
            total += f.length();
        }
        summary.setText(files.size() + " video · " + Storage.human(total));
        empty.setVisibility(files.isEmpty() ? View.VISIBLE : View.GONE);
        adapter.notifyDataSetChanged();
    }

    private void confirmDelete(final File f) {
        if (isBeingWritten(f)) {
            Toast.makeText(this, "Bu video hazırda yazılır.", Toast.LENGTH_SHORT).show();
            return;
        }
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Video silinsin?")
                .setMessage(f.getName())
                .setPositiveButton("Sil", (d, w) -> {
                    f.delete();
                    reload();
                })
                .setNegativeButton("Ləğv et", null)
                .show();
    }

    private void confirmDeleteAll() {
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Bütün videolar silinsin?")
                .setMessage("Bu əməliyyat geri qaytarılmır.")
                .setPositiveButton("Hamısını sil", (d, w) -> {
                    for (File f : new ArrayList<>(files)) {
                        if (!isBeingWritten(f)) {
                            f.delete();
                        }
                    }
                    reload();
                })
                .setNegativeButton("Ləğv et", null)
                .show();
    }

    private final class VideoAdapter extends BaseAdapter {
        private final Context ctx;

        VideoAdapter(Context c) {
            ctx = c;
        }

        @Override
        public int getCount() {
            return files.size();
        }

        @Override
        public Object getItem(int position) {
            return files.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            LinearLayout row;
            TextView name;
            TextView meta;
            if (convertView == null) {
                row = new LinearLayout(ctx);
                row.setOrientation(LinearLayout.VERTICAL);
                int p = Ui.dp(ctx, 14);
                row.setPadding(p, p, p, p);
                row.setBackground(Ui.box(ctx, Ui.CARD, Ui.STROKE, 12));
                name = Ui.text(ctx, "", 15, Ui.TEXT, true);
                meta = Ui.text(ctx, "", 12, Ui.MUTED, false);
                row.addView(name);
                row.addView(meta);
                row.setTag(new TextView[]{name, meta});
            } else {
                row = (LinearLayout) convertView;
                TextView[] tv = (TextView[]) row.getTag();
                name = tv[0];
                meta = tv[1];
            }
            File f = files.get(position);
            name.setText(f.getName());
            String when = new SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.US).format(new Date(f.lastModified()));
            String extra = isBeingWritten(f) ? " · hazırda yazılır" : "";
            meta.setText(Storage.human(f.length()) + " · " + when + extra);
            return row;
        }
    }
}
