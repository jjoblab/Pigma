package jo.pigma.sample.ui.settings;

import android.app.Activity;
import android.os.Bundle;
import android.widget.ArrayAdapter;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import jo.pigma.editor.EditorThemes;
import jo.pigma.editor.EditorView;
import jo.pigma.sample.App;
import jo.pigma.sample.data.Prefs;
import jo.pigma.sample.di.DemoGraph;

/**
 * L'ÉCRAN DES RÉGLAGES (phase 5 de la refonte — le plan §4.8) : le
 * THÈME (les palettes de l'éditeur — claire, sombre, solaire, forêt,
 * océan, café), la TAILLE DE POLICE, l'ENREGISTREMENT AUTOMATIQUE à
 * l'arrêt, la FEUILLE DES MESURES au démarrage, l'ASSISTANT IA
 * (l'accord et la clé — jamais un fournisseur sans accord).
 *
 * <p>Le plan prévoyait AndroidX Preference : la règle des
 * dépendances minimales (§3, « dépendances nouvelles minimales ») et
 * la vue en code de la démo y tranchent autrement — l'écran se
 * construit en vues simples, la porte Preference demeure si
 * l'écran grandit (la note de phase le documente).</p>
 */
public final class SettingsActivity extends Activity {

    private Prefs prefs;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        DemoGraph graph = ((App) getApplication()).graph();
        prefs = graph.prefs();

        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        int padding = (int) (16 * getResources().getDisplayMetrics().density);
        column.setPadding(padding, padding, padding, padding);

        // LE THÈME : les palettes de l'éditeur
        column.addView(label("Thème de l'éditeur"));
        String[] palettes = {"Clair", "Sombre", "Solaire", "Forêt",
                "Océan", "Café"};
        Spinner theme = new Spinner(this);
        theme.setAdapter(new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item, palettes));
        theme.setSelection(Math.min(prefs.themeIndex(), palettes.length - 1));
        theme.setOnItemSelectedListener(
                new android.widget.AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(android.widget.AdapterView<?> parent,
                    android.view.View view, int position, long id) {
                prefs.setThemeIndex(position);
            }

            @Override
            public void onNothingSelected(android.widget.AdapterView<?> parent) {
            }
        });
        column.addView(theme);

        // LA TAILLE DE POLICE : le corps du code
        column.addView(label("Taille de police (sp)"));
        SeekBar textSize = new SeekBar(this);
        textSize.setMax(18);
        textSize.setProgress((int) prefs.textSizeSp() - 10);
        textSize.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress,
                    boolean fromUser) {
                prefs.setTextSizeSp(progress + 10);
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });
        column.addView(textSize);

        // L'ENREGISTREMENT AUTOMATIQUE à l'arrêt
        Switch autosave = new Switch(this);
        autosave.setText("Enregistrement automatique à l'arrêt");
        autosave.setChecked(prefs.autosave());
        autosave.setOnCheckedChangeListener((button, checked) ->
                prefs.setAutosave(checked));
        column.addView(autosave);

        // LA FEUILLE DES MESURES au démarrage
        Switch sheet = new Switch(this);
        sheet.setText("Feuille des mesures au démarrage");
        sheet.setChecked(prefs.sheetAtStartup());
        sheet.setOnCheckedChangeListener((button, checked) ->
                prefs.setSheetAtStartup(checked));
        column.addView(sheet);

        // L'ASSISTANT IA : l'accord et la clé
        Switch ai = new Switch(this);
        ai.setText("Assistant IA (jamais un fournisseur sans accord)");
        ai.setChecked(prefs.aiEnabled());
        ai.setOnCheckedChangeListener((button, checked) -> {
            prefs.setAiEnabled(checked);
            if (checked && prefs.aiKey().isEmpty()) {
                Toast.makeText(this,
                        "posez la clé du fournisseur — sans elle, "
                                + "seule la démonstration du faux moteur vit",
                        Toast.LENGTH_LONG).show();
            }
        });
        column.addView(ai);
        column.addView(label("Clé du fournisseur (jamais journalisée)"));
        EditText aiKey = new EditText(this);
        aiKey.setText(prefs.aiKey());
        aiKey.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        aiKey.setOnFocusChangeListener((view, focused) -> {
            if (!focused) {
                prefs.setAiKey(aiKey.getText().toString());
            }
        });
        column.addView(aiKey);

        android.widget.ScrollView scroller = new android.widget.ScrollView(this);
        scroller.addView(column);
        setContentView(scroller);
    }

    private TextView label(String text) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setPadding(0, (int) (12
                * getResources().getDisplayMetrics().density), 0, 0);
        return view;
    }
}
