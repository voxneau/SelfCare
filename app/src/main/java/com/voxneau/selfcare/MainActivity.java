package com.voxneau.selfcare;

import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.chip.Chip;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * SelfCare — a deliberately tiny native Android app.
 *
 * One Activity, Material 3 components, no web view, no JavaScript.
 * Data lives on-device in SharedPreferences.
 *
 * Features:
 *  - Dietary monitoring: log meals (calories + protein), daily goal + progress.
 *  - Workouts: log sessions (minutes + kcal burned), daily totals.
 */
public class MainActivity extends AppCompatActivity {

    /** meal: a = calories, b = protein (g). workout: a = minutes, b = kcal burned. */
    private static class Entry {
        final String name;
        final int a;
        final int b;
        final String date; // yyyy-MM-dd

        Entry(String name, int a, int b, String date) {
            this.name = name;
            this.a = a;
            this.b = b;
            this.date = date;
        }
    }

    private static final Object[][] MEAL_PRESETS = {
            {"Boiled egg", 70, 6},
            {"Banana", 105, 1},
            {"Chicken breast 100g", 165, 31},
            {"Rice 1 cup", 205, 4},
            {"Greek yogurt", 100, 17},
    };

    private static final Object[][] WORKOUT_PRESETS = {
            {"Walk", 30, 120},
            {"Run", 20, 240},
            {"Push-ups", 10, 70},
            {"Yoga", 30, 90},
            {"Cycling", 30, 260},
    };

    private SharedPreferences prefs;
    private final List<Entry> meals = new ArrayList<>();
    private final List<Entry> workouts = new ArrayList<>();
    private boolean showingDiet = true;
    private int calorieGoal = 2000;

    private LinearLayout summaryBox;
    private LinearLayout contentBox;
    private MaterialButton addButton;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences("selfcare", MODE_PRIVATE);
        calorieGoal = prefs.getInt("calorie_goal", 2000);
        loadInto(meals, prefs.getString("meals", ""));
        loadInto(workouts, prefs.getString("workouts", ""));
        setContentView(buildUi());
        render();
    }

    // ------------------------------------------------------------------ UI

    private View buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setFitsSystemWindows(true);
        root.setPadding(dp(20), dp(16), dp(20), dp(16));

        TextView title = text("SelfCare", 30, true);
        root.addView(title);

        String today = new SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(new Date());
        TextView subtitle = text(today + "  ·  diet & workouts, kept on your phone", 14, false);
        subtitle.setTextColor(mutedColor());
        LinearLayout.LayoutParams subLp = wrap();
        subLp.bottomMargin = dp(16);
        root.addView(subtitle, subLp);

        MaterialCardView summaryCard = card();
        summaryBox = new LinearLayout(this);
        summaryBox.setOrientation(LinearLayout.VERTICAL);
        summaryBox.setPadding(dp(16), dp(16), dp(16), dp(8));
        summaryCard.addView(summaryBox);
        LinearLayout.LayoutParams cardLp = matchWrap();
        cardLp.bottomMargin = dp(16);
        root.addView(summaryCard, cardLp);

        MaterialButtonToggleGroup toggle = new MaterialButtonToggleGroup(this);
        toggle.setSingleSelection(true);
        toggle.setSelectionRequired(true);
        int dietId = View.generateViewId();
        int workoutId = View.generateViewId();
        MaterialButton dietBtn = toggleButton("Diet", dietId);
        MaterialButton workoutBtn = toggleButton("Workouts", workoutId);
        toggle.addView(dietBtn, weighted());
        toggle.addView(workoutBtn, weighted());
        toggle.check(dietId);
        toggle.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
            if (isChecked) {
                showingDiet = checkedId == dietId;
                render();
            }
        });
        LinearLayout.LayoutParams toggleLp = matchWrap();
        toggleLp.bottomMargin = dp(12);
        root.addView(toggle, toggleLp);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        contentBox = new LinearLayout(this);
        contentBox.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(contentBox);
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        addButton = new MaterialButton(this);
        addButton.setText("Add meal");
        addButton.setOnClickListener(v -> showAddDialog());
        LinearLayout.LayoutParams addLp = matchWrap();
        addLp.topMargin = dp(12);
        root.addView(addButton, addLp);

        return root;
    }

    private MaterialButton toggleButton(String label, int id) {
        MaterialButton b = new MaterialButton(this, null,
                com.google.android.material.R.attr.materialButtonOutlinedStyle);
        b.setId(id);
        b.setText(label);
        b.setCheckable(true);
        return b;
    }

    private void render() {
        int eaten = 0, protein = 0, minutes = 0, burned = 0;
        for (Entry e : meals) if (e.date.equals(todayKey())) { eaten += e.a; protein += e.b; }
        for (Entry e : workouts) if (e.date.equals(todayKey())) { minutes += e.a; burned += e.b; }

        summaryBox.removeAllViews();
        LinearLayout row1 = statRow(
                statBox(eaten + " kcal", "Eaten"),
                statBox(protein + " g", "Protein"));
        LinearLayout row2 = statRow(
                statBox(minutes + " min", "Workout"),
                statBox((eaten - burned) + " kcal", "Net"));
        summaryBox.addView(row1);
        summaryBox.addView(row2);

        LinearProgressIndicator progress = new LinearProgressIndicator(this);
        progress.setMax(100);
        int pct = calorieGoal > 0 ? Math.min(100, eaten * 100 / calorieGoal) : 0;
        progress.setProgressCompat(pct, true);
        LinearLayout.LayoutParams progLp = matchWrap();
        progLp.topMargin = dp(12);
        summaryBox.addView(progress, progLp);

        MaterialButton goalBtn = new MaterialButton(this, null,
                com.google.android.material.R.attr.materialButtonTextStyle);
        goalBtn.setText("Daily goal: " + calorieGoal + " kcal  ·  " + pct + "%  ·  Change");
        goalBtn.setOnClickListener(v -> showGoalDialog());
        summaryBox.addView(goalBtn);

        addButton.setText(showingDiet ? "Add meal" : "Add workout");
        renderList();
    }

    private LinearLayout statRow(View left, View right) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.addView(left, weighted());
        row.addView(right, weighted());
        return row;
    }

    private View statBox(String value, String label) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setPadding(0, dp(6), 0, dp(6));
        box.addView(text(value, 20, true));
        TextView l = text(label, 12, false);
        l.setTextColor(mutedColor());
        box.addView(l);
        return box;
    }

    private void renderList() {
        contentBox.removeAllViews();

        TextView quick = text("Quick add", 14, true);
        LinearLayout.LayoutParams quickLp = wrap();
        quickLp.bottomMargin = dp(8);
        contentBox.addView(quick, quickLp);

        HorizontalScrollView chipScroll = new HorizontalScrollView(this);
        chipScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout chipRow = new LinearLayout(this);
        chipRow.setOrientation(LinearLayout.HORIZONTAL);
        Object[][] presets = showingDiet ? MEAL_PRESETS : WORKOUT_PRESETS;
        for (Object[] p : presets) {
            Chip chip = new Chip(this);
            chip.setText(showingDiet
                    ? p[0] + " · " + p[1] + " kcal"
                    : p[0] + " · " + p[1] + " min");
            chip.setCheckable(false);
            chip.setOnClickListener(v -> {
                addEntry(new Entry((String) p[0], (Integer) p[1], (Integer) p[2], todayKey()));
                Toast.makeText(this, "Added " + p[0], Toast.LENGTH_SHORT).show();
            });
            LinearLayout.LayoutParams chipLp = wrap();
            chipLp.rightMargin = dp(8);
            chipRow.addView(chip, chipLp);
        }
        chipScroll.addView(chipRow);
        LinearLayout.LayoutParams chipScrollLp = matchWrap();
        chipScrollLp.bottomMargin = dp(16);
        contentBox.addView(chipScroll, chipScrollLp);

        TextView heading = text(showingDiet ? "Today's meals" : "Today's workouts", 16, true);
        LinearLayout.LayoutParams headingLp = wrap();
        headingLp.bottomMargin = dp(8);
        contentBox.addView(heading, headingLp);

        List<Entry> list = showingDiet ? meals : workouts;
        boolean any = false;
        for (int i = list.size() - 1; i >= 0; i--) {
            Entry e = list.get(i);
            if (!e.date.equals(todayKey())) continue;
            any = true;
            contentBox.addView(entryRow(e));
        }
        if (!any) {
            TextView empty = text(showingDiet
                    ? "Nothing logged yet today. Add your first meal below."
                    : "No workout logged yet today. You've got this.", 14, false);
            empty.setTextColor(mutedColor());
            contentBox.addView(empty);
        }
    }

    private View entryRow(Entry e) {
        MaterialCardView card = card();
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(12), dp(8), dp(12));

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.addView(text(e.name, 16, true));
        TextView detail = text(showingDiet
                ? e.a + " kcal · " + e.b + " g protein"
                : e.a + " min · " + e.b + " kcal burned", 13, false);
        detail.setTextColor(mutedColor());
        texts.addView(detail);
        row.addView(texts, weighted());

        MaterialButton delete = new MaterialButton(this, null,
                com.google.android.material.R.attr.materialButtonTextStyle);
        delete.setText("Delete");
        delete.setOnClickListener(v -> {
            (showingDiet ? meals : workouts).remove(e);
            save();
            render();
        });
        row.addView(delete);

        card.addView(row);
        LinearLayout.LayoutParams lp = matchWrap();
        lp.bottomMargin = dp(10);
        card.setLayoutParams(lp);
        return card;
    }

    // -------------------------------------------------------------- Dialogs

    private void showAddDialog() {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(20), dp(8), dp(20), 0);

        TextInputLayout nameField = field(showingDiet ? "Meal name" : "Workout name", false);
        TextInputLayout aField = field(showingDiet ? "Calories (kcal)" : "Duration (minutes)", true);
        TextInputLayout bField = field(showingDiet ? "Protein (g)" : "Calories burned (kcal)", true);
        form.addView(nameField);
        form.addView(aField);
        form.addView(bField);

        new AlertDialog.Builder(this)
                .setTitle(showingDiet ? "Add meal" : "Add workout")
                .setView(form)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Add", (dialog, which) -> {
                    String name = valueOf(nameField).trim();
                    if (name.isEmpty()) name = showingDiet ? "Meal" : "Workout";
                    int a = parseInt(valueOf(aField));
                    int b = parseInt(valueOf(bField));
                    if (a <= 0) {
                        Toast.makeText(this, showingDiet
                                ? "Enter the calories" : "Enter the duration",
                                Toast.LENGTH_SHORT).show();
                        return;
                    }
                    addEntry(new Entry(name, a, Math.max(0, b), todayKey()));
                })
                .show();
    }

    private void showGoalDialog() {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(20), dp(8), dp(20), 0);
        TextInputLayout goalField = field("Daily calorie goal (kcal)", true);
        if (goalField.getEditText() != null) {
            goalField.getEditText().setText(String.valueOf(calorieGoal));
        }
        form.addView(goalField);

        new AlertDialog.Builder(this)
                .setTitle("Daily goal")
                .setView(form)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Save", (dialog, which) -> {
                    int goal = parseInt(valueOf(goalField));
                    if (goal > 0) {
                        calorieGoal = goal;
                        prefs.edit().putInt("calorie_goal", goal).apply();
                        render();
                    }
                })
                .show();
    }

    private TextInputLayout field(String hint, boolean numeric) {
        TextInputLayout layout = new TextInputLayout(this);
        layout.setHint(hint);
        layout.setBoxBackgroundMode(TextInputLayout.BOX_BACKGROUND_OUTLINE);
        TextInputEditText input = new TextInputEditText(layout.getContext());
        if (numeric) input.setInputType(InputType.TYPE_CLASS_NUMBER);
        layout.addView(input);
        LinearLayout.LayoutParams lp = matchWrap();
        lp.bottomMargin = dp(12);
        layout.setLayoutParams(lp);
        return layout;
    }

    private String valueOf(TextInputLayout field) {
        return field.getEditText() == null || field.getEditText().getText() == null
                ? "" : field.getEditText().getText().toString();
    }

    private int parseInt(String s) {
        try {
            return Integer.parseInt(s.trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    // ----------------------------------------------------------------- Data

    private void addEntry(Entry e) {
        (showingDiet ? meals : workouts).add(e);
        save();
        render();
    }

    private void save() {
        prefs.edit()
                .putString("meals", encode(meals))
                .putString("workouts", encode(workouts))
                .apply();
    }

    private String encode(List<Entry> list) {
        StringBuilder sb = new StringBuilder();
        for (Entry e : list) {
            if (sb.length() > 0) sb.append('\n');
            sb.append(Uri.encode(e.name)).append('|')
                    .append(e.a).append('|').append(e.b).append('|').append(e.date);
        }
        return sb.toString();
    }

    private void loadInto(List<Entry> list, String raw) {
        if (raw == null || raw.isEmpty()) return;
        for (String line : raw.split("\n")) {
            String[] parts = line.split("\\|", -1);
            if (parts.length != 4) continue;
            list.add(new Entry(Uri.decode(parts[0]),
                    parseInt(parts[1]), parseInt(parts[2]), parts[3]));
        }
    }

    private String todayKey() {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
    }

    // -------------------------------------------------------------- Helpers

    private MaterialCardView card() {
        MaterialCardView card = new MaterialCardView(this);
        card.setRadius(dp(16));
        card.setCardElevation(0);
        card.setStrokeWidth(dp(1));
        card.setStrokeColor(MaterialColors.getColor(this,
                com.google.android.material.R.attr.colorOutlineVariant, Color.LTGRAY));
        card.setCardBackgroundColor(MaterialColors.getColor(this,
                com.google.android.material.R.attr.colorSurfaceContainerLow, Color.WHITE));
        return card;
    }

    private TextView text(String s, int sp, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private int mutedColor() {
        return MaterialColors.getColor(this,
                com.google.android.material.R.attr.colorOnSurfaceVariant, Color.GRAY);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private LinearLayout.LayoutParams wrap() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private LinearLayout.LayoutParams weighted() {
        return new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
    }
}
