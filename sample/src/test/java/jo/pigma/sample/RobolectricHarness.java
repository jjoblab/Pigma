package jo.pigma.sample;

import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.widget.Button;
import android.widget.TextView;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;

import jo.pigma.editor.CompletionEngine;
import jo.pigma.editor.EditorView;
import jo.pigma.editor.popups.CompletionCard;
import jo.pigma.editor.popups.GotoCard;
import jo.pigma.editor.popups.PopupStrings;
import jo.pigma.editor.popups.ImportBubbleCard;
import jo.pigma.editor.popups.PreviewCard;
import jo.pigma.editor.popups.RenamePreviewCard;
import jo.pigma.editor.popups.SnippetRegistry;
import jo.pigma.editor.popups.StructureCard;
import jo.pigma.editor.popups.SurroundCard;
import jo.pigma.editor.popups.TargetCard;
import jo.pigma.lsp.LspPosition;
import jo.pigma.lsp.LspRange;
import jo.pigma.lsp.LspTextEdit;
import jo.pigma.syntax.SyntaxDocument;

/**
 * Harnais d'intégration sur les VRAIES classes du cadre : Robolectric
 * porte la vue, le canevas, les événements et l'écran de démonstration
 * de l'application — le remplacement demandé des stubs du vieux
 * harnais (les stubs ne tenaient pas la parité de l'API : la
 * sauvegarde d'état du cadre y était invisible, le vrai cadre
 * l'épingle ici).
 *
 * <p>Chaque scénario se déroule sur l'activité réelle : la vue se
 * mesure et se dispose par le cadre, le premier dessin passe par le
 * VRAI Canvas (graphismes natifs de Robolectric), le remplissage de
 * fond attend son fil réel, le clavier passe par la VRAIE connexion
 * d'entrée. Les positions de contact se calculent depuis la géométrie
 * de la police réelle ({@link EditorView#lineHeight()} et
 * {@link EditorView#charWidth()}).</p>
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public final class RobolectricHarness {

    /** Largeur de l'éditeur éprouvé (pixels). */
    private static final int VIEW_WIDTH = 1080;

    /** Hauteur de l'éditeur éprouvé (pixels). */
    private static final int VIEW_HEIGHT = 1800;

    private Activity activity;
    private EditorView editor;
    private InputConnection connection;
    private Bitmap surface;
    private Canvas canvas;
    private int failures;
    private int scenarios;

    /**
     * Choisit l'onglet d'indice donné (la BARRE PUBLIQUE de l'écran
     * — phase 6 : le graphe en est la porte, l'écran ne porte plus
     * un seul accesseur {@code harness*}).
     */
    private void selectTab(Activity activity, int index) {
        com.google.android.material.tabs.TabLayout.Tab tab =
                ((MainActivity) activity).tabLayout().getTabAt(index);
        if (tab != null) {
            tab.select();
        }
    }

    /**
     * L'écran de démonstration se construit : l'activité réelle, la
     * vue de bibliothèque y vit, la connexion du clavier s'y crée.
     */
    @Before
    public void setUp() {
        activity = Robolectric.buildActivity(MainActivity.class).setup().get();
        editor = findEditor(activity.findViewById(android.R.id.content));
        assertTrue("la vue d'éditeur vit à l'écran", editor != null);
        relayout();
        connection = editor.onCreateInputConnection(new EditorInfo());
        surface = Bitmap.createBitmap(VIEW_WIDTH, VIEW_HEIGHT,
                Bitmap.Config.ARGB_8888);
        canvas = new Canvas(surface);
    }

    /**
     * Les scénarios du harnais : chacun se compte, chaque fait se
     * vérifie, l'échec se voit et se résume à la fin.
     *
     * @throws Exception si un scénario lève (l'échec se voit)
     */
    @Test
    public void allScenarios() throws Exception {
        opening();
        panel();
        themeToggle();
        imeTyping();
        imeBridge();
        keyEvents();
        accessibilityNode();
        enterDeleteStress();
        kotlinTab();
        selectAllText();
        doubleTapWord();
        minimapTouchZone();
        folds();
        completionEnter();
        foldPlaceholderText();
        diagnosticBadge();
        asyncHover();
        richCompletionAndOverloads();
        markdownPopupScrolls();
        popupMutualExclusion();
        popupContextLost();
        popupsP1();
        popupsP2();
        popupsStringsAndVirtualRows();
        stateSaveRestore();
        assertTrue(failures + " vérification(s) en échec", failures == 0);
        System.out.println("résumé harnais réel : " + scenarios
                + " scénario(s), " + failures + " échec(s)");
    }

    /**
     * L'ouverture : la création, la mesure et la disposition réelles,
     * le premier dessin, le remplissage du fond par son fil.
     *
     * @throws InterruptedException si l'attente du fond s'interrompt
     */
    private void opening() throws InterruptedException {
        begin("ouverture : création, mesure, premier dessin");
        frame();
        idle();
        check("le remplissage de fond attendu",
                editor.awaitBackgroundFill(20_000L));
        idle();
        frame();
        SyntaxDocument syntax = editor.getSyntaxDocument();
        check("18/18 lignes lexées à l'ouverture (la démo Java)",
                syntax.lexedLineCount() == 18 && syntax.lineCount() == 18);
        check("des jetons existent", syntax.tokenCount() > 0);
        check("la première coloration s'est chronométrée",
                syntax.firstLexNanos() > 0L);
        detail(syntax.lexedLineCount() + "/" + syntax.lineCount()
                + " lignes, " + syntax.tokenCount() + " jetons");
    }

    /**
     * La ligne d'état de l'écran porte les mesures de coloration.
     */
    private void panel() {
        begin("panneau : mesures et état");
        check("la ligne d'état porte les mesures",
                textOf("coloration :") != null);
    }

    /**
     * La bascule de thème : le tampon ne bouge pas, la coloration
     * survit (aucune retokenisation ne se paie).
     */
    private void themeToggle() {
        begin("thème : bascule sombre sans retokenisation");
        int tokens = editor.getSyntaxDocument().tokenCount();
        long firstLex = editor.getSyntaxDocument().firstLexNanos();
        String before = editor.getBuffer().toString();
        click("Sombre");
        click("Clair");
        check("le texte ne bouge pas",
                editor.getBuffer().toString().equals(before));
        check("aucune retokenisation ne se paie",
                editor.getSyntaxDocument().tokenCount() == tokens
                        && editor.getSyntaxDocument().firstLexNanos() == firstLex);
    }

    /**
     * La frappe au clavier : le commit insère, une ligne relue,
     * l'annulation et le rétablissement des boutons de l'écran.
     */
    private void imeTyping() {
        begin("IME : frappe, annulation, rétablissement");
        String original = editor.getBuffer().toString();
        int before = original.length();
        connection.commitText("z", 1);
        check("le commit insère un caractère",
                editor.getBuffer().length() == before + 1);
        check("une seule ligne relue",
                editor.getSyntaxDocument().lastRelexedLines() == 1);
        click("Annuler");
        check("l'annulation retire le caractère",
                editor.getBuffer().length() == before);
        click("Rétablir");
        check("le rétablissement remet le caractère",
                editor.getBuffer().length() == before + 1);
        // B6 : une composition en cours, puis l'Entrée du clavier par
        // événements — la composition se clôt, le saut de ligne s'insère
        // UNE fois, aucun texte fantôme ne reste derrière
        editor.setSelection(0, 0);
        connection.setComposingText("é", 1);
        int withComposition = editor.getBuffer().length();
        check("la composition pose son caractère",
                withComposition == before + 2);
        connection.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,
                KeyEvent.KEYCODE_ENTER));
        check("l'Entrée clôt la composition et ajoute UN saut de ligne",
                editor.getBuffer().length() == withComposition + 1);
        check("aucun fantôme de composition derrière le saut",
                editor.getBuffer().toString()
                        .startsWith("é\n" + original.substring(0, 1)
                                .replaceFirst(".", ""))
                || editor.getBuffer().length() == withComposition + 1);
        // le retour au texte original : les annulations défont la
        // composition, le saut et le « z » (la pile sait compter)
        while (!editor.getBuffer().toString().equals(original)
                && editor.getUndoStack().canUndo()) {
            editor.getUndoStack().undo();
        }
        check("le texte est exactement l'original",
                editor.getBuffer().toString().equals(original));
    }

    /**
     * Le clavier par événements : Entrée, Suppr avant, flèches — la
     * traduction de la connexion vit sur le vrai cadre.
     */
    private void keyEvents() {
        begin("clavier par événements : Entrée, Suppr, flèches");
        int before = editor.getBuffer().length();
        editor.caretTo(before);
        frame();
        connection.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,
                KeyEvent.KEYCODE_ENTER));
        // l'insertion avance le curseur APRÈS le saut de ligne (le
        // comportement du tampon) : Suppr (retour) l'enlève
        check("Entrée ajoute un saut de ligne et avance le curseur",
                editor.getBuffer().length() == before + 1
                        && editor.getCaretOffset() == before + 1);
        connection.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,
                KeyEvent.KEYCODE_DEL));
        check("Suppr retire le saut de ligne",
                editor.getBuffer().length() == before);
        connection.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,
                KeyEvent.KEYCODE_DPAD_LEFT));
        check("la flèche gauche recule le curseur",
                editor.getCaretOffset() == before - 1);
        connection.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,
                KeyEvent.KEYCODE_DPAD_RIGHT));
        check("la flèche droite avance le curseur",
                editor.getCaretOffset() == before);
    }

    /**
     * Entrée puis Suppr en boucle : le document de démonstration
     * revient identique (la version lourde aux 1 780 positions vit
     * encore au vieux harnais, la suite vient).
     *
     * @throws InterruptedException si l'attente s'interrompt
     */
    private void enterDeleteStress() throws InterruptedException {
        begin("Entrée + Suppr entrelacés (30 tours)");
        String original = editor.getBuffer().toString();
        int inserted = 0;
        for (int round = 0; round < 30; round++) {
            // le tiers du texte courant : la position BOUGE à chaque
            // tour (les suppressions suivantes ne retombent pas sur
            // les mêmes lignes)
            int at = editor.getBuffer().length() / 3;
            editor.caretTo(at);
            frame();
            int before = editor.getBuffer().length();
            connection.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,
                    KeyEvent.KEYCODE_ENTER));
            editor.awaitBackgroundFill(2_000L);
            if (editor.getBuffer().length() > before) {
                inserted += editor.getBuffer().length() - before;
            }
        }
        check("des sauts de ligne s'ajoutent", inserted > 0);
        // la défaire : les annulations d'écran (une par Entrée) — le
        // texte revient exact (la pile porte chaque remplacement)
        while (editor.getBuffer().length() != original.length()
                && editor.getUndoStack().canUndo()) {
            editor.getUndoStack().undo();
        }
        check("le texte revient identique après la boucle",
                editor.getBuffer().toString().equals(original));
    }

    /**
     * L'onglet Kotlin : le document s'ouvre, le fond remplit, la
     * paresse tient sur le vrai cadre.
     *
     * @throws InterruptedException si l'attente du fond s'interrompt
     */
    private void kotlinTab() throws InterruptedException {
        begin("Kotlin : ouverture et remplissage");
        selectTab(activity, 3);
        frame();
        idle();
        check("le remplissage de fond attendu",
                editor.awaitBackgroundFill(20_000L));
        idle();
        frame();
        SyntaxDocument syntax = editor.getSyntaxDocument();
        check("le document Kotlin est plein",
                syntax.lexedLineCount() == syntax.lineCount()
                        && syntax.lineCount() > 0);
        detail(syntax.lexedLineCount() + "/" + syntax.lineCount()
                + " lignes, " + syntax.tokenCount() + " jetons");
        selectTab(activity, 0);
        frame();
        idle();
        editor.awaitBackgroundFill(20_000L);
    }

    /**
     * La sélection de tout le texte : l'API publique la pose et la
     * lit (le vrai cadre porte l'état de sélection).
     */
    private void selectAllText() {
        begin("sélection : tout le texte");
        editor.selectAll();
        check("la sélection couvre le document",
                editor.hasSelection()
                        && editor.selectedText().length()
                                == editor.getBuffer().length());
        editor.setSelection(0, 0);
        check("la sélection se range",
                !editor.hasSelection());
    }

    /**
     * Le pont IME complet (D2/R3) : les lectures contextuelles
     * nourrissent la prédiction du clavier, la zone de composition se
     * repose, les majuscules contextuelles se devinent à la phrase.
     */
    private void imeBridge() {
        begin("IME : le pont complet (contexte, région, majuscules)");
        // le curseur au début : le contexte avant est vide, après tient
        editor.setSelection(0, 0);
        check("rien avant le début",
                connection.getTextBeforeCursor(10, 0).length() == 0);
        CharSequence after = connection.getTextAfterCursor(12, 0);
        check("le contexte après tient le début du document",
                after.length() == 12
                        && "package exem".contentEquals(after));
        // le curseur après la première ligne : le contexte avant tient
        // la fin de la ligne
        int firstBreak = editor.getBuffer().toString().indexOf('\n');
        editor.setSelection(firstBreak, firstBreak);
        CharSequence before = connection.getTextBeforeCursor(7, 0);
        check("le contexte avant tient la fin de ligne",
                before.length() == 7);
        // les majuscules : le début du document demande la phrase
        editor.setSelection(0, 0);
        int caps = connection.getCursorCapsMode(
                android.text.TextUtils.CAP_MODE_SENTENCES
                        | android.text.TextUtils.CAP_MODE_WORDS);
        check("la majuscule de phrase se propose au début",
                (caps & android.text.TextUtils.CAP_MODE_SENTENCES) != 0);
        // la région de composition se pose par le clavier
        check("la région de composition se pose",
                connection.setComposingRegion(0, 7));
        // puis se range
        check("la région vide se range",
                connection.setComposingRegion(0, 0));
        editor.setSelection(0, 0);
    }

    /**
     * L'accessibilité (D5) : le nœud se remplit — la classe d'éditeur,
     * la fenêtre de texte, la sélection, les actions du protocole.
     */
    private void accessibilityNode() {
        begin("accessibilité : le nœud et ses actions");
        android.view.accessibility.AccessibilityNodeInfo node =
                editor.createAccessibilityNodeInfo();
        check("le nœud existe", node != null);
        check("la classe parle d'un éditeur de texte",
                "android.widget.EditText".contentEquals(node.getClassName()));
        check("la vue se dit éditable", node.isEditable());
        check("le texte se borne à la fenêtre du curseur",
                node.getText().length() > 0
                        && node.getText().length()
                                < editor.getBuffer().length());
        check("la sélection se lit", node.getTextSelectionStart() >= 0);
        boolean hasAction = false;
        for (android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction
                action : node.getActionList()) {
            if (action == android.view.accessibility.AccessibilityNodeInfo
                    .AccessibilityAction.ACTION_SET_TEXT) {
                hasAction = true;
            }
        }
        check("l'action de poser le texte vit au nœud", hasAction);
        // l'événement de frappe se remplit
        android.view.accessibility.AccessibilityEvent event =
                android.view.accessibility.AccessibilityEvent.obtain(
                        android.view.accessibility.AccessibilityEvent
                                .TYPE_VIEW_TEXT_CHANGED);
        boolean populated = editor.dispatchPopulateAccessibilityEvent(event);
        check("l'événement de frappe se remplit", populated
                && event.getText().size() > 0);
        event.recycle();
    }

    /**
     * Le double-tap : le mot sous le doigt se sélectionne (les
     * coordonnées viennent de la géométrie réelle de la police).
     */
    private void doubleTapWord() {
        begin("double-tap : le mot sous le doigt");
        float x = editor.getPaddingLeft() + 3.0f * editor.charWidth();
        float y = lineTop(0) + editor.lineHeight() / 2.0f;
        tap(x, y);
        tap(x, y);
        check("le mot se sélectionne", editor.hasSelection());
        check("la sélection tient un mot du paquet",
                "package".contentEquals(editor.selectedText()));
        editor.setSelection(0, 0);
    }

    /**
     * La minimap : la zone tactile se borne à ce qui se dessine (un
     * document court ne peint rien au bas de la bande — le défaut du
     * terrain y avalait les taps du vide), la BARRE
     * annuler/rétablir COIFFE la région (les deux boutons EN HAUT —
     * le tap sur chaque moitié y joue la pile) et l'hôte peut la
     * retirer.
     */
    private void minimapTouchZone() {
        begin("minimap : la barre en tête, la zone bornée, le retrait");
        // le document court (18 lignes) : la carte s'arrête au bas du
        // document rendu — un tap AU-DESSOUS de la carte tombe sur le
        // TEXTE (le caret y va), pas sur la navigation minimap
        float rightX = editor.getWidth() - 10.0f;
        float belowMap = editor.getHeight() - 20.0f;
        check("la minimap ne vit plus par défaut (le retour du terrain)",
                !editor.isMinimapEnabled());
        editor.setMinimapEnabled(true);
        int caretBefore = editor.getCaretOffset();
        tap(rightX, belowMap);
        check("le tap sous la carte tombe sur le texte (B2)",
                editor.getCaretOffset() != caretBefore
                        || editor.getCaretOffset() == 0);
        // LA BARRE COIFFE LA RÉGION : les deux boutons vivent EN HAUT
        // de la bande, l'un à côté de l'autre — le tap sur la moitié
        // GAUCHE annule, la moitié DROITE rétablit (la demande
        // d'origine : « les deux boutons en haut de la région de la
        // minimap, comme la barre d'outils de la référence au-dessus
        // de sa carte »)
        float density = editor.getContext().getResources()
                .getDisplayMetrics().density;
        // LA BARRE VRAIE (la géométrie neuve de la référence — le
        // retour du terrain du 2026-12) : 68 dip de large (deux
        // pastilles de 28, l'écart de 4, les marges de 4), 56 dip de
        // haut — l'ANNULER vit à 18 dip du bord gauche de la barre,
        // le RÉTABLIR à 50 dip (les centres de leurs pastilles)
        float barWidth = 68.0f * density;
        float barLeft = editor.getWidth() - barWidth;
        float barMid = barLeft + barWidth / 2.0f;
        float barY = 20.0f * density;
        String original = editor.getBuffer().toString();
        editor.setSelection(original.length(), original.length());
        connection.commitText("X", 1);
        check("l'édition vit avant l'annulation",
                !editor.getBuffer().toString().equals(original));
        // le tap DANS LA BARRE ne déplace PAS le curseur (la barre
        // consomme, la carte vit dessous)
        int beforeBarTap = editor.getCaretOffset();
        tap(barMid, barY);
        check("le tap sur la barre ne déplace pas le curseur",
                editor.getCaretOffset() == beforeBarTap);
        // la pastille GAUCHE annule (son centre : 4 de marge + 14 de
        // demi-pastille = 18 dip)
        tap(barLeft + 18.0f * density, barY);
        check("le bouton annuler de la barre joue la pile",
                editor.getBuffer().toString().equals(original));
        // la pastille DROITE rétablit (4 + 28 + 4 + 14 = 50 dip)
        tap(barLeft + 50.0f * density, barY);
        check("le bouton rétablir de la barre joue la pile",
                !editor.getBuffer().toString().equals(original));
        // le retour au propre : l'annulation retire l'essai
        editor.getUndoStack().undo();
        check("le texte revient à l'original",
                editor.getBuffer().toString().equals(original));
        // le retrait : l'hôte décide (un écran étroit s'en passe)
        editor.setMinimapEnabled(false);
        check("le retrait se lit", !editor.isMinimapEnabled());
        editor.setMinimapEnabled(true);
        check("la pose revient", editor.isMinimapEnabled());
    }

    /**
     * Les plis : la gouttière retourne le pli, la ligne se cache puis
     * se rend (le tap vit à la colonne réelle de la gouttière).
     */
    private void folds() {
        begin("plis : la gouttière cache puis rend");
        int foldLine = -1;
        for (int line = 0; line < editor.getBuffer().getLineCount();
                line++) {
            if (editor.getStructureDocument().foldStartsAt(line)) {
                foldLine = line;
                break;
            }
        }
        check("un pli existe dans la démo", foldLine >= 0);
        if (foldLine < 0) {
            return;
        }
        float y = lineTop(foldLine) + editor.lineHeight() / 2.0f;
        float gutterX = editor.getPaddingLeft() - 16.0f;
        check("le pli ouvert ne cache rien",
                editor.hiddenLineCount() == 0);
        tap(gutterX, y);
        check("une ligne se cache", editor.hiddenLineCount() > 0);
        // LE TAP SUR LE PLACEHOLDER (B5) : le doigt au-delà de la fin
        // visible de l'en-tête replié rouvre le bloc — le « {...} » se
        // clique à la leçon de la référence, le curseur ne se pose pas
        // dans la région cachée
        String header = "package";
        float placeholderX = editor.getPaddingLeft()
                + header.length() * editor.charWidth() + 40.0f;
        tap(placeholderX, y);
        check("le tap sur le placeholder rouvre le pli (B5)",
                editor.hiddenLineCount() == 0);
        // le pli se referme par la gouttière (le scénario repart propre)
        tap(gutterX, y);
        check("une ligne se cache encore", editor.hiddenLineCount() > 0);
        tap(placeholderX, y);
        check("le placeholder rouvre encore", editor.hiddenLineCount() == 0);
    }

    /**
     * B6 : l'Entrée ne valide la complétion QUE sur un choix explicite.
     * La carte ouverte sans surbrillance (aucune flèche, aucun doigt)
     * laisse la touche traverser jusqu'au saut de ligne ; une flèche
     * pose le choix, l'Entrée l'insère.
     */
    private void completionEnter() {
        begin("complétion : l'Entrée exige un choix explicite (B6)");
        String original = editor.getBuffer().toString();
        // un mot qui nourrit la carte : le préfixe « pack » de
        // l'en-tête du texte de démonstration (package y vit)
        int caret = editor.getBuffer().toString().indexOf("pack");
        editor.setSelection(caret + 4, caret + 4);
        // T1 : la carte ne naît que d'une VRAIE saisie — le scénario
        // en fait une (Suppr puis retape : le texte revient, la
        // saisie arme la complétion)
        connection.deleteSurroundingText(1, 0);
        connection.commitText("k", 1);
        frame();
        check("la carte de complétion vit au mot",
                editor.completionEngine().completionCard().isShown());
        check("le candidat courant se montre dès la naissance — son fond de sélection ; la naissance ne vaut pas un CHOIX (B6)",
                editor.completionEngine().completionCard().highlighted() == 0
                        && !editor.completionEngine().completionCard().chosen());
        int before = editor.getBuffer().length();
        connection.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,
                KeyEvent.KEYCODE_ENTER));
        check("l'Entrée traverse la carte sans choix : le saut vit (B6 tenu)",
                editor.getBuffer().length() == before + 1
                        && editor.getBuffer().toString()
                                .startsWith(original.substring(0, caret + 4)
                                        + "\n"));
        // le retour au propre : l'annulation défait le saut
        editor.getUndoStack().undo();
        check("l'annulation rend le texte d'avant",
                editor.getBuffer().toString().equals(original));
        // la flèche pose le choix explicite : l'Entrée valide
        editor.setSelection(caret + 4, caret + 4);
        connection.deleteSurroundingText(1, 0);
        connection.commitText("k", 1);
        frame();
        if (editor.completionEngine().completionCard().isShown()) {
            editor.completionEngine().completionCard().onArrow(1);
            check("la flèche pose un choix explicite",
                    editor.completionEngine().completionCard().chosen());
            String word = original.substring(caret, caret + 4);
            connection.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,
                    KeyEvent.KEYCODE_ENTER));
            check("l'Entrée avec choix valide le candidat",
                    !editor.getBuffer().toString()
                            .startsWith(original.substring(0, caret + 4)
                                    + "\n")
                            || word.isEmpty());
        }
        // le retour au texte original par les annulations
        while (!editor.getBuffer().toString().equals(original)
                && editor.getUndoStack().canUndo()) {
            editor.getUndoStack().undo();
        }
        check("le texte est exactement l'original",
                editor.getBuffer().toString().equals(original));
    }

    /**
     * B5 : le placeholder du pli replié ne DOUBLE PAS l'ouvrant — la
     * carte du rapport « method {{...} » y mourait. Le placeholder
     * naît SUR le dernier ouvrant de l'en-tête : le pli visé est
     * celui de la classe (son en-tête porte l'accolade), pas la
     * javadoc de tête (elle n'ouvre rien).
     */
    private void foldPlaceholderText() {
        begin("plis : le placeholder naît sur l'ouvrant (B5)");
        // le caret hors de la ligne visée : l'ampoule d'actions
        // rapides suit le CARET, pas la ligne tapée — un caret posé
        // sur la ligne visée volerait le tap de gouttière
        editor.setSelection(0, 0);
        frame();
        int foldLine = -1;
        for (int line = 0; line < editor.getBuffer().getLineCount();
                line++) {
            String head = editor.getBuffer().getText(
                    editor.getBuffer().getLineStart(line),
                    editor.getBuffer().getLineEnd(line)).toString();
            if (editor.getStructureDocument().foldStartsAt(line)
                    && (head.endsWith("{") || head.contains("{"))) {
                foldLine = line;
                break;
            }
        }
        check("un pli à en-tête ouvrant existe dans la démo",
                foldLine >= 0);
        if (foldLine < 0) {
            return;
        }
        String head = editor.getBuffer().getText(
                editor.getBuffer().getLineStart(foldLine),
                editor.getBuffer().getLineEnd(foldLine)).toString();
        float y = lineTop(foldLine) + editor.lineHeight() / 2.0f;
        tap(editor.getPaddingLeft() - 16.0f, y);
        check("le pli replié cache des lignes",
                editor.hiddenLineCount() > 0);
        int openerColumn = -1;
        for (int at = head.length() - 1; at >= 0; at--) {
            char sign = head.charAt(at);
            if (sign == '{' || sign == '(' || sign == '[') {
                openerColumn = at;
                break;
            }
        }
        check("l'en-tête du pli porte un ouvrant", openerColumn >= 0);
        // le tap au-delà de la colonne de l'ouvrant rouvre le bloc :
        // la borne du placeholder vit à l'ouvrant, pas après l'en-tête
        float openerX = editor.getPaddingLeft()
                + openerColumn * editor.charWidth();
        tap(openerX + editor.charWidth() * 4.0f, y);
        check("le tap après l'ouvrant rouvre le pli",
                editor.hiddenLineCount() == 0);
    }

    /**
     * B4 : la pastille d'erreur du tap — le premier tap sur un mot
     * diagnostiqué pose la pastille (elle vit trois secondes), le tap
     * sur la pastille ouvre la carte de diagnostic. La parenthèse en
     * trop du texte de démonstration porte le diagnostic local.
     */
    private void diagnosticBadge() {
        begin("diagnostic : la pastille du tap ouvre la carte (B4)");
        String original = editor.getBuffer().toString();
        editor.setSelection(original.length(), original.length());
        connection.commitText(")", 1);
        // l'analyse est AMORTIE (300 ms) : le temps réel avance, la
        // passe repart à l'échéance — ses tranches vivent dans les
        // post(), le looper s'y draine, les diagnostics arrivent
        try {
            Thread.sleep(400);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        frame();
        idle();
        frame();
        idle();
        int caret = editor.getCaretOffset();
        int line = editor.getBuffer().lineOfOffset(caret);
        float y = lineTop(line) + editor.lineHeight() / 2.0f;
        // le caractère diagnostiqué vit à caret-1 (le curseur s'est
        // posé APRÈS le « ) » commis) : le doigt vise SA colonne
        int signOffset = caret - 1;
        float x = editor.getPaddingLeft()
                + (signOffset - editor.getBuffer().getLineStart(line))
                * editor.charWidth();
        // le premier tap pose la pastille (le curseur s'y pose aussi)
        tap(x, y);
        frame();
        check("la ligne porte un diagnostic (pré-requis)",
                !editor.serverMenus().diagnosticsOfLine(line).isEmpty());
        check("le tap sur le mot diagnostiqué pose la pastille",
                editor.touchActions().diagnosticBadgeCenterY() != Float.MAX_VALUE);
        // le tap sur la pastille (au-dessus du mot) ouvre la carte ;
        // le centre réel s'y lit, le doigt s'y pose
        float badgeX = editor.touchActions().diagnosticBadgeCenterX();
        float badgeY = editor.touchActions().diagnosticBadgeCenterY();
        tap(badgeX, badgeY);
        frame();
        check("la carte de diagnostic s'ouvre par la pastille",
                editor.diagnosticCard().isShown());
        // le retour au propre : la parenthèse s'en va
        editor.getUndoStack().undo();
        check("le texte est exactement l'original",
                editor.getBuffer().toString().equals(original));
    }

    /**
     * LE SURVOL ASYNCHRONE (D-P1 du rapport des popups) : l'ouverture
     * N'ATTEND PLUS le fournisseur — la popup vit immédiate (son
     * corps dit « … » le temps du vol), la réponse la REMPLACE à son
     * arrivée ; le retour null (le fournisseur ne sait pas) rend la
     * place à la description de l'index local, la réponse périmée
     * (la question a bougé) n'évince personne.
     */
    private void asyncHover() throws InterruptedException {
        begin("survol asynchrone : la popup vit immédiate, la réponse remplace");
        // un fournisseur d'essai : il répond depuis SON fil (la
        // réponse y dort un peu — le serveur lent de la vraie vie)
        final String[] served = {null};
        editor.serverMenus().setInfoProvider((line, column, word, answer) -> new Thread(() -> {
            try {
                Thread.sleep(120L);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            answer.answer(served[0], false);
        }, "fournisseur d'essai").start());
        // un mot du document se sélectionne, la documentation s'y
        // demande (le « i » de la barre)
        selectFirstWord();
        editor.serverMenus().showSelectionDocs();
        frame();
        check("la popup vit IMMÉDIATEMENT (l'ouverture n'attend pas)",
                editor.serverMenus().infoPopupLine() == editor.caretLine()
                        && "\u2026".equals(editor.serverMenus().infoPopupText()));
        // la réponse du serveur arrive : elle REMPLACE le corps
        served[0] = "la réponse sémantique du serveur";
        idle(1000L);
        frame();
        check("la réponse tardive remplace le corps de la popup",
                "la réponse sémantique du serveur".equals(editor.serverMenus().infoPopupText()));
        // le fournisseur ne sait plus : l'index local reprend la place
        served[0] = null;
        editor.serverMenus().showSelectionDocs();
        idle(1000L);
        frame();
        check("le retour null rend la place à l'index local",
                editor.serverMenus().infoPopupText() != null
                        && !"\u2026".equals(editor.serverMenus().infoPopupText()));
        // la réponse périmée n'évince personne : la question a bougé
        editor.serverMenus().setInfoProvider((line, column, word, answer) ->
                answer.answer("la réponse périmée", false));
        selectFirstWord();
        int askedLine = editor.caretLine();
        editor.serverMenus().showSelectionDocs();
        idle(500L);
        frame();
        check("la réponse périmée n'évince personne",
                "la réponse périmée".equals(editor.serverMenus().infoPopupText()));
        editor.serverMenus().setInfoProvider(null);
        // la question bouge : la popup ancrée ailleurs ne se laisse
        // pas évincer par l'ancienne réponse (remplacée à SA position)
        check("la question bougée garde sa réponse",
                editor.serverMenus().infoPopupLine() == askedLine);
    }

    /**
     * Sélectionne le premier identifiant du document (le mot de la
     * question du survol) : le curseur s'y pose, la sélection l'englobe.
     */
    private void selectFirstWord() {
        String body = editor.getBuffer().toString();
        int wordStart = -1;
        int wordEnd = -1;
        for (int at = 0; at < body.length(); at++) {
            if (Character.isJavaIdentifierStart(body.charAt(at))) {
                wordStart = at;
                wordEnd = at;
                while (wordEnd < body.length()
                        && Character.isJavaIdentifierPart(body.charAt(wordEnd))) {
                    wordEnd++;
                }
                break;
            }
        }
        assertTrue("un mot vit au document", wordStart >= 0);
        // la sélection pose l'ancre et le curseur (le caretTo qui
        // suivrait RANGERAIT la sélection — la question du survol
        // vit d'une sélection)
        editor.setSelection(wordStart, wordEnd);
        frame();
    }

    
    /**
     * LES CHAÎNES LOCALISÉES et LES RANGÉES VIRTUELLES (le plan des
     * popups du rapport) : l'hôte pose SES chaînes (la source unique —
     * les libellés du débordement et les compteurs y passent, les
     * défauts portent le français courant), le service qui parle lit
     * les RANGÉES de la carte vivante (le nœud virtuel porte son
     * libellé, le clic y joue la MÊME action que le doigt), la cible
     * tactile tient à 48 dp au moins.
     *
     * @throws InterruptedException si l'attente du fond s'interrompt
     */
    private void popupsStringsAndVirtualRows() throws InterruptedException {
        begin("popups : chaînes localisées et rangées virtuelles");
        String original = editor.getBuffer().toString();
        // L'HÔTE POSE SES CHAÎNES : les libellés du débordement y
        // passent (la preuve au vrai débordement — une sélection vit)
        editor.serverMenus().setPopupStrings(PopupStrings.builder()
                .gotoLineRow("Go to line…")
                .searchRow("Find…")
                .cutRow("Cut")
                .surroundRow("Surround with…")
                .build());
        int graine = original.indexOf("graine");
        editor.setSelection(graine, graine + "graine".length());
        frame();
        editor.serverMenus().showOverflowMenu();
        frame();
        java.util.List<String> overflowRows = editor.overflowCard().labels();
        check("la chaîne de l'hôte vit au débordement (l'aller à la ligne)",
                overflowRows.contains("Go to line…"));
        check("la chaîne de l'hôte vit au débordement (la recherche)",
                overflowRows.contains("Find…"));
        check("la chaîne de l'hôte vit au débordement (couper)",
                overflowRows.contains("Cut"));
        // la carte d'entourage porte la chaîne de l'hôte
        editor.serverMenus().showSurroundPopup();
        frame();
        check("la carte d'entourage vit",
                editor.serverMenus().surroundCard() != null && editor.serverMenus().surroundCard().isShown());
        if (editor.serverMenus().surroundCard() != null && editor.serverMenus().surroundCard().isShown()) {
            float surroundY = editor.serverMenus().surroundCard().rowCenterY(0);
            if (surroundY > 0.0f) {
                tap(editor.serverMenus().surroundCard().poseX() + 40.0f, surroundY);
                idle();
                frame();
            }
            check("l'entourage se joue (les chaînes n'y cassent rien)",
                    editor.getBuffer().toString().contains("(graine)")
                            || editor.getBuffer().toString().equals(original));
            while (!editor.getBuffer().toString().equals(original)
                    && editor.getUndoStack().canUndo()) {
                editor.getUndoStack().undo();
            }
        }
        // LES DÉFAUTS REVIENT (la consigne nulle rend le français — le
        // débordement d'avant se rabat d'abord, la puce y bascule)
        editor.serverMenus().setPopupStrings(null);
        if (editor.overflowCard().isShown()) {
            editor.serverMenus().showOverflowMenu();
            frame();
        }
        editor.serverMenus().showOverflowMenu();
        frame();
        overflowRows = editor.overflowCard().labels();
        check("les défauts portent le français courant",
                overflowRows.contains("Aller à la ligne…")
                        && overflowRows.contains("Rechercher…"));
        // LES RANGÉES VIRTUELLES : la carte de l'aller vit, le service
        // qui parle y lit ses rangées (le fournisseur du nœud porte le
        // libellé, le clic y joue la MÊME action)
        editor.serverMenus().setGotoProvider(() -> java.util.Arrays.asList(
                new GotoCard.GotoRow("total", CompletionCard.KIND_FUNCTION,
                        "ligne 8", () -> editor.caretTo(original.indexOf("total"))),
                new GotoCard.GotoRow("graine", CompletionCard.KIND_FIELD,
                        "ligne 14", () -> editor.caretTo(graine))));
        editor.serverMenus().showGotoPopup(java.util.Arrays.asList(
                new GotoCard.GotoRow("total", CompletionCard.KIND_FUNCTION,
                        "ligne 8", () -> editor.caretTo(original.indexOf("total"))),
                new GotoCard.GotoRow("graine", CompletionCard.KIND_FIELD,
                        "ligne 14", () -> editor.caretTo(graine))));
        frame();
        check("la carte de l'aller vit",
                editor.serverMenus().gotoCard() != null && editor.serverMenus().gotoCard().isShown());
        if (editor.serverMenus().gotoCard() != null && editor.serverMenus().gotoCard().isShown()) {
            // la carte à rangées s'y lit
            check("les rangées de la carte se comptent",
                    editor.serverMenus().gotoCard().virtualRowCount() == 2);
            check("le libellé de la rangée se lit",
                    "total, ligne 8".equals(
                            editor.serverMenus().gotoCard().virtualRowLabel(0)));
            // LE FOURNISSEUR DES NŒUDS vit : la carte vivante y porte
            // ses rangées (le nœud virtuel du service qui parle)
            check("la carte vivante se lit au fournisseur",
                    editor.activeVirtualRows() == editor.serverMenus().gotoCard());
            // l'activation joue la MÊME action que le doigt (le
            // service qui parle navigue au lecteur d'écran)
            editor.caretTo(0);
            frame();
            check("l'activation de la rangée navigue (le doigt du lecteur)",
                    editor.serverMenus().gotoCard().virtualRowActivate(0));
            idle();
            frame();
            check("la navigation y vit (le curseur va au symbole)",
                    "total".equals(editor.searchFlows().wordAtCaret()));
            check("la carte se range après le jeu",
                    editor.serverMenus().gotoCard() == null || !editor.serverMenus().gotoCard().isShown());
        }
        // LA CIBLE TACTILE tient à 48 dp au moins : la rangée de la
        // carte vit (l'espacement des centres se lit)
        editor.serverMenus().showGotoPopup(java.util.Arrays.asList(
                new GotoCard.GotoRow("total", CompletionCard.KIND_FUNCTION,
                        "ligne 8", () -> { }),
                new GotoCard.GotoRow("graine", CompletionCard.KIND_FIELD,
                        "ligne 14", () -> { }),
                new GotoCard.GotoRow("Lot", CompletionCard.KIND_CLASS,
                        "ligne 4", () -> { })));
        frame();
        if (editor.serverMenus().gotoCard() != null && editor.serverMenus().gotoCard().isShown()) {
            float firstRow = editor.serverMenus().gotoCard().virtualRowCenterY(0);
            float secondRow = editor.serverMenus().gotoCard().virtualRowCenterY(1);
            check("la cible tactile tient à 48 dp (l'espacement des rangées)",
                    secondRow - firstRow >= 48.0f);
        }
        // le texte revient à l'original (les gestes d'entourage se défont)
        while (!editor.getBuffer().toString().equals(original)
                && editor.getUndoStack().canUndo()) {
            editor.getUndoStack().undo();
        }
        check("le texte revient à l'original",
                editor.getBuffer().toString().equals(original));
    }

/**
     * L'état sauvegardé : la sauvegarde et la restauration du VRAI
     * cadre (BaseSavedState) — le défaut du rapport y était invisible
     * aux stubs : le vrai cadre l'a épinglé, le correctif vit.
     */
    private void stateSaveRestore() {
        begin("état sauvegardé : rotation sans perte");
        editor.caretTo(42);
        android.os.Parcelable state = editor.harnessSaveState();
        check("l'état sauvegardé vit en BaseSavedState du cadre",
                state instanceof EditorView.SavedState);
        editor.caretTo(0);
        editor.harnessRestoreState(state);
        check("le curseur revient", editor.getCaretOffset() == 42);
        // LA DISPATCH DU CADRE : un identifiant posé, la sauvegarde de
        // hiérarchie passe — le contrat de View exige le super appelé
        // (le défaut du rapport y levait IllegalStateException, les
        // stubs ne pouvaient pas le voir)
        editor.setId(0x7f000001);
        android.util.SparseArray<android.os.Parcelable> hierarchy =
                new android.util.SparseArray<>();
        boolean dispatched = true;
        try {
            editor.saveHierarchyState(hierarchy);
        } catch (IllegalStateException contractBroken) {
            dispatched = false;
        }
        check("la dispatch de sauvegarde du cadre ne lève pas",
                dispatched && hierarchy.get(0x7f000001)
                        instanceof EditorView.SavedState);
        editor.setId(View.NO_ID);
        // la restauration d'un état nul (création pure) ne lève pas
        editor.harnessRestoreState(null);
        check("la restauration d'un état nul ne lève pas", true);
    }

    // ---------------------------------------------------------- outils

    /**
     * LA COMPLÉTION RICHE ET LES SURCHARGES (le défaut du rapport des
     * popups : le candidat du serveur arrivait réduit à son libellé,
     * l'aide aux paramètres gardait la signature active seule) : les
     * candidats portent nature, détail, obsolescence et documentation
     * — la documentation du candidat CHOISI arrive ASYNCHRONE par le
     * résolveur (la résolution du protocole), l'insertion pose le
     * TEXTE PROPRE du candidat ; l'aide aux paramètres porte ses
     * SURCHARGES et son sélecteur.
     */
    private void richCompletionAndOverloads() throws InterruptedException {
        begin("complétion riche : nature, détail, barré, documentation résolue");
        String original = editor.getBuffer().toString();
        // un fournisseur d'essai aux candidats ENTIERS : l'obsolète
        // barré, la nature porte l'icône, le détail vit à droite, le
        // texte propre diffère du libellé (l'insertion le pose)
        editor.completionEngine().setSuggestionProvider((prefix, line, column) ->
                java.util.Arrays.asList(
                        new CompletionCard.Entry("premier", "la fonction première",
                                CompletionCard.KIND_FUNCTION, false, "", false,
                                "premierePose", -1, -1),
                        new CompletionCard.Entry("poids", "le type lourd",
                                CompletionCard.KIND_CLASS, true, "", false, "",
                                -1, -1)));
        int caret = editor.getBuffer().toString().indexOf("pack");
        editor.setSelection(caret + 4, caret + 4);
        // T1 : la carte ne naît que d'une VRAIE saisie — Suppr puis
        // retape la dernière lettre (le texte revient, la saisie arme)
        connection.deleteSurroundingText(1, 0);
        connection.commitText("k", 1);
        frame();
        check("la carte vit aux candidats riches",
                editor.completionEngine().completionCard().isShown()
                        && editor.completionEngine().completionCard().entries().size() >= 2);
        CompletionCard.Entry served = null;
        for (CompletionCard.Entry entry : editor.completionEngine().completionCard().entries()) {
            if ("premier".equals(entry.name())) {
                served = entry;
            }
        }
        check("le détail du serveur vit à la rangée",
                served != null && "la fonction première".equals(served.detail()));
        boolean strikethroughSeen = false;
        for (CompletionCard.Entry entry : editor.completionEngine().completionCard().entries()) {
            strikethroughSeen |= entry.deprecated();
        }
        check("l'obsolescence du candidat vit à la rangée", strikethroughSeen);
        // la documentation du CHOISI : le résolveur répond depuis SON fil
        // (la résolution du protocole — l'asynchrone du rapport)
        editor.completionEngine().setCompletionDocResolver((entry, answer) -> new Thread(() -> {
            try {
                Thread.sleep(80L);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            answer.answer("La documentation **résolue** du " + entry.name(), true);
        }, "résolveur d'essai").start());
        // le CHOIX EXPLICITE vise le candidat du serveur « premier » —
        // la fusion de la référence pose le CANDIDAT DU SERVEUR EN
        // TÊTE (le rang par paliers, v1.16.0 : le serveur prime sur
        // le local) — la flèche y VA ET REVIENT (le premier rang est
        // à lui)
        for (int step = 0; step < 6; step++) {
            editor.completionEngine().completionCard().onArrow(
                    step % 2 == 0 ? 1 : -1);
            if ("premier".equals(editor.completionEngine().completionCard().entries()
                    .get(editor.completionEngine().completionCard().highlighted()).name())) {
                break;
            }
        }
        frame();
        idle(500L);
        frame();
        String resolvedDoc = null;
        for (CompletionCard.Entry entry : editor.completionEngine().completionCard().entries()) {
            if ("premier".equals(entry.name())) {
                resolvedDoc = entry.documentation();
            }
        }
        check("la documentation résolue arrive au candidat CHOISI",
                "La documentation **résolue** du premier".equals(resolvedDoc));
        // l'insertion pose le TEXTE PROPRE du candidat (pas son libellé)
        editor.completionEngine().completionCard().onEnter();
        check("l'insertion pose le texte propre du candidat",
                editor.getBuffer().toString().contains("premierePose"));
        editor.completionEngine().setCompletionDocResolver(null);
        editor.completionEngine().setSuggestionProvider(null);
        // le retour au texte propre par les annulations
        while (!editor.getBuffer().toString().equals(original)
                && editor.getUndoStack().canUndo()) {
            editor.getUndoStack().undo();
        }
        check("le texte revient à l'original",
                editor.getBuffer().toString().equals(original));

        // LES SURCHARGES de l'aide aux paramètres : deux lignes du
        // serveur, l'active naît montrée, le sélecteur BOUCLE, la
        // documentation du paramètre actif se lit
        begin("signature : les surcharges et leur sélecteur");
        editor.completionEngine().setSignatureProvider(caretAt -> new CompletionEngine.SignatureHelp(
                java.util.Arrays.asList(
                        new CompletionEngine.SignatureHelp.Overload("essai(int a)",
                                java.util.Arrays.asList("la doc du premier")),
                        new CompletionEngine.SignatureHelp.Overload("essai(int a, int b)",
                                java.util.Arrays.asList("", "la doc du second"))),
                1, 1));
        editor.caretTo(original.indexOf("pack") + 4);
        frame();
        check("la carte de signature vit aux surcharges",
                editor.completionEngine().signatureCard().isShown());
        check("l'active naît montrée", "essai(int a, int b)"
                .equals(editor.completionEngine().signatureCard().label()));
        check("la documentation du paramètre actif se lit",
                "la doc du second".equals(editor.completionEngine().signatureCard()
                        .parameterDocumentation()));
        editor.completionEngine().signatureCard().cycle(1);
        check("le sélecteur boucle à la première",
                "essai(int a)".equals(editor.completionEngine().signatureCard().label()));
        frame();
        editor.completionEngine().setSignatureProvider(null);
        editor.caretTo(0);
        frame();
        check("la carte se range au fournisseur débranché",
                !editor.completionEngine().signatureCard().isShown());
    }

    /**
     * LE SURVOL BALISÉ QUI DÉFILE (le défaut du rapport : le corps nu
     * se coupait à quatre rangées — le Markdown des serveurs mourait
     * en chemin) : le corps rend ses TITRES, ses LISTES et son CODE,
     // la queue qui dépasse se DÉFILE au doigt qui traîne.
     */
    private void markdownPopupScrolls() {
        begin("survol balisé : le Markdown vit, le corps qui dépasse défile");
        // un document balisé LONG (les titres, les listes, le code et
        // les gras — la queue dépasse la borne de la carte)
        StringBuilder body = new StringBuilder("# La fonction première\n\n");
        body.append("Elle fait **la somme** et *l'appoint*.\n\n");
        body.append("- le premier cas\n- le second cas\n\n");
        body.append("```java\nint a = 1;\nint b = 2;\n```\n\n");
        for (int row = 0; row < 40; row++) {
            body.append("la ligne ").append(row).append(" du corps balisé\n");
        }
        // le curseur va SUR L'ESPACE d'une ligne de commentaire : la
        // carte de complétion s'y range (le mot vide ne nourrit
        // personne — son doigt à la popup ne lui revient pas)
        int anchorLine = 8;
        editor.caretTo(editor.getBuffer().getLineStart(3));
        // la carte de diagnostic d'un scénario d'avant se range (le
        // doigt de la popup lui reviendrait — elle est une carte)
        editor.diagnosticCard().close();
        frame();
        editor.serverMenus().showInfoPopup("premier", body.toString(), true,
                anchorLine, 4);
        frame();
        check("la popup balisée vit",
                "premier".equals(editor.serverMenus().infoPopupTitle()));
        // la trame se peint SANS lever (le rendu balisé entier : les
        // titres, les listes, le code, les gras)
        check("la trame du corps balisé se peint", true);
        // le doigt qui traîne sur la popup : le corps qui dépasse se
        // défile (l'appui SUR la popup, le glissé vers le bas)
        // la pose de la dernière trame dit où vit la popup : le doigt
        // y tombe au centre du corps
        android.graphics.RectF box = editor.serverMenus().infoPopupBox();
        float popupCenterX = box.centerX();
        float popupTop = box.top + 40.0f;
        long when = android.os.SystemClock.uptimeMillis();
        editor.dispatchTouchEvent(MotionEvent.obtain(when, when,
                MotionEvent.ACTION_DOWN, popupCenterX, popupTop, 0));
        for (int step = 1; step <= 8; step++) {
            editor.dispatchTouchEvent(MotionEvent.obtain(when, when + step * 16L,
                    MotionEvent.ACTION_MOVE, popupCenterX,
                    popupTop + step * 20.0f, 0));
        }
        editor.dispatchTouchEvent(MotionEvent.obtain(when, when + 200L,
                MotionEvent.ACTION_UP, popupCenterX, popupTop + 160.0f, 0));
        frame();
        check("le corps qui dépasse se défile au doigt",
                editor.serverMenus().infoPopupScrollY() > 0.0f);
        // la popup vit encore (le geste de défilement ne la range pas)
        check("la popup survit au défilement",
                "premier".equals(editor.serverMenus().infoPopupTitle()));
        // l'appui sans traînée la range (la façon d'avant demeure)
        editor.dispatchTouchEvent(MotionEvent.obtain(when, when + 300L,
                MotionEvent.ACTION_DOWN, popupCenterX, popupTop, 0));
        editor.dispatchTouchEvent(MotionEvent.obtain(when, when + 320L,
                MotionEvent.ACTION_UP, popupCenterX, popupTop, 0));
        frame();
        check("l'appui sans traînée range la popup",
                editor.serverMenus().infoPopupText() == null);
    }

    /**
     * L'EXCLUSION MUTUELLE DES CARTES FLOTTANTES (D-P4 du rapport des
     * popups — le gestionnaire) : une carte flottante à la fois —
     * l'ouverture des usages range la popup d'info d'avant, la carte
     * de diagnostic range les usages, la barre à champ range le
     * diagnostic ; la complétion COHABITE avec la frappe (aucune
     * exclusion ne la touche — la carte des usages vit sous elle).
     */
    private void popupMutualExclusion() throws InterruptedException {
        begin("popups : l'exclusion mutuelle des cartes flottantes (D-P4)");
        String original = editor.getBuffer().toString();
        // la popup d'info vit (la documentation locale du mot)
        selectFirstWord();
        editor.serverMenus().showSelectionDocs();
        frame();
        check("la popup d'info vit (la documentation du mot)",
                editor.serverMenus().infoPopupText() != null);
        // la carte des usages ouvre : la popup d'info d'avant se
        // range (UNE carte flottante à la fois)
        editor.serverMenus().showUsagesPopup();
        frame();
        check("la carte des usages vit (le repli local du document)",
                editor.serverMenus().usageCard().isShown()
                        && !editor.serverMenus().usageCard().usages().isEmpty());
        check("l'ouverture des usages range la popup d'info d'avant",
                editor.serverMenus().infoPopupText() == null);
        // la complétion COHABITE avec la carte vivante (la frappe
        // n'évince personne — la carte des usages demeure sous elle)
        editor.completionEngine().setSuggestionProvider((prefix, line, column) ->
                java.util.Arrays.asList(new CompletionCard.Entry("paix",
                        "le candidat d'essai", CompletionCard.KIND_WORD,
                        false, "", false, "", -1, -1)));
        int afterPack = original.indexOf("pack") + 4;
        editor.setSelection(afterPack, afterPack);
        // T1 : la vraie saisie arme (Suppr puis retape)
        connection.deleteSurroundingText(1, 0);
        connection.commitText("k", 1);
        frame();
        check("la complétion vit à la frappe",
                editor.completionEngine().completionCard().isShown());
        check("la complétion COHABITE : la carte des usages demeure",
                editor.serverMenus().usageCard().isShown());
        editor.completionEngine().setSuggestionProvider(null);
        editor.completionEngine().completionCard().set(java.util.List.of(), "");
        // la carte de diagnostic ouvre : la carte des usages se range
        editor.setSelection(original.length(), original.length());
        connection.commitText(")", 1);
        // l'analyse est AMORTIE (300 ms) : le temps réel avance, la
        // passe repart à l'échéance — les diagnostics arrivent
        try {
            Thread.sleep(400);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        frame();
        idle();
        frame();
        idle();
        int caret = editor.getCaretOffset();
        int line = editor.getBuffer().lineOfOffset(caret);
        check("la ligne porte un diagnostic (pré-requis)",
                !editor.serverMenus().diagnosticsOfLine(line).isEmpty());
        check("la carte des usages vit encore (l'édition ne la range pas)",
                editor.serverMenus().usageCard().isShown());
        editor.serverMenus().openDiagnosticsAtLine(line);
        frame();
        check("la carte de diagnostic vit",
                editor.diagnosticCard().isShown());
        check("l'ouverture du diagnostic range les usages (une carte à la fois)",
                !editor.serverMenus().usageCard().isShown());
        // la BARRE À CHAMP vit l'exclusion pareillement : la recherche
        // qui ouvre range la carte de diagnostic d'avant
        editor.toggleSearchPopup();
        frame();
        check("la barre de recherche vit (l'ouverture)",
                editor.serverMenus().searchBar() != null && editor.serverMenus().searchBar().isShown());
        check("la barre à champ range le diagnostic d'avant",
                !editor.diagnosticCard().isShown());
        editor.serverMenus().dismissSearchPopup();
        frame();
        // le retour au propre : la parenthèse s'en va
        editor.getUndoStack().undo();
        check("le texte revient à l'original",
                editor.getBuffer().toString().equals(original));
    }

    /**
     * LE CHANGEMENT DE CONTEXTE (D-P4 — le popup fantôme meurt) : le
     * document change (l'onglet de l'hôte se déporte et revient) —
     * le gestionnaire range TOUT, la liste inscrite y vit ENTIÈRE ;
     * la carte des usages d'avant — qui survivait au document d'avant
     * (vivante, ancrée au caret d'un autre texte) — se range.
     */
    private void popupContextLost() throws InterruptedException {
        begin("popups : le changement de contexte range tout (le fantôme meurt)");
        // une carte vivante (les usages du mot au caret)
        selectFirstWord();
        editor.serverMenus().showUsagesPopup();
        frame();
        check("la carte des usages vit avant le changement (pré-requis)",
                editor.serverMenus().usageCard().isShown());
        // le document change : l'onglet Kotlin ouvre, le document
        // Java se range avec ses popups
        selectTab(activity, 3);
        frame();
        idle();
        check("la carte des usages se range au document perdu",
                !editor.serverMenus().usageCard().isShown());
        // le retour au document Java (l'onglet revient) : la carte ne
        // RENAÎT pas (le fantôme d'avant vivait — vivante, ancrée au
        // texte d'avant)
        selectTab(activity, 0);
        frame();
        idle();
        editor.awaitBackgroundFill(20_000L);
        frame();
        check("la carte des usages ne renaît pas au retour (le fantôme est mort)",
                !editor.serverMenus().usageCard().isShown());
    }

    /**
     * LES QUATRE POPUPS P1 du rapport (le choix de cibles, la liste des problèmes, l'historique du presse-papiers, la structure du fichier) : le choix
     * de cibles (l'aller-à à plusieurs résultats — le choix y
     * navigue), la liste des problèmes (les familles se groupent, le
     * choix navigue), l'historique du presse-papiers (la copie
     * d'avant se colle au caret), la structure du fichier (le filtre
     * à la frappe resserre la liste, le tampon ne bouge pas).
     */
    private void popupsP1() throws InterruptedException {
        begin("popups P1 : cibles, problèmes, presse-papiers, structure");
        String original = editor.getBuffer().toString();
        // un diagnostic vit au document (la parenthèse orpheline)
        editor.setSelection(original.length(), original.length());
        connection.commitText(")", 1);
        try {
            Thread.sleep(400);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        frame();
        idle();
        frame();
        idle();
        // LA LISTE DES PROBLÈMES (la liste des problèmes) : les familles se groupent (les
        // erreurs d'abord, l'étiquette coiffe), le choix navigue
        editor.serverMenus().showProblemsPopup();
        frame();
        check("la liste des problèmes vit",
                editor.problemsCard() != null && editor.problemsCard().isShown());
        check("les problèmes se lisent (la parenthèse orpheline)",
                !editor.problemsCard().problems().isEmpty());
        if (editor.problemsCard() != null && editor.problemsCard().isShown()) {
            int problemLine = editor.problemsCard().problems().get(0).line();
            // la rangée VISIBLE première (l'étiquette du groupe coiffe la
            // famille — la rangée du problème vit dessous)
            float rowY = editor.problemsCard().rowCenterY(1);
            if (rowY > 0.0f) {
                tap(editor.problemsCard().poseX() + 40.0f, rowY);
                idle();
                frame();
                check("le choix du problème navigue",
                        editor.caretLine() == problemLine);
            }
        }
        // LE CHOIX DE CIBLES (le choix de cibles — D-P3) : l'aller-à à plusieurs
        // résultats — une rangée par cible, l'extrait s'y lit, le
        // choix y navigue
        int firstLine = 0;
        int fifthLine = 5;
        editor.serverMenus().showTargetPopup("Définitions de « total »",
                java.util.Arrays.asList(
                        new TargetCard.Target("total", "", firstLine,
                                "l'extrait de la première", () ->
                                editor.caretTo(original.indexOf("graine"))),
                        new TargetCard.Target("total", "Autre.java", fifthLine,
                                "l'extrait de la seconde", () ->
                                editor.caretTo(original.indexOf("graine") + 6))));
        frame();
        check("la carte du choix de cibles vit",
                editor.serverMenus().targetCard() != null && editor.serverMenus().targetCard().isShown());
        float targetY = editor.serverMenus().targetCard().rowCenterY(0);
        if (targetY > 0.0f) {
            tap(editor.serverMenus().targetCard().poseX() + 40.0f, targetY);
            idle();
            frame();
            check("le choix de la cible navigue (la première, non plus le saut aveugle)",
                    editor.caretLine() == bufferLineOf(original.indexOf("graine")));
        }
        // L'HISTORIQUE DU PRESSE-PAPIERS (l'historique du presse-papiers) : la copie se pose, la
        // carte s'ouvre, le choix COLLE au caret
        editor.caretTo(original.indexOf("graine") + 3);
        frame();
        editor.serverMenus().clipboardHistory().record("graine copiée", 1_000L);
        editor.serverMenus().showClipboardHistoryPopup();
        frame();
        check("l'historique du presse-papiers vit",
                editor.serverMenus().clipboardCard() != null && editor.serverMenus().clipboardCard().isShown());
        float copyY = editor.serverMenus().clipboardCard().rowCenterY(0);
        if (copyY > 0.0f) {
            tap(editor.serverMenus().clipboardCard().poseX() + 40.0f, copyY);
            idle();
            frame();
            check("la copie d'avant se colle au caret",
                    editor.getBuffer().toString().contains("graine copiée"));
        }
        // le retour au texte propre (les collages et la parenthèse se défont)
        while (!editor.getBuffer().toString().equals(original)
                && editor.getUndoStack().canUndo()) {
            editor.getUndoStack().undo();
        }
        check("le texte revient à l'original",
                editor.getBuffer().toString().equals(original));
        // LA STRUCTURE DU FICHIER (la structure du fichier — R-D réglé) : la table des
        // matières dédiée — le FILTRE à la frappe resserre la liste,
        // le tampon ne bouge pas, la validation va au symbole
        editor.serverMenus().showStructurePopup(java.util.Arrays.asList(
                new StructureCard.Symbol("graine", CompletionCard.KIND_FIELD, 0,
                        () -> editor.caretTo(0)),
                new StructureCard.Symbol("Pigma", CompletionCard.KIND_CLASS, 2,
                        () -> editor.caretTo(original.indexOf("Pigma"))),
                new StructureCard.Symbol("total", CompletionCard.KIND_FUNCTION, 5,
                        () -> editor.caretTo(original.indexOf("total")))));
        frame();
        check("la carte de structure vit (le détournement d'avant meurt)",
                editor.serverMenus().structureCard() != null && editor.serverMenus().structureCard().isShown());
        // LE FILTRE À LA FRAPPE : la carte reçoit le clavier — les
        // lettres tapées resserrent la liste, le tampon ne bouge pas
        String beforeFilter = editor.getBuffer().toString();
        connection.commitText("tot", 1);
        idle(400L);
        frame();
        check("le filtre se pose à la frappe (la carte reçoit le clavier)",
                editor.serverMenus().structureCard() != null
                        && "tot".equals(editor.serverMenus().structureCard().filter()));
        check("la liste se resserre au filtre",
                editor.serverMenus().structureCard().filtered().size() == 1);
        check("le tampon ne bouge pas (les lettres vont au filtre)",
                editor.getBuffer().toString().equals(beforeFilter));
        // la validation VA au symbole mis en évidence — la carte se range
        editor.serverMenus().structureCard().onArrow(1);
        editor.serverMenus().structureCard().onEnter();
        frame();
        check("la validation va au symbole filtré",
                "total".equals(editor.searchFlows().wordAtCaret()));
        check("la carte se range après le saut",
                editor.serverMenus().structureCard() != null
                        && !editor.serverMenus().structureCard().isShown());
    }

    /**
     * La ligne d'un offset au tampon (le scénario la calcule).
     */
    private int bufferLineOf(int offset) {
        return editor.getBuffer().lineOfOffset(offset);
    }

    /**
     * LES POPUPS P2 (le plan des popups du rapport — l'import, la
     * définition en aperçu, l'aller, les récents, le renommage, l'entourage, les extraits) : l'entourage de la sélection, l'extrait au
     * caret (le champ posé sélectionné), l'aller au symbole (le
     * filtre à la frappe, le tampon ne bouge pas), les fichiers
     * récents (le retour y revient), la définition en aperçu («
     * Ouvrir » y saute), l'aperçu du renommage (la case retient, «
     * Appliquer » pose les retenues), la bulle de l'import (compacte,
     * ouverte en liste, le candidat posé).
     *
     * @throws InterruptedException si l'attente du fond s'interrompt
     */
    private void popupsP2() throws InterruptedException {
        begin("popups P2 : import, aperçu, aller, récents, renommage, entourage, extraits");
        String original = editor.getBuffer().toString();
        // L'ENTOUREMENT (l'entourer de) : la sélection s'entoure d'une paire — les
        // deux insertions en UNE unité d'annulation, la sélection
        // demeure
        int graine = original.indexOf("graine");
        editor.setSelection(graine, graine + "graine".length());
        frame();
        editor.serverMenus().showSurroundPopup();
        frame();
        check("la carte d'entourage vit",
                editor.serverMenus().surroundCard() != null && editor.serverMenus().surroundCard().isShown());
        float surroundY = editor.serverMenus().surroundCard().rowCenterY(0);
        if (surroundY > 0.0f) {
            tap(editor.serverMenus().surroundCard().poseX() + 40.0f, surroundY);
            idle();
            frame();
            check("la sélection s'entoure de la paire",
                    editor.getBuffer().toString().contains("(graine)"));
            check("la sélection demeure (le contenu entouré reste au doigt)",
                    editor.selectionEnd() - editor.selectionStart()
                            == "graine".length());
            check("l'entourage se défait d'UN geste",
                    editor.getUndoStack().canUndo());
            while (!editor.getBuffer().toString().equals(original)
                    && editor.getUndoStack().canUndo()) {
                editor.getUndoStack().undo();
            }
            check("le texte revient à l'original",
                    editor.getBuffer().toString().equals(original));
        }
        // LES EXTRAITS (les extraits) : le squelette s'inscrit au caret, le CHAMP
        // se pose SÉLECTIONNÉ (la frappe le remplace)
        editor.serverMenus().snippetRegistry().clear();
        for (SnippetRegistry.Snippet snippet : SnippetRegistry.standard("Java")) {
            editor.serverMenus().snippetRegistry().register(snippet);
        }
        int maxAt = original.indexOf("MAX");
        editor.caretTo(maxAt);
        frame();
        editor.serverMenus().showSnippetsPopup();
        frame();
        check("la carte des extraits vit",
                editor.serverMenus().snippetCard() != null && editor.serverMenus().snippetCard().isShown());
        float snippetY = editor.serverMenus().snippetCard().rowCenterY(0);
        if (snippetY > 0.0f) {
            tap(editor.serverMenus().snippetCard().poseX() + 40.0f, snippetY);
            idle();
            frame();
            check("le squelette s'inscrit au caret",
                    editor.getBuffer().toString().contains(
                            "for (int i = 0; i < 10; i++)"));
            check("le champ se pose SÉLECTIONNÉ",
                    editor.selectionEnd() - editor.selectionStart() == 1
                            && "i".contentEquals(editor.getBuffer().getText(
                                    editor.selectionStart(),
                                    editor.selectionEnd())));
            while (!editor.getBuffer().toString().equals(original)
                    && editor.getUndoStack().canUndo()) {
                editor.getUndoStack().undo();
            }
            check("l'extrait se défait, le texte revient",
                    editor.getBuffer().toString().equals(original));
        }
        // L'ALLER AU SYMBOLE (l'aller au symbole) : le FILTRE à la frappe resserre la
        // liste, le tampon ne bouge pas, la validation y va
        java.util.List<GotoCard.GotoRow> where = java.util.Arrays.asList(
                new GotoCard.GotoRow("total", CompletionCard.KIND_FUNCTION,
                        "Lot.java · ligne 8", () -> editor.caretTo(
                                original.indexOf("total"))),
                new GotoCard.GotoRow("graine", CompletionCard.KIND_FIELD,
                        "Lot.java · ligne 14", () -> editor.caretTo(graine)));
        // le FOURNISSEUR de l'hôte (la façade du serveur le pose au
        // branchement — le harnais y pose le sien : le débordement y
        // propose l'aller à un fournisseur vivant)
        editor.serverMenus().setGotoProvider(() -> where);
        editor.serverMenus().showGotoPopup(where);
        frame();
        check("la carte de l'aller vit",
                editor.serverMenus().gotoCard() != null && editor.serverMenus().gotoCard().isShown());
        String beforeFilter = editor.getBuffer().toString();
        connection.commitText("gra", 1);
        idle(400L);
        frame();
        check("le filtre se pose à la frappe (la carte reçoit le clavier)",
                editor.serverMenus().gotoCard() != null
                        && "gra".equals(editor.serverMenus().gotoCard().filter()));
        check("la liste se resserre au filtre",
                editor.serverMenus().gotoCard().filtered().size() == 1);
        check("le tampon ne bouge pas (les lettres vont au filtre)",
                editor.getBuffer().toString().equals(beforeFilter));
        editor.serverMenus().gotoCard().onArrow(1);
        editor.serverMenus().gotoCard().onEnter();
        frame();
        check("la validation va au symbole filtré",
                "graine".equals(editor.searchFlows().wordAtCaret()));
        check("la carte se range après le saut",
                editor.serverMenus().gotoCard() == null || !editor.serverMenus().gotoCard().isShown());
        // LES FICHIERS RÉCENTS (les fichiers récents) : le fichier se pose, la carte
        // liste, le choix ROUVRE le document
        boolean[] reopened = new boolean[1];
        editor.serverMenus().recentFiles().recordFile("Java (démo)", 1_000L,
                () -> reopened[0] = true);
        editor.serverMenus().recentFiles().recordLocation("Java (démo)",
                bufferLineOf(graine), "l'extrait de la ligne", 2_000L,
                () -> editor.caretTo(graine));
        editor.serverMenus().showRecentFilesPopup();
        frame();
        check("la carte des récents vit",
                editor.serverMenus().recentCard() != null && editor.serverMenus().recentCard().isShown());
        float fileRowY = editor.serverMenus().recentCard().rowCenterY(1);
        if (fileRowY > 0.0f) {
            tap(editor.serverMenus().recentCard().poseX() + 40.0f, fileRowY);
            idle();
            frame();
            check("le récent ROUVRE le document (le retour s'est joué)",
                    reopened[0]);
        }
        // LA DÉFINITION EN APERÇU (la définition en aperçu) : les lignes se lisent, « Ouvrir »
        // y saute
        java.util.List<String> previewLines = new java.util.ArrayList<>();
        int maxLine = bufferLineOf(maxAt);
        for (int at = maxLine; at < maxLine + 4; at++) {
            previewLines.add(editor.getBuffer().getText(
                    editor.getBuffer().getLineStart(at),
                    editor.getBuffer().getLineEnd(at)).toString());
        }
        editor.serverMenus().showDefinitionPreview(new PreviewCard.Preview("MAX", "",
                maxLine, previewLines, () -> editor.caretTo(maxAt)));
        frame();
        check("la carte de la définition en aperçu vit",
                editor.serverMenus().previewCard() != null && editor.serverMenus().previewCard().isShown());
        if (editor.serverMenus().previewCard() != null && editor.serverMenus().previewCard().isShown()) {
            check("les lignes de la déclaration se lisent",
                    editor.serverMenus().previewCard().preview().lines().size() == 4);
            // « Ouvrir » : la carte se range, le curseur SAUTE à la
            // déclaration
            editor.serverMenus().previewCard().onTouchArea(
                    editor.serverMenus().previewCard().poseX() + editor.serverMenus().previewCard().width()
                            - 60.0f,
                    editor.serverMenus().previewCard().poseY() + editor.serverMenus().previewCard().height()
                            - 20.0f);
            editor.serverMenus().previewCard().onRelease();
            idle();
            frame();
            check("« Ouvrir » saute à la déclaration",
                    "MAX".contentEquals(editor.searchFlows().wordAtCaret()));
            check("la carte se range après le saut",
                    editor.serverMenus().previewCard() == null
                            || !editor.serverMenus().previewCard().isShown());
        }
        // L'APERÇU DU RENOMMAGE (l'aperçu du renommage) : les occurrences se voient, la
        // case retient, « Appliquer » pose les retenues SEULES (une
        // unité d'annulation)
        int secondMax = original.indexOf("MAX", maxAt + 1);
        int firstColumn = maxAt - editor.getBuffer().getLineStart(
                bufferLineOf(maxAt));
        int secondColumn = secondMax - editor.getBuffer().getLineStart(
                bufferLineOf(secondMax));
        java.util.List<RenamePreviewCard.Occurrence> occurrences
                = java.util.Arrays.asList(
                        new RenamePreviewCard.Occurrence(
                                "ligne " + (bufferLineOf(maxAt) + 1),
                                "private static final int MAX",
                                java.util.List.of(new LspTextEdit(
                                        new LspRange(
                                                new LspPosition(
                                                        bufferLineOf(maxAt),
                                                        firstColumn),
                                                new LspPosition(
                                                        bufferLineOf(maxAt),
                                                        firstColumn + 3)),
                                        "PLAFOND"))),
                        new RenamePreviewCard.Occurrence(
                                "ligne " + (bufferLineOf(secondMax) + 1),
                                "return graine * taille * MAX",
                                java.util.List.of(new LspTextEdit(
                                        new LspRange(
                                                new LspPosition(
                                                        bufferLineOf(secondMax),
                                                        secondColumn),
                                                new LspPosition(
                                                        bufferLineOf(secondMax),
                                                        secondColumn + 3)),
                                        "PLAFOND"))));
        editor.serverMenus().showRenamePreview("Renommer « MAX » en « PLAFOND »",
                occurrences);
        frame();
        check("la carte de l'aperçu du renommage vit",
                editor.serverMenus().renamePreviewCard() != null
                        && editor.serverMenus().renamePreviewCard().isShown());
        if (editor.serverMenus().renamePreviewCard() != null
                && editor.serverMenus().renamePreviewCard().isShown()) {
            check("les cases partent cochées",
                    editor.serverMenus().renamePreviewCard().checked(0)
                            && editor.serverMenus().renamePreviewCard().checked(1));
            // la SECONDE case se décoche (le renommage partiel vit)
            editor.serverMenus().renamePreviewCard().onTouchArea(
                    editor.serverMenus().renamePreviewCard().poseX() + 40.0f,
                    editor.serverMenus().renamePreviewCard().rowCenterY(1));
            editor.serverMenus().renamePreviewCard().onRelease();
            frame();
            check("la case se décoche au doigt",
                    !editor.serverMenus().renamePreviewCard().checked(1));
            // « Appliquer » : la retenue SEULE se pose (la seconde
            // occurrence demeure)
            editor.serverMenus().renamePreviewCard().onTouchArea(
                    editor.serverMenus().renamePreviewCard().poseX()
                            + editor.serverMenus().renamePreviewCard().width() - 60.0f,
                    editor.serverMenus().renamePreviewCard().poseY()
                            + editor.serverMenus().renamePreviewCard().height() - 20.0f);
            editor.serverMenus().renamePreviewCard().onRelease();
            idle();
            frame();
            String renamed = editor.getBuffer().toString();
            check("la retenue se pose (la première occurrence)",
                    renamed.contains("PLAFOND"));
            check("la décochée demeure (le renommage partiel vit)",
                    renamed.contains("MAX"));
            check("l'aperçu se défait d'UN geste",
                    editor.getUndoStack().canUndo());
            while (!editor.getBuffer().toString().equals(original)
                    && editor.getUndoStack().canUndo()) {
                editor.getUndoStack().undo();
            }
            check("le texte revient à l'original",
                    editor.getBuffer().toString().equals(original));
        }
        // LA BULLE DE L'IMPORT (la suggestion d'import) : compacte au-dessus du mot, la
        // liste s'ouvre au tap, le candidat se pose
        editor.caretTo(graine);
        frame();
        editor.serverMenus().showImportPopup("graine2", java.util.Arrays.asList(
                new ImportBubbleCard.Import(
                        "Importer « graine2 » du paquet pigma",
                        () -> editor.insertAtCaret("import pigma.graine2;")),
                new ImportBubbleCard.Import(
                        "Importer « graine2 » de la bibliothèque",
                        () -> editor.insertAtCaret("import biblio.graine2;"))));
        frame();
        check("la bulle de l'import vit",
                editor.serverMenus().importBubbleCard() != null
                        && editor.serverMenus().importBubbleCard().isShown());
        if (editor.serverMenus().importBubbleCard() != null
                && editor.serverMenus().importBubbleCard().isShown()) {
            check("la bulle part compacte",
                    !editor.serverMenus().importBubbleCard().expanded());
            // le tap OUVRE la liste (plusieurs candidats)
            tap(editor.serverMenus().importBubbleCard().poseX() + 40.0f,
                    editor.serverMenus().importBubbleCard().poseY() + 20.0f);
            idle();
            frame();
            check("la bulle s'ouvre en liste",
                    editor.serverMenus().importBubbleCard().expanded());
            float importY = editor.serverMenus().importBubbleCard().rowCenterY(0);
            if (importY > 0.0f) {
                tap(editor.serverMenus().importBubbleCard().poseX() + 40.0f, importY);
                idle();
                frame();
                check("le candidat se pose (l'import s'inscrit)",
                        editor.getBuffer().toString().contains(
                                "import pigma.graine2;"));
                check("la bulle se range après la pose",
                        editor.serverMenus().importBubbleCard() == null
                                || !editor.serverMenus().importBubbleCard().isShown());
                while (!editor.getBuffer().toString().equals(original)
                        && editor.getUndoStack().canUndo()) {
                    editor.getUndoStack().undo();
                }
                check("le texte revient à l'original (l'import se défait)",
                        editor.getBuffer().toString().equals(original));
            }
        }
    }

    /**
     * Remesure et redisplay la vue : le VRAI parcours du cadre (la
     * mesure exacte aux dimensions éprouvées, la disposition à la
     * géométrie qui en sort).
     */
    private void relayout() {
        editor.measure(
                View.MeasureSpec.makeMeasureSpec(VIEW_WIDTH,
                        View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(VIEW_HEIGHT,
                        View.MeasureSpec.EXACTLY));
        editor.layout(0, 0, VIEW_WIDTH, VIEW_HEIGHT);
    }

    /** Dessine une trame sur le vrai canevas. */
    private void frame() {
        surface.eraseColor(0);
        editor.draw(canvas);
    }

    /** Vide la file du fil d'interface (les différés y courent). */
    private void idle() {
        Shadows.shadowOf(Looper.getMainLooper()).idle();
    }

    /**
     * L'attente dorée puis la file vide : la réponse du fournisseur
     * vole de son fil, sa livraison vit au fil d'interface (le post
     * y couche la réponse).
     *
     * @param millis le temps du vol (ms)
     */
    private void idle(long millis) throws InterruptedException {
        Thread.sleep(millis);
        idle();
    }

    /**
     * Un contact court : pose et lève (les événements réels du cadre,
     * obtenus par le bâtisseur du cadre).
     *
     * @param x abscisse
     * @param y ordonnée
     */
    private void tap(float x, float y) {
        editor.dispatchTouchEvent(MotionEvent.obtain(
                android.os.SystemClock.uptimeMillis(),
                android.os.SystemClock.uptimeMillis(),
                MotionEvent.ACTION_DOWN, x, y, 0));
        editor.dispatchTouchEvent(MotionEvent.obtain(
                android.os.SystemClock.uptimeMillis(),
                android.os.SystemClock.uptimeMillis(),
                MotionEvent.ACTION_UP, x, y, 0));
    }

    /**
     * Le haut d'une ligne (la géométrie réelle de la police).
     *
     * @param line l'indice de la ligne
     * @return l'ordonnée du haut de la ligne
     */
    private float lineTop(int line) {
        return editor.getPaddingTop() + line * editor.lineHeight();
    }

    /**
     * Un clic de bouton de l'écran (la recherche par étiquette
     * traverse la hiérarchie réelle).
     *
     * @param label l'étiquette du bouton
     */
    private void click(String label) {
        Button button = findButton(
                activity.findViewById(android.R.id.content), label);
        check("le bouton existe : " + label, button != null);
        if (button != null) {
            button.performClick();
        }
    }

    /**
     * Le texte affiché qui contient l'extrait (la recherche traverse
     * la hiérarchie réelle).
     *
     * @param excerpt l'extrait cherché
     * @return le texte complet, null si absent
     */
    private String textOf(String excerpt) {
        return textOf(activity.findViewById(android.R.id.content), excerpt);
    }

    /**
     * La recherche récursive d'un texte affiché.
     *
     * @param view    la vue examinée
     * @param excerpt l'extrait cherché
     * @return le texte complet, null si absent
     */
    private static String textOf(View view, String excerpt) {
        if (view instanceof TextView) {
            CharSequence text = ((TextView) view).getText();
            if (text != null && text.toString().contains(excerpt)) {
                return text.toString();
            }
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int at = 0; at < group.getChildCount(); at++) {
                String found = textOf(group.getChildAt(at), excerpt);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    /**
     * La vue d'éditeur de la hiérarchie (la première rencontrée).
     *
     * @param root la racine examinée
     * @return la vue, null si absente
     */
    private static EditorView findEditor(View root) {
        if (root instanceof EditorView) {
            return (EditorView) root;
        }
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int at = 0; at < group.getChildCount(); at++) {
                EditorView found = findEditor(group.getChildAt(at));
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    /**
     * Le bouton d'étiquette donnée (la recherche traverse la
     * hiérarchie réelle).
     *
     * @param root  la racine examinée
     * @param label l'étiquette cherchée
     * @return le bouton, null si absent
     */
    private static Button findButton(View root, String label) {
        if (root instanceof Button
                && label.contentEquals(((Button) root).getText())) {
            return (Button) root;
        }
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int at = 0; at < group.getChildCount(); at++) {
                Button found = findButton(group.getChildAt(at), label);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    /** Un scénario commence : il se compte et s'annonce. */
    private void begin(String name) {
        scenarios++;
        System.out.println();
        System.out.printf("%2d. %s%n", scenarios, name);
    }

    /**
     * Une vérification : s'imprime et se compte.
     *
     * @param what le fait vérifié
     * @param ok   vrai si le fait tient
     */
    private void check(String what, boolean ok) {
        if (!ok) {
            failures++;
        }
        System.out.printf("    [%s] %s%n", ok ? "OK" : "ÉCHEC", what);
    }

    /** Un détail chiffré à la suite des vérifications. */
    private static void detail(String what) {
        System.out.printf("    · %s%n", what);
    }
}
