package com.ejemplo.notas;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.text.TextUtils;
import android.util.AtomicFile;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.*;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

public class MainActivity extends Activity {
    private boolean dark;
    private String current;   // nombre del archivo abierto; null = lista
    private EditText editor;
    private int bg, card, fg, soft, accent;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        dark = getPreferences(MODE_PRIVATE).getBoolean("dark", false);
        String id = state == null ? null : state.getString("id");
        if (id == null) showList(); else openNote(id);
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putString("id", current);
    }

    @Override protected void onPause() {
        super.onPause();
        save();
    }

    @Override public void onBackPressed() {
        if (current == null) super.onBackPressed();
        else if (save()) showList();
    }

    private void colors() {
        bg = Color.parseColor(dark ? "#121614" : "#F6F5F0");
        card = Color.parseColor(dark ? "#1E2421" : "#FFFFFF");
        fg = Color.parseColor(dark ? "#E8ECE9" : "#1C2320");
        soft = Color.parseColor(dark ? "#9AA6A0" : "#65706A");
        accent = Color.parseColor(dark ? "#86CBB5" : "#2F6F5E");
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private TextView text(String s, int size, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        return t;
    }

    private TextView button(String s, Runnable action) {
        TextView b = text(s, 16, accent);
        b.setGravity(Gravity.CENTER);
        b.setMinWidth(dp(48));
        b.setMinHeight(dp(48));
        b.setPadding(dp(12), 0, dp(12), 0);
        b.setOnClickListener(v -> action.run());
        return b;
    }

    private LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private void show(LinearLayout content) {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(bg);
        content.setPadding(dp(16), dp(8), dp(16), dp(8));
        root.addView(content);
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            root.setOnApplyWindowInsetsListener((v, in) -> {
                android.graphics.Insets i = in.getInsets(WindowInsets.Type.systemBars()
                        | WindowInsets.Type.ime() | WindowInsets.Type.displayCutout());
                v.setPadding(i.left, i.top, i.right, i.bottom);
                return WindowInsets.CONSUMED;
            });
        }
        setContentView(root);
        getWindow().setStatusBarColor(bg);
        getWindow().setNavigationBarColor(bg);
        if (Build.VERSION.SDK_INT >= 30) {
            int mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                    | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            getWindow().getInsetsController().setSystemBarsAppearance(dark ? 0 : mask, mask);
        } else {
            getWindow().getDecorView().setSystemUiVisibility(dark ? 0
                    : View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        }
        root.requestApplyInsets();
    }

    private void showList() {
        current = null;
        editor = null;
        colors();
        LinearLayout page = column();

        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.addView(text("Mis notas", 28, fg), new LinearLayout.LayoutParams(0, -2, 1));
        bar.addView(button(dark ? "☀ Claro" : "☾ Oscuro", () -> {
            dark = !dark;
            getPreferences(MODE_PRIVATE).edit().putBoolean("dark", dark).apply();
            showList();
        }));
        page.addView(bar);

        LinearLayout list = column();
        File[] files = getFilesDir().listFiles((d, n) -> n.endsWith(".txt"));
        if (files == null) {
            toast("No se pudieron leer las notas");
            files = new File[0];
        }
        Arrays.sort(files, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
        for (File f : files) {
            String body = read(f.getName());
            TextView item = text(body == null ? "(no se pudo leer)" : body.trim(), 16, fg);
            item.setMaxLines(3);
            item.setEllipsize(TextUtils.TruncateAt.END);
            item.setPadding(dp(16), dp(16), dp(16), dp(16));
            GradientDrawable shape = new GradientDrawable();
            shape.setColor(card);
            shape.setCornerRadius(dp(14));
            item.setBackground(shape);
            if (body != null) item.setOnClickListener(v -> openNote(f.getName()));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.setMargins(0, dp(6), 0, dp(6));
            list.addView(item, lp);
        }
        if (files.length == 0) list.addView(text("Aún no hay notas.", 16, soft));
        ScrollView scroll = new ScrollView(this);
        scroll.addView(list);
        page.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        page.addView(button("+ Nueva nota", () -> openNote(System.currentTimeMillis() + ".txt")));
        show(page);
    }

    private void openNote(String id) {
        colors();
        String body = new File(getFilesDir(), id).exists()
                || new File(getFilesDir(), id + ".bak").exists() ? read(id) : "";
        if (body == null) {
            toast("No se pudo abrir la nota");
            showList();
            return;
        }
        current = id;
        LinearLayout page = column();
        LinearLayout bar = new LinearLayout(this);
        bar.addView(button("← Volver", this::onBackPressed));
        bar.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
        bar.addView(button("Eliminar", () -> new AlertDialog.Builder(this, dark
                ? android.R.style.Theme_Material_Dialog_Alert
                : android.R.style.Theme_Material_Light_Dialog_Alert)
                .setMessage("¿Eliminar esta nota?")
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Eliminar", (d, w) -> {
                    new AtomicFile(new File(getFilesDir(), current)).delete();
                    showList();
                }).show()));
        page.addView(bar);

        editor = new EditText(this);
        editor.setText(body);
        editor.setSelection(editor.length());
        editor.setHint("Escribe aquí…");
        editor.setTextSize(18);
        editor.setTextColor(fg);
        editor.setHintTextColor(soft);
        editor.setBackground(null);
        editor.setGravity(Gravity.TOP | Gravity.START);
        editor.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        page.addView(editor, new LinearLayout.LayoutParams(-1, 0, 1));
        show(page);
        editor.requestFocus();
    }

    private String read(String id) {
        try {
            return new String(new AtomicFile(new File(getFilesDir(), id)).readFully(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            return null;
        }
    }

    /** Guarda la nota abierta; si quedó vacía, la borra. */
    private boolean save() {
        if (current == null || editor == null) return true;
        AtomicFile file = new AtomicFile(new File(getFilesDir(), current));
        String body = editor.getText().toString();
        if (body.trim().isEmpty()) {
            file.delete();
            return true;
        }
        if (body.equals(read(current))) return true;   // no cambia el orden
        FileOutputStream out = null;
        try {
            out = file.startWrite();
            out.write(body.getBytes(StandardCharsets.UTF_8));
            file.finishWrite(out);
            return true;
        } catch (IOException e) {
            if (out != null) file.failWrite(out);
            toast("No se pudo guardar la nota");
            return false;
        }
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }
}
