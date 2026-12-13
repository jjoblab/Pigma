package jo.pigma.editor.input;

import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.BaseInputConnection;
import android.view.inputmethod.ExtractedText;
import android.view.inputmethod.ExtractedTextRequest;

import jo.pigma.editor.input.SmartEdit.Replacement;

/**
 * Connexion IME (le paquet input, l'arborescence du prompt) : chaque
 * retour du clavier est une transaction, donc une unité d'annulation.
 * La zone de composition est remplacée à chaque mise à jour de l'IME
 * puis validée telle quelle au commit.
 *
 * <p>La vue n'est ici que par le contrat ({@link EditorContract}) —
 * jamais par ses membres.</p>
 */
public final class EditorInputConnection extends BaseInputConnection {

    /** Le plafond du texte EXTRAIT (le mode extrait des claviers en
     * paysage — la référence y borne l'IPC : jamais le document
     * entier ne voyage par la borne de liaison). */
    private static final int EXTRACT_CAP = 64_000;

    private final EditorContract editor;

    /**
     * Une connexion neuve.
     *
     * @param target la vue cible (le port du clavier)
     * @param contract le contrat interne de l'éditeur
     */
    public EditorInputConnection(View target, EditorContract contract) {
        super(target, false);
        editor = contract;
    }

    @Override
    public boolean commitText(CharSequence text, int newCursorPosition) {
        int start = editor.composingStart() >= 0 ? editor.composingStart()
                : editor.hasSelection() ? editor.selectionStart() : editor.caret();
        int end = editor.composingEnd() >= 0 ? editor.composingEnd()
                : editor.hasSelection() ? editor.selectionEnd() : editor.caret();
        // L'ÉDITION INTELLIGENTE (la refonte du clignotement, la recette de la
        // référence) : la frappe d'UN caractère, au caret, hors
        // composition et hors sélection — la paire se ferme (« ( »
        // pose « () »), le fermant déjà présent se SAUTE, la citation
        // s'apparie ; le verdict nul laisse la frappe ordinaire
        if (editor.composingStart() < 0 && !editor.hasSelection()
                && text != null && text.length() == 1
                && start == end) {
            Replacement verdict = SmartEdit.onChar(editor.document(),
                    start, text.charAt(0));
            if (verdict != null) {
                return playVerdict(verdict);
            }
        }
        // LA FRAPPE CAPTÉE PAR UNE CARTE NE BOUGE PAS LE CURSEUR DU
        // DOCUMENT : le texte tapé dans une carte à champ (recherche,
        // renommage, instruction de l'assistant) ne touche jamais le
        // tampon — la position du clavier ne doit pas suivre des
        // caractères que le document n'a pas reçus (le terrain du
        // harnais : le caret glissait de la longueur tapée à chaque
        // frappe dans la carte de renommage, le vol partait alors
        // d'un autre mot)
        int revisionBefore = editor.documentRevision();
        editor.applyEdit(start, end, text);
        if (editor.documentRevision() != revisionBefore) {
            // LA POSITION DU CLAVIER SE JOUE : le protocole y
            // dit — positif : relative à la FIN du texte committé ; négatif ou
            // nul : relative à son DÉBUT (l'éditeur l'ignorait : le caret
            // tombait toujours en fin de texte)
            positionCaret(start, text == null ? 0 : text.length(),
                    newCursorPosition);
            // la complétion ne naît que d'une VRAIE saisie (T1) : le
            // commit du clavier l'arme — le texte capturé par une carte
            // n'est pas une saisie du document
            editor.armTyping();
        }
        editor.clearComposing();
        return true;
    }

    /**
     * LA POSITION DU CLAVIER : le protocole InputConnection y dit
     * « positif : depuis la fin du texte posé ; négatif ou nul : depuis
     * son début » — le caret s'y calle à la position demandée.
     */
    private void positionCaret(int insertStart, int insertedLength,
            int newCursorPosition) {
        if (newCursorPosition == 0) {
            // la position neutre : la fin du texte posé (le geste
            // ordinaire — le comportement d'avant)
            return;
        }
        int caret = newCursorPosition > 0
                ? insertStart + insertedLength + newCursorPosition - 1
                : insertStart + newCursorPosition;
        int clamped = Math.max(0, Math.min(caret, editor.length()));
        editor.setSelection(clamped, clamped);
    }

    /**
     * LE VERDICT SE JOUE : la plage se remplace (une unité d'annulation),
     * le curseur se pose À SA position — l'auto-closing le laisse ENTRE
     * les deux signes, jamais au bout ; le verdict au texte vide ne
     * touche pas au tampon (le saut du fermant), seul le curseur bouge.
     *
     * @param verdict le verdict de l'édition intelligente
     * @return vrai (la frappe est servie)
     */
    private boolean playVerdict(Replacement verdict) {
        if (verdict.text().isEmpty() && verdict.start() == verdict.end()) {
            // le saut du fermant déjà présent : le curseur avance d'une
            // case, le tampon ne bouge pas
            editor.moveCaret(1);
            editor.armTyping();
            return true;
        }
        editor.applyEdit(verdict.start(), verdict.end(), verdict.text());
        editor.setSelection(verdict.caret(), verdict.caret());
        editor.clearComposing();
        editor.armTyping();
        return true;
    }

    @Override
    public boolean setComposingText(CharSequence text, int newCursorPosition) {
        int start = editor.composingStart() >= 0 ? editor.composingStart()
                : editor.caret();
        int end = editor.composingEnd() >= 0 ? editor.composingEnd()
                : editor.caret();
        editor.applyEdit(start, end, text);
        editor.setComposing(start,
                Math.min(start + text.length(), editor.length()));
        // LA POSITION DU CLAVIER : la même règle que le
        // commit — le caret suit la position demandée (la fin de la
        // composition reste le défaut du zéro)
        positionCaret(start, text.length(), newCursorPosition);
        // la composition EST une saisie (T1) : la carte y naît aussi
        editor.armTyping();
        return true;
    }

    @Override
    public boolean deleteSurroundingText(int leftLength, int rightLength) {
        // LA PAIRE VIDE S'EFFACE ENTIÈRE (la refonte du clignotement) : le retour
        // arrière d'un caractère sur « (|) » retire l'ouvrant ET son
        // fermant auto-posé — la même unité d'annulation
        if (leftLength == 1 && rightLength == 0
                && editor.composingStart() < 0 && !editor.hasSelection()) {
            Replacement verdict = SmartEdit.onBackspace(
                    editor.document(), editor.caret());
            if (verdict != null) {
                editor.applyEdit(verdict.start(), verdict.end(),
                        verdict.text());
                editor.setSelection(verdict.caret(), verdict.caret());
                editor.armTyping();
                return true;
            }
        }
        editor.deleteAround(leftLength, rightLength);
        // la suppression est une saisie (T1) : le préfixe qui
        // raccourcit peut rouvrir la carte
        editor.armTyping();
        return true;
    }

    @Override
    public boolean finishComposingText() {
        editor.clearComposing();
        return true;
    }

    /**
     * LE BATCH D'ANNULATION (la facture IME de la
     * référence : sora y regroupe la composition en MultiAction
     * atomique — sora Content.java:696-715, UndoManager.java:267-286) :
     * la composition entière d'un clavier vaut UNE unité d'annulation.
     * Le terrain : « l'IME n'est pas aussi bien géré que Sora editor »
     * — l'annulation d'un mot composé y défaisait LETTRE PAR LETTRE.
     */
    @Override
    public boolean beginBatchEdit() {
        editor.beginBatch();
        return true;
    }

    @Override
    public boolean endBatchEdit() {
        try {
            editor.endBatch();
        } catch (RuntimeException failure) {
            // l'échec de l'engagement groupé ne remonte jamais au clavier
            // — la transaction y est roulée en arrière par la pile
            android.util.Log.w("PigmaEditor",
                    "le batch d'annulation s'engage en échec : " + failure);
        }
        return true;
    }

    /**
     * LE TEXTE EXTRAIT : le mode extrait des claviers en
     * paysage y lit le contenu (Gboard y montre le texte autour) —
     * borné au plafond de l'IPC, jamais le document entier ne voyage
     * (la borne de liaison ne porte pas un hors normes).
     */
    @Override
    public ExtractedText getExtractedText(ExtractedTextRequest request,
            int flags) {
        ExtractedText extracted = new ExtractedText();
        int length = editor.length();
        int cap = request != null && request.hintMaxChars > 0
                ? Math.min(request.hintMaxChars, EXTRACT_CAP) : EXTRACT_CAP;
        int caret = Math.max(0, Math.min(editor.caret(), length));
        // le document court part ENTIER ; le long s'y fenêtre autour du
        // caret (la borne ne porte jamais un hors normes)
        int from = 0;
        int to = length;
        if (length > cap) {
            from = Math.max(0, caret - cap / 2);
            to = Math.min(length, from + cap);
            from = Math.max(0, to - cap);
        }
        extracted.text = editor.textBetween(from, to);
        extracted.partialStartOffset = 0;
        extracted.partialEndOffset = 0;
        extracted.startOffset = from;
        extracted.selectionStart = Math.max(from,
                Math.min(caret, to));
        extracted.selectionEnd = extracted.selectionStart;
        extracted.flags = 0;
        return extracted;
    }

    /**
     * Les claviers qui passent par les événements (Suppr, Entrée,
     * flèches) : le mode factice de la classe de base les perdrait —
     * la connexion traduit, le clavier ne peut pas être muet.
     */
    @Override
    public boolean sendKeyEvent(KeyEvent event) {
        if (event.getAction() == KeyEvent.ACTION_DOWN) {
            switch (event.getKeyCode()) {
                case KeyEvent.KEYCODE_DEL:
                    // LA CARTE OUVERTE PREND LE RETOUR ARRIÈRE AVANT LA
                    // PAIRE INTELLIGENTE (les chiffres de l'aller-à
                    // s'y effacent — le verdict, lui, déplacerait le
                    // curseur derrière une édition déjà servie)
                    if (editor.backspaceTaken()) {
                        return true;
                    }
                    return smartBackspace();
                case KeyEvent.KEYCODE_FORWARD_DEL:
                    editor.deleteAround(0, 1);
                    // la Suppression avant est une saisie (T1)
                    editor.armTyping();
                    return true;
                case KeyEvent.KEYCODE_ENTER:
                case KeyEvent.KEYCODE_NUMPAD_ENTER:
                    // la composition se clôt D'ABORD (le défaut du
                    // terrain : l'Entrée d'un clavier par événements
                    // laissait le texte composé fantôme derrière le
                    // saut de ligne — l'IME croyait sa composition
                    // vivante)
                    editor.clearComposing();
                    // LA CARTE OUVERTE PREND LA VALIDATION AVANT
                    // L'INDENTATION INTELLIGENTE (l'aller-à se valide,
                    // le saut de ligne ne se pose jamais dans le
                    // tampon derrière une carte vivante — le verdict,
                    // lui, posait le curseur après le saut qu'il
                    // croyait avoir écrit)
                    if (editor.enterTaken()) {
                        return true;
                    }
                    return smartEnter();
                case KeyEvent.KEYCODE_DPAD_LEFT:
                    editor.moveCaret(-1);
                    return true;
                case KeyEvent.KEYCODE_DPAD_RIGHT:
                    editor.moveCaret(1);
                    return true;
                case KeyEvent.KEYCODE_DPAD_UP:
                    editor.moveCaretVertically(-1);
                    return true;
                case KeyEvent.KEYCODE_DPAD_DOWN:
                    editor.moveCaretVertically(1);
                    return true;
                case KeyEvent.KEYCODE_TAB:
                    // LE FANTÔME SE POSE (B4) : la touche TAB accepte la
                    // proposition entière au caret (rien ne vivait : la
                    // touche reprend sa vie d'avant)
                    if (editor.acceptGhostText()) {
                        return true;
                    }
                    break;
                default:
                    break;
            }
        }
        return super.sendKeyEvent(event);
    }

    /**
     * La touche action du clavier (Entrée) : un saut de ligne —
     * l'éditeur ne déclare pas d'action spéciale. La composition en
     * cours se clôt d'abord (le même fantôme que l'Entrée par
     * événements s'y posait).
     */
    @Override
    public boolean performEditorAction(int actionCode) {
        editor.clearComposing();
        // LA CARTE OUVERTE PREND LA VALIDATION d'abord (la touche
        // d'action du clavier — même facture que l'Entrée par
        // événement)
        if (editor.enterTaken()) {
            return true;
        }
        return smartEnter();
    }

    /**
     * LE RETOUR ARRIÈRE INTELLIGENT : la paire vide (« (|) ») s'efface
     * ENTIÈRE — l'ouvrant et son fermant auto-posé se retirent d'une
     * même unité d'annulation ; sans paire, la suppression ordinaire
     * d'un caractère.
     *
     * @return vrai (la touche est servie)
     */
    private boolean smartBackspace() {
        if (editor.composingStart() < 0 && !editor.hasSelection()) {
            Replacement verdict = SmartEdit.onBackspace(
                    editor.document(), editor.caret());
            if (verdict != null) {
                editor.applyEdit(verdict.start(), verdict.end(),
                        verdict.text());
                editor.setSelection(verdict.caret(), verdict.caret());
                editor.armTyping();
                return true;
            }
        }
        editor.deleteAround(1, 0);
        // le Suppr est une saisie (T1)
        editor.armTyping();
        return true;
    }

    /**
     * L'ENTRÉE S'INDENTE (la refonte du clignotement — le terrain du terrain :
     * « le caret se place à la première colonne, les espaces ne sont
     * pas ajoutés ») : l'indentation de la ligne se continue, la paire
     * vide s'étale sur trois lignes, l'ouvrant ouvre son cran, le
     * fermant devant le caret s'aligne à son ouvreur — la recette de
     * la référence.
     *
     * @return vrai (l'Entrée est servie)
     */
    private boolean smartEnter() {
        if (editor.composingStart() < 0 && !editor.hasSelection()) {
            Replacement verdict = SmartEdit.onEnter(
                    editor.document(), editor.caret());
            if (verdict != null) {
                editor.applyEdit(verdict.start(), verdict.end(),
                        verdict.text());
                editor.setSelection(verdict.caret(), verdict.caret());
                editor.armTyping();
                return true;
            }
        }
        editor.applyEdit(editor.caret(), editor.caret(), "\n");
        editor.armTyping();
        return true;
    }

    /**
     * Le clavier déplace la sélection (le champ de recherche du
     * clavier, la poignée du texte sélectionné) : l'ancre et le
     * curseur suivent, la sélection vient.
     */
    @Override
    public boolean setSelection(int start, int end) {
        editor.setSelection(start, end);
        return true;
    }

    /**
     * Le texte sélectionné (le copier du clavier le demande).
     */
    @Override
    public CharSequence getSelectedText(int flags) {
        return editor.hasSelection() ? editor.selectedText() : null;
    }

    /**
     * Le texte AVANT le curseur (le pont complet du protocole) : la
     * prédiction du clavier s'y nourrit (la début de phrase, le mot
     * en cours). Sans ces lectures, un clavier qui demande le contexte
     * recevait une chaîne vide du mode factice de la classe de base —
     * ses prédictions tombaient.
     *
     * @param length le nombre de caractères demandés
     * @param flags  les drapeaux (ignorés : la zone de composition se
     *               retourne telle quelle, l'éditeur n'a pas de
     *               marqueurs de style)
     * @return le texte avant le curseur (tronqué au début du document)
     */
    @Override
    public CharSequence getTextBeforeCursor(int length, int flags) {
        int caret = editor.composingStart() >= 0
                ? editor.composingStart() : editor.caret();
        int start = Math.max(0, caret - Math.max(0, length));
        return editor.textBetween(start, caret);
    }

    /**
     * Le texte APRÈS le curseur (le pont complet du protocole).
     *
     * @param length le nombre de caractères demandés
     * @param flags  les drapeaux (ignorés)
     * @return le texte après le curseur (tronqué à la fin du document)
     */
    @Override
    public CharSequence getTextAfterCursor(int length, int flags) {
        int caret = editor.composingEnd() >= 0
                ? editor.composingEnd() : editor.caret();
        int end = Math.min(editor.length(), caret + Math.max(0, length));
        return editor.textBetween(caret, end);
    }

    /**
     * LE CLAVIER FLOTTANT SITUE LE CURSEUR (la facture
     * IME de la référence) : {@code requestCursorUpdates} y arrive —
     * le clavier flottant (Gboard détaché, le zoom du curseur de
     * Samsung) y demande la position du curseur à l'écran. Le mode
     * dit si l'écoute vit au mouvement (monitor) ou ne veut qu'un
     * relevé (immédiat) — la vue y bâtit son
     * {@link android.view.inputmethod.CursorAnchorInfo} et la rend au
     * cadre. La référence s'y contente du relevé unique
     * (EditorInputConnection.java:617-620) — le monitor y suit AUSSI,
     * l'ancre part à CHAQUE mouvement du curseur tant que le clavier
     * l'écoute.
     *
     * @param cursorUpdateMode le mode demandé (les drapeaux de
     *                         InputConnection : monitor, immédiat)
     * @return vrai (la demande se sert)
     */
    @Override
    public boolean requestCursorUpdates(int cursorUpdateMode) {
        return editor.reportCursorAnchor(cursorUpdateMode);
    }

    /**
     * La zone de composition se REPOSE (le clavier y surligne le mot
     * qu'il prédict) : l'éditeur en tenait une par ses mises à jour,
     * le clavier peut en poser une lui-même (Gboard au corrigeur
     * gestuel y passe).
     *
     * @param start le début de la zone
     * @param end   la fin de la zone
     * @return vrai (la zone se pose)
     */
    @Override
    public boolean setComposingRegion(int start, int end) {
        int from = Math.max(0, Math.min(start, end));
        int to = Math.min(editor.length(), Math.max(start, end));
        if (from >= to) {
            editor.clearComposing();
            return true;
        }
        editor.setComposing(from, to);
        return true;
    }

    /**
     * Les majuscules contextuelles (le pont complet du protocole) : la
     * classe de base ne regarde que le vrai champ d'EditText — ici le
     * tampon se lit, la phrase se devine au point précédent.
     *
     * @param reqModes les modes demandés (le clavier n'en veut qu'un à
     *                 la fois, le protocole y passe un masque)
     * @return les modes satisfaits (le masque entrant y est masqué)
     */
    @Override
    public int getCursorCapsMode(int reqModes) {
        int caret = editor.composingStart() >= 0
                ? editor.composingStart() : editor.caret();
        int scan = Math.max(0, caret - 64);
        CharSequence head = editor.textBetween(scan, caret);
        boolean sentenceStart = true;
        for (int at = head.length() - 1; at >= 0; at--) {
            char sign = head.charAt(at);
            if (sign == ' ' || sign == '\n' || sign == '\t') {
                continue;
            }
            sentenceStart = sign == '.' || sign == '!' || sign == '?'
                    || sign == ':';
            break;
        }
        if (sentenceStart) {
            return reqModes & android.text.TextUtils.CAP_MODE_SENTENCES;
        }
        boolean wordStart = true;
        for (int at = head.length() - 1; at >= 0; at--) {
            char sign = head.charAt(at);
            if (sign == ' ' || sign == '\n' || sign == '\t') {
                break;
            }
            wordStart = false;
            break;
        }
        return wordStart ? reqModes & android.text.TextUtils.CAP_MODE_WORDS : 0;
    }
}
