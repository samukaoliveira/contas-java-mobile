package br.com.contas.mobile.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import br.com.contas.mobile.util.Amounts;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

public final class Ui {
    public static final int BG = 0xfff2f6f7, INK = 0xff123343, MUTED = 0xff496270,
            TEAL = 0xff087e83, WHITE = 0xffffffff, RED = 0xffa43139, LINE = 0xffd9e5e8;
    private final Activity a;
    public Ui(Activity a) { this.a = a; }
    public int dp(float d) { return Math.round(d * a.getResources().getDisplayMetrics().density); }
    public GradientDrawable shape(int color, int radius, int stroke) {
        GradientDrawable d = new GradientDrawable(); d.setColor(color); d.setCornerRadius(dp(radius));
        if (stroke != 0) d.setStroke(dp(1), stroke);
        return d;
    }
    public LinearLayout column() {
        LinearLayout l = new LinearLayout(a); l.setOrientation(LinearLayout.VERTICAL); return l;
    }
    public LinearLayout row() {
        LinearLayout l = new LinearLayout(a); l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL); return l;
    }
    public void pad(View v, int n) { v.setPadding(dp(n), dp(n), dp(n), dp(n)); }
    public void add(LinearLayout parent, View child) {
        parent.addView(child, new LinearLayout.LayoutParams(-1, -2));
    }
    public void gap(LinearLayout parent, int height) {
        parent.addView(new View(a), new LinearLayout.LayoutParams(1, dp(height)));
    }
    public TextView text(String value, int size, int color, boolean bold) {
        TextView t = new TextView(a); t.setText(value); t.setTextSize(size); t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return t;
    }
    public TextView title(String s) { return text(s, 22, INK, true); }
    public TextView subtitle(String s) { return text(s, 14, MUTED, false); }
    public TextView button(String label, boolean primary, Runnable action) {
        TextView t = text(label, 14, primary ? WHITE : TEAL, true);
        t.setGravity(Gravity.CENTER); t.setMinHeight(dp(44)); t.setPadding(dp(12), dp(8), dp(12), dp(8));
        t.setBackground(shape(primary ? TEAL : WHITE, 12, primary ? 0 : LINE));
        t.setOnClickListener(v -> action.run()); t.setFocusable(true); return t;
    }
    public LinearLayout card() {
        LinearLayout l = column(); pad(l, 14); l.setBackground(shape(WHITE, 16, LINE)); return l;
    }
    public void cardIn(LinearLayout parent, View card) { add(parent, card); gap(parent, 10); }
    public void clickable(View v, Runnable action) { v.setOnClickListener(x -> action.run()); v.setFocusable(true); }
    public void confirm(String title, String message, Runnable action) {
        new AlertDialog.Builder(a).setTitle(title).setMessage(message).setNegativeButton("Cancelar", null)
                .setPositiveButton("Confirmar", (d, w) -> action.run()).show();
    }
    public void options(String title, String[] labels, java.util.function.IntConsumer action) {
        new AlertDialog.Builder(a).setTitle(title).setItems(labels, (d, w) -> action.accept(w))
                .setNegativeButton("Fechar", null).show();
    }
    public static final class Choice {
        public final String value, label;
        public Choice(Object value, String label) { this.value = value == null ? "" : value.toString(); this.label = label; }
        @Override public String toString() { return label; }
    }
    public static List<Choice> choices(String... values) {
        List<Choice> c = new ArrayList<>(); for (String v : values) c.add(new Choice(v, v)); return c;
    }

    public final class Form {
        public final LinearLayout view = column();
        private final Map<String, java.util.function.Supplier<String>> values = new HashMap<>();
        private final Map<String, EditText> inputs = new HashMap<>();
        Form() { pad(view, 16); }
        private void label(String label) { add(view, Ui.this.text(label, 14, MUTED, true)); gap(view, 4); }
        public Form text(String key, String label, String initial) { return input(key, label, initial, InputType.TYPE_CLASS_TEXT); }
        public Form password(String key, String label) {
            Form f = input(key, label, "", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
            inputs.get(key).setSaveEnabled(false); return f;
        }
        public Form amount(String key, String label, BigDecimal initial) {
            return input(key, label, initial == null ? "" : Amounts.input(initial),
                    InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL | InputType.TYPE_NUMBER_FLAG_SIGNED);
        }
        public Form integer(String key, String label, String initial) {
            return input(key, label, initial, InputType.TYPE_CLASS_NUMBER);
        }
        private Form input(String key, String label, String initial, int type) {
            label(label); EditText e = new EditText(a); e.setSingleLine(true); e.setInputType(type);
            e.setText(initial == null ? "" : initial); e.setTextColor(INK); add(view, e); gap(view, 10);
            inputs.put(key, e); values.put(key, () -> e.getText().toString().trim()); return this;
        }
        public EditText inputView(String key) { return inputs.get(key); }
        public Form date(String key, String label, String initial) {
            label(label);
            TextView t = button(initial == null || initial.isEmpty() ? "Selecionar data" : initial, false, () -> {});
            final String[] value = { initial == null ? "" : initial };
            t.setOnClickListener(v -> {
                LocalDate d; try { d = LocalDate.parse(value[0]); } catch (Exception e) { d = LocalDate.now(); }
                new DatePickerDialog(a, (picker, y, m, day) -> {
                    value[0] = LocalDate.of(y, m + 1, day).toString(); t.setText(value[0]);
                }, d.getYear(), d.getMonthValue() - 1, d.getDayOfMonth()).show();
            });
            add(view, t); gap(view, 10); values.put(key, () -> value[0]); return this;
        }
        public Form choice(String key, String label, List<Choice> options, Object selected) {
            label(label); Spinner s = new Spinner(a);
            ArrayAdapter<Choice> adapter = new ArrayAdapter<>(a, android.R.layout.simple_spinner_item, options);
            adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item); s.setAdapter(adapter);
            String wanted = selected == null ? "" : selected.toString();
            for (int i = 0; i < options.size(); i++) if (wanted.equals(options.get(i).value)) s.setSelection(i);
            add(view, s); gap(view, 10);
            values.put(key, () -> s.getSelectedItem() == null ? "" : ((Choice) s.getSelectedItem()).value); return this;
        }
        public Form check(String key, String label, boolean initial) {
            CheckBox c = new CheckBox(a); c.setText(label); c.setChecked(initial); add(view, c);
            values.put(key, () -> Boolean.toString(c.isChecked())); return this;
        }
        public String get(String key) {
            java.util.function.Supplier<String> v = values.get(key); return v == null ? "" : v.get();
        }
        public String required(String key) {
            String s = get(key); if (s.isEmpty()) throw new IllegalArgumentException("Preencha os campos obrigatórios."); return s;
        }
        public BigDecimal amount(String key) { return Amounts.parse(get(key)); }
        public BigDecimal positive(String key) {
            BigDecimal v = amount(key); if (v.signum() <= 0) throw new IllegalArgumentException("O valor deve ser positivo."); return v;
        }
        public Long id(String key) { String s = get(key); return s.isEmpty() ? null : Long.valueOf(s); }
        public boolean checked(String key) { return Boolean.parseBoolean(get(key)); }
    }
    public Form form() { return new Form(); }
    public void showForm(String title, Form form, String action, java.util.function.Consumer<Form> save) {
        ScrollView scroll = new ScrollView(a); scroll.addView(form.view);
        AlertDialog dialog = new AlertDialog.Builder(a).setTitle(title).setView(scroll)
                .setNegativeButton("Cancelar", null).setPositiveButton(action, null).create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            try { save.accept(form); dialog.dismiss(); }
            catch (RuntimeException e) { Toast.makeText(a, e.getMessage(), Toast.LENGTH_LONG).show(); }
        }));
        dialog.show();
    }
    public void message(String title, String message) {
        new AlertDialog.Builder(a).setTitle(title).setMessage(message).setPositiveButton("Fechar", null).show();
    }
}
