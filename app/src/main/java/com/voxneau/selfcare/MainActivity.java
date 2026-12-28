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
import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * SelfCare — a deliberately tiny native Android app.
 *
 * One Activity, Material 3 components, no web view, no JavaScript.
 * Data lives on-device in SharedPreferences and is excluded from
 * Android cloud backup / device transfer (see res/xml rules).
 *
 * Features:
 *  - Dietary monitoring: log meals (calories + protein), daily goal + progress.
 *  - Workouts: log sessions (minutes + kcal burned), daily totals.
 *  - History: view and delete entries from previous days, with undo.
 */
public class MainActivity extends AppCompatActivity {

    /** meal: primary = calories, secondary = protein (g).
     *  workout: primary = minutes, secondary = kcal burned (estimate). */
    private static class Entry {
        final String name;
        final int primary;
        final int secondary;
        final String date; // yyyy-MM-dd

        Entry(String name, int primary, int secondary, String date) {
            this.name = name;
            this.primary = primary;
            this.secondary = secondary;
            this.date = date;
        }
    }

    private static class Preset {
        final String name;
        final int primary;
        final int secondary;

        Preset(String name, int primary, int secondary) {
            this.name = name;
            this.primary = primary;
            this.secondary = secondary;
        }
    }

    // Nutrition / energy values are rough estimates for the stated serving.
    private static final Preset[] MEAL_PRESETS = {
            new Preset("Boiled egg (1 large)", 70, 6),
            new Preset("Banana (1 medium)", 105, 1),
            new Preset("Chicken breast 100g", 165, 31),
            new Preset("Cooked rice 1 cup", 205, 4),
            new Preset("Greek yogurt 170g", 100, 17),
    };

    private static final Preset[] WORKOUT_PRESETS = {
            new Preset("Walk", 30, 120),
            new Preset("Run", 20, 240),
            new Preset("Push-ups", 10, 70),
            new Preset("Yoga", 30, 90),
            new Preset("Cycling", 30, 260),
    };

    // Technical input bounds (not health advice): reject absurd values
    // instead of silently storing zero or wrapping totals.
    private static final int MAX_CALORIES = 20000;
    private static final int MAX_PROTEIN_G = 2000;
    private static final int MAX_MINUTES = 1440;
    private static final int MAX_GOAL = 20000;
    private static final int MAX_NAME_LENGTH = 80;

    private SharedPreferences prefs;
    private final List<Entry> meals = new ArrayList<>();
    private final List<Entry> workouts = new ArrayList<>();
    // Rows we could not parse are preserved verbatim instead of being
    // silently discarded on the next save.
    private final List<String> preservedMealRows = new ArrayList<>();
    private final List<String> preservedWorkoutRows = new ArrayList<>();
    private boolean showingDiet = true;
    private boolean showAllDays = false;
    private int calorieGoal = 2000;

    private TextView subtitle;
    private LinearLayout summaryBox;
    private LinearLayout contentBox;
    private MaterialButton addButton;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences("selfcare", MODE_PRIVATE);
        calorieGoal = prefs.getInt("calorie_goal", 2000);
        if (calorieGoal <= 0 || calorieGoal > MAX_GOAL) calorieGoal = 2000;
        loadInto(meals, preservedMealRows, prefs.getString("meals", ""));
        loadInto(workouts, preservedWorkoutRows, prefs.getString("workouts", ""));
        if (savedInstanceState != null) {
            showingDiet = savedInstanceState.getBoolean("showing_diet", true);
            showAllDays = savedInstanceState.getBoolean("show_all_days", false);
        }
        setContentView(buildUi());
        render();
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Re-render so the date/totals are correct after midnight or a
        // timezone change while the app was in the background.
        if (contentBox != null) render();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putBoolean("showing_diet", showingDiet);
        outState.putBoolean("show_all_days", showAllDays);
    }

    // ------------------------------------------------------------------ UI

    private View buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setFitsSystemWindows(true);
        root.setPadding(dp(20), dp(16), dp(20), dp(16));

        // Everything except the Add button scrolls, so small screens,
        // landscape and large fonts keep every control reachable.
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(page);
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        page.addView(text("SelfCare", 30, true));

        subtitle = text("", 14, false);
        subtitle.setTextColor(mutedColor());
        LinearLayout.LayoutParams subLp = wrap();
        subLp.bottomMargin = dp(16);
        page.addView(subtitle, subLp);

        MaterialCardView summaryCard = card();
        summaryBox = new LinearLayout(this);
        summaryBox.setOrientation(LinearLayout.VERTICAL);
        summaryBox.setPadding(dp(16), dp(16), dp(16), dp(8));
        summaryCard.addView(summaryBox);
        LinearLayout.LayoutParams cardLp = matchWrap();
        cardLp.bottomMargin = dp(16);
        page.addView(summaryCard, cardLp);

        MaterialButtonToggleGroup toggle = new MaterialButtonToggleGroup(this);
        toggle.setSingleSelection(true);
        toggle.setSelectionRequired(true);
        int dietId = View.generateViewId();
        int workoutId = View.generateViewId();
        toggle.addView(toggleButton("Diet", dietId), weighted());
        toggle.addView(toggleButton("Workouts", workoutId), weighted());
        toggle.check(showingDiet ? dietId : workoutId);
        toggle.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
            if (isChecked) {
                showingDiet = checkedId == dietId;
                render();
            }
        });
        LinearLayout.LayoutParams toggleLp = matchWrap();
        toggleLp.bottomMargin = dp(12);
        page.addView(toggle, toggleLp);

        contentBox = new LinearLayout(this);
        contentBox.setOrientation(LinearLayout.VERTICAL);
        page.addView(contentBox);

        addButton = new MaterialButton(this);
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

    private MaterialButton textButton() {
        // Material 3 maps AppCompat's borderlessButtonStyle to its text
        // button widget; there is no materialButtonTextStyle attribute.
        return new MaterialButton(this, null,
                androidx.appcompat.R.attr.borderlessButtonStyle);
    }

    private void render() {
        LocalDate today = LocalDate.now();
        String todayKey = today.toString(); // ISO yyyy-MM-dd
        subtitle.setText(today.format(
                DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.getDefault()))
                + "  ·  diet & workouts, kept on your phone");

        long eaten = 0, protein = 0, minutes = 0, burned = 0;
        for (Entry e : meals) if (e.date.equals(todayKey)) { eaten += e.primary; protein += e.secondary; }
        for (Entry e : workouts) if (e.date.equals(todayKey)) { minutes += e.primary; burned += e.secondary; }

        summaryBox.removeAllViews();
        summaryBox.addView(statRow(
                statBox(eaten + " kcal", "Eaten"),
                statBox(protein + " g", "Protein")));
        summaryBox.addView(statRow(
                statBox(minutes + " min", "Workout"),
                statBox((eaten - burned) + " kcal", "Net (eaten − burned)")));

        double percent = 100.0 * eaten / calorieGoal;
        LinearProgressIndicator progress = new LinearProgressIndicator(this);
        progress.setMax(100);
        progress.setProgressCompat((int) Math.min(100.0, Math.floor(percent)), true);
        LinearLayout.LayoutParams progLp = matchWrap();
        progLp.topMargin = dp(12);
        summaryBox.addView(progress, progLp);

        MaterialButton goalBtn = textButton();
        goalBtn.setText("Daily goal: " + calorieGoal + " kcal  ·  "
                + Math.round(percent) + "%  ·  Change");
        goalBtn.setOnClickListener(v -> showGoalDialog());
        summaryBox.addView(goalBtn);

        addButton.setText(showingDiet ? "Add meal" : "Add workout");
        renderList(todayKey);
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
        box.setContentDescription(label + ": " + value);
        box.addView(text(value, 20, true));
        TextView l = text(label, 12, false);
        l.setTextColor(mutedColor());
        box.addView(l);
        return box;
    }

    private void renderList(String todayKey) {
        contentBox.removeAllViews();

        TextView quick = text("Quick add (estimates)", 14, true);
        LinearLayout.LayoutParams quickLp = wrap();
        quickLp.bottomMargin = dp(8);
        contentBox.addView(quick, quickLp);

        HorizontalScrollView chipScroll = new HorizontalScrollView(this);
        chipScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout chipRow = new LinearLayout(this);
        chipRow.setOrientation(LinearLayout.HORIZONTAL);
        Preset[] presets = showingDiet ? MEAL_PRESETS : WORKOUT_PRESETS;
        for (Preset p : presets) {
            Chip chip = new Chip(this);
            chip.setText(showingDiet
                    ? p.name + " · ~" + p.primary + " kcal · " + p.secondary + "g protein"
                    : p.name + " · " + p.primary + " min · ~" + p.secondary + " kcal");
            chip.setCheckable(false);
            chip.setOnClickListener(v -> {
                addEntry(new Entry(p.name, p.primary, p.secondary, LocalDate.now().toString()));
                Toast.makeText(this, "Added " + p.name, Toast.LENGTH_SHORT).show();
            });
            LinearLayout.LayoutParams chipLp = wrap();
            chipLp.setMarginEnd(dp(8));
            chipRow.addView(chip, chipLp);
        }
        chipScroll.addView(chipRow);
        LinearLayout.LayoutParams chipScrollLp = matchWrap();
        chipScrollLp.bottomMargin = dp(16);
        contentBox.addView(chipScroll, chipScrollLp);

        LinearLayout headingRow = new LinearLayout(this);
        headingRow.setOrientation(LinearLayout.HORIZONTAL);
        headingRow.setGravity(Gravity.CENTER_VERTICAL);
        String headingText = (showingDiet ? "Meals" : "Workouts")
                + (showAllDays ? " · all days" : " · today");
        headingRow.addView(text(headingText, 16, true), weighted());
        MaterialButton historyBtn = textButton();
        historyBtn.setText(showAllDays ? "Show today" : "Show all days");
        historyBtn.setOnClickListener(v -> {
            showAllDays = !showAllDays;
            render();
        });
        headingRow.addView(historyBtn);
        LinearLayout.LayoutParams headingLp = matchWrap();
        headingLp.bottomMargin = dp(8);
        contentBox.addView(headingRow, headingLp);

        List<Entry> list = showingDiet ? meals : workouts;
        boolean any = false;
        for (int i = list.size() - 1; i >= 0; i--) {
            Entry e = list.get(i);
            if (!showAllDays && !e.date.equals(todayKey)) continue;
            any = true;
            contentBox.addView(entryRow(e, i, todayKey));
        }
        if (!any) {
            TextView empty = text(showingDiet
                    ? "Nothing logged yet. Add your first meal below."
                    : "No workout logged yet. You've got this.", 14, false);
            empty.setTextColor(mutedColor());
            contentBox.addView(empty);
        }
    }

    private View entryRow(Entry e, int index, String todayKey) {
        MaterialCardView card = card();
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(12), dp(8), dp(12));

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.addView(text(e.name, 16, true));
        String detail = showingDiet
                ? e.primary + " kcal · " + e.secondary + " g protein"
                : e.primary + " min · ~" + e.secondary + " kcal burned";
        if (!e.date.equals(todayKey)) detail += "  ·  " + e.date;
        TextView detailView = text(detail, 13, false);
        detailView.setTextColor(mutedColor());
        texts.addView(detailView);
        row.addView(texts, weighted());

        MaterialButton delete = textButton();
        delete.setText("Delete");
        delete.setContentDescription("Delete " + e.name + ", " + detail);
        delete.setOnClickListener(v -> {
            List<Entry> list = showingDiet ? meals : workouts;
            list.remove(index);
            saveChanged();
            render();
            Snackbar.make(addButton, "Deleted " + e.name, Snackbar.LENGTH_LONG)
                    .setAction("Undo", undo -> {
                        list.add(Math.min(index, list.size()), e);
                        saveChanged();
                        render();
                    })
                    .show();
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
        boolean diet = showingDiet;
        LinearLayout form = dialogForm();
        TextInputLayout nameField = field(diet ? "Meal name" : "Workout name", false);
        TextInputLayout primaryField = field(diet ? "Calories (kcal)" : "Duration (minutes)", true);
        TextInputLayout secondaryField = field(
                diet ? "Protein (g, optional)" : "Calories burned (kcal, optional)", true);
        form.addView(nameField);
        form.addView(primaryField);
        form.addView(secondaryField);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(diet ? "Add meal" : "Add workout")
                .setView(scrollable(form))
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Add", null)
                .create();
        dialog.setOnShowListener(ignored ->
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                    String name = valueOf(nameField).trim();
                    if (name.isEmpty()) name = diet ? "Meal" : "Workout";
                    if (name.length() > MAX_NAME_LENGTH) {
                        setError(nameField, "Keep the name under " + MAX_NAME_LENGTH + " characters");
                        return;
                    }
                    Integer primary = parseBounded(primaryField, 1,
                            diet ? MAX_CALORIES : MAX_MINUTES,
                            diet ? "Enter calories between 1 and " + MAX_CALORIES
                                    : "Enter minutes between 1 and " + MAX_MINUTES);
                    if (primary == null) return;
                    Integer secondary = parseOptionalBounded(secondaryField,
                            diet ? MAX_PROTEIN_G : MAX_CALORIES,
                            "Enter a whole number up to "
                                    + (diet ? MAX_PROTEIN_G : MAX_CALORIES) + ", or leave blank");
                    if (secondary == null) return;
                    // Capture the entry type from when the form opened.
                    Entry entry = new Entry(name, primary, secondary, LocalDate.now().toString());
                    (diet ? meals : workouts).add(entry);
                    saveChanged(diet);
                    render();
                    dialog.dismiss();
                }));
        dialog.show();
    }

    private void showGoalDialog() {
        LinearLayout form = dialogForm();
        TextInputLayout goalField = field("Daily calorie goal (kcal)", true);
        if (goalField.getEditText() != null) {
            goalField.getEditText().setText(String.valueOf(calorieGoal));
        }
        form.addView(goalField);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Daily goal")
                .setView(scrollable(form))
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Save", null)
                .create();
        dialog.setOnShowListener(ignored ->
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                    Integer goal = parseBounded(goalField, 1, MAX_GOAL,
                            "Enter a whole number between 1 and " + MAX_GOAL);
                    if (goal == null) return;
                    calorieGoal = goal;
                    prefs.edit().putInt("calorie_goal", goal).apply();
                    render();
                    dialog.dismiss();
                }));
        dialog.show();
    }

    private LinearLayout dialogForm() {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(20), dp(8), dp(20), 0);
        return form;
    }

    private ScrollView scrollable(View content) {
        ScrollView scroll = new ScrollView(this);
        scroll.addView(content);
        return scroll;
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

    private void setError(TextInputLayout field, String message) {
        field.setError(message);
        if (field.getEditText() != null) field.getEditText().requestFocus();
    }

    /** Returns null (and shows an inline error, keeping the dialog open) on bad input. */
    private Integer parseBounded(TextInputLayout field, int min, int max, String message) {
        try {
            int value = Integer.parseInt(valueOf(field).trim());
            if (value < min || value > max) throw new NumberFormatException();
            field.setError(null);
            return value;
        } catch (NumberFormatException e) {
            setError(field, message);
            return null;
        }
    }

    private Integer parseOptionalBounded(TextInputLayout field, int max, String message) {
        if (valueOf(field).trim().isEmpty()) {
            field.setError(null);
            return 0;
        }
        return parseBounded(field, 0, max, message);
    }

    // ----------------------------------------------------------------- Data

    private void addEntry(Entry e) {
        (showingDiet ? meals : workouts).add(e);
        saveChanged();
        render();
    }

    private void saveChanged() {
        saveChanged(showingDiet);
    }

    private void saveChanged(boolean diet) {
        // Only rewrite the history that actually changed.
        if (diet) {
            prefs.edit().putString("meals", encode(meals, preservedMealRows)).apply();
        } else {
            prefs.edit().putString("workouts", encode(workouts, preservedWorkoutRows)).apply();
        }
    }

    private String encode(List<Entry> list, List<String> preservedRows) {
        StringBuilder sb = new StringBuilder();
        for (Entry e : list) {
            if (sb.length() > 0) sb.append('\n');
            sb.append(Uri.encode(e.name)).append('|')
                    .append(e.primary).append('|').append(e.secondary)
                    .append('|').append(e.date);
        }
        for (String row : preservedRows) {
            if (sb.length() > 0) sb.append('\n');
            sb.append(row);
        }
        return sb.toString();
    }

    private void loadInto(List<Entry> list, List<String> preservedRows, String raw) {
        if (raw == null || raw.isEmpty()) return;
        for (String line : raw.split("\n")) {
            if (line.isEmpty()) continue;
            String[] parts = line.split("\\|", -1);
            try {
                if (parts.length != 4) throw new IllegalArgumentException();
                int primary = Integer.parseInt(parts[1]);
                int secondary = Integer.parseInt(parts[2]);
                if (primary < 0 || secondary < 0) throw new IllegalArgumentException();
                LocalDate.parse(parts[3]); // strict ISO date check
                list.add(new Entry(Uri.decode(parts[0]), primary, secondary, parts[3]));
            } catch (IllegalArgumentException | DateTimeParseException e) {
                // Keep malformed rows untouched rather than discarding them.
                preservedRows.add(line);
            }
        }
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
