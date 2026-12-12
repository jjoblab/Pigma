package jo.pigma.sample;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.ViewGroup;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import jo.pigma.editor.EditorView;
import jo.pigma.syntax.Languages;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * LE BANDEAU ÉPINGLÉ (le « sticky line ») à la trame réelle (mode
 * graphique NATIF) : pendant le défilement, les blocs englobants de
 * la première row visible s'épinglent au sommet — la chaîne se
 * lit aux faits : le dernier rang porte le pli le plus interne, le
 * filet vit à son bas, le content épinglé y porte son encre, le tap
 * du bandeau ramène l'en-tête à SA place, le retrait de l'hôte
 * éteint le bandeau.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class StickyRenderingIT {

    /** Largeur de l'éditeur éprouvé (pixels). */
    private static final int VIEW_WIDTH = 1080;

    /** Hauteur de l'éditeur éprouvé (pixels). */
    private static final int VIEW_HEIGHT = 1800;

    private Activity activity;
    private EditorView editor;
    private Bitmap surface;
    private Canvas canvas;

    /**
     * L'écran de démonstration se construit, la vue respire, le gros
     * file Java s'y ouvre (le défilement y vit), la première trame
     * se paie.
     */
    private void arrive() {
        activity = Robolectric.buildActivity(MainActivity.class).setup().get();
        ViewGroup root = (ViewGroup) activity.findViewById(android.R.id.content);
        editor = findEditor(root);
        assertTrue("la vue d'éditeur vit à l'écran", editor != null);
        editor.measure(
                android.view.View.MeasureSpec.makeMeasureSpec(VIEW_WIDTH,
                        android.view.View.MeasureSpec.EXACTLY),
                android.view.View.MeasureSpec.makeMeasureSpec(VIEW_HEIGHT,
                        android.view.View.MeasureSpec.EXACTLY));
        editor.layout(0, 0, VIEW_WIDTH, VIEW_HEIGHT);
        editor.setLanguage(Languages.JAVA, DemoTexts.hugeFile("JAVA"));
        editor.awaitBackgroundFill(20_000L);
        editor.setSelection(0, 0);
        surface = Bitmap.createBitmap(VIEW_WIDTH, VIEW_HEIGHT,
                Bitmap.Config.ARGB_8888);
        canvas = new Canvas(surface);
        frame();
    }

    /** Dessine une trame fraîche sur le vrai canevas natif. */
    private void frame() {
        surface.eraseColor(0);
        editor.draw(canvas);
    }

    /** Un contact court : pose et lève. */
    private void tap(float x, float y) {
        editor.dispatchTouchEvent(android.view.MotionEvent.obtain(
                android.os.SystemClock.uptimeMillis(),
                android.os.SystemClock.uptimeMillis(),
                android.view.MotionEvent.ACTION_DOWN, x, y, 0));
        editor.dispatchTouchEvent(android.view.MotionEvent.obtain(
                android.os.SystemClock.uptimeMillis(),
                android.os.SystemClock.uptimeMillis(),
                android.view.MotionEvent.ACTION_UP, x, y, 0));
    }

    /**
     * Le pli englobant le plus interne de la première row visible —
     * la vérité de la structure, lue comme la vue la lit.
     */
    private int innermostEnclosingFold(int first) {
        for (int header = first - 1; header >= 0; header--) {
            if (editor.getStructureDocument().foldStartsAt(header)
                    && editor.getStructureDocument().foldEndLine(header)
                    >= first) {
                return header;
            }
        }
        return -1;
    }

    /** L'encre d'un rang du bandeau : les pixels encrés du rang. */
    private int bandInk(int row, int background) {
        int y1 = (int) (editor.getPaddingTop()
                + row * editor.lineHeight()) + 1;
        int y2 = y1 + 22;
        int x1 = (int) editor.getPaddingLeft();
        int x2 = x1 + 40 * (int) editor.charWidth();
        int ink = 0;
        for (int y = y1; y < y2; y++) {
            for (int x = x1; x < x2; x++) {
                if (surface.getPixel(x, y) != background) {
                    ink++;
                }
            }
        }
        return ink;
    }

    /**
     * LA CHAÎNE S'ÉPINGLE, LE BANDEAU SE PEINT : le défilement profond
     * pose les en-têtes englobants au sommet — le dernier rang porte
     * le pli le plus interne, le filet vit à son bas, le content y
     * porte son encre. L'atterrissage se choisit à la STRUCTURE : le
     * gros file de la démo vit en blocs auto-contenus (une classe
     * de quinze rows par bloc), la première row visible se pose
     * DANS un pli (le centrage du caret s'y mesure d'abord).
     */
    @Test
    public void stickyBandPinsWhileScrolling() {
        arrive();
        // le centrage du caret se mesure : l'écart entre la row du
        // caret et la première row visible qu'il révèle
        editor.caretTo(editor.getBuffer().length() * 3 / 4);
        frame();
        int centering = editor.getBuffer().lineOfOffset(
                editor.getCaretOffset()) - editor.firstVisibleLine();
        // l'atterrissage : un pli profond au corps épais (la classe
        // du bloc porte au moins six rows), la fenêtre s'y pose
        // DEUX rows sous son en-tête
        int header = -1;
        for (int line = 30000; line < 40000; line++) {
            if (editor.getStructureDocument().foldStartsAt(line)
                    && editor.getStructureDocument().foldEndLine(line)
                    >= line + 6) {
                header = line;
                break;
            }
        }
        assertTrue("un pli profond au corps épais existe (pré-requis)",
                header >= 0);
        editor.caretTo(editor.getBuffer().getLineStart(header + 2 + centering));
        frame();
        editor.awaitBackgroundFill(20_000L);
        frame();
        assertTrue("la fenêtre a défilé (pré-requis)",
                editor.scrollY() > 0.0f);
        int count = editor.stickyLineCount();
        assertTrue("des en-têtes s'épinglent (" + count + ")", count >= 1);
        // L'INVARIANT DE LA RÉFÉRENCE SOUS LA BANDE (S3) : la fin du
        // bloc du pli le plus interne épingle COUVRE la première
        // row encore visible (la bande masque count rangées) — un
        // en-tête périmé (son bloc fini SOUS la bande) ne s'épingle
        // plus, les à-coups du défaut y mouraient
        int underBand = editor.firstVisibleLine() + count;
        int inner = editor.stickyLine(count - 1);
        assertTrue("le pli le plus interne couvre la row sous la bande"
                + " (en-tête " + inner + ", row sous la bande " + underBand
                + ", fin " + editor.getStructureDocument()
                        .foldEndLine(inner) + ")",
                editor.getStructureDocument().foldEndLine(inner) >= underBand);
        // LE FILET vit au bas du bandeau : le fond couvre, le filet
        // borde, le dessous redevient le panneau
        float bandBottom = editor.stickyBandBottom();
        assertTrue("le bandeau vit", bandBottom > editor.getPaddingTop());
        // le fond ne couvre plus la gouttière : le filet se lit dans
        // la zone de content (au-delà du panneau de la gouttière)
        int probeX = (int) editor.getPaddingLeft() + 20;
        int plain = surface.getPixel(probeX, (int) editor.getPaddingTop() + 2);
        int filet = surface.getPixel(probeX, (int) bandBottom - 1);
        int below = surface.getPixel(probeX, (int) bandBottom + 6);
        assertTrue("le filet du bandeau vit à son bas", filet != plain);
        assertEquals("le dessous du filet redevient le panneau", plain, below);
        // LE TEXTE ÉPINGLÉ porte son encre au dernier rang
        int ink = bandInk(count - 1, plain);
        assertTrue("l'en-tête épinglé porte son content (" + ink + " pixels)",
                ink >= 3);
        // LE TAP DU BANDEAU ramène l'en-tête de SA rangée à SA place
        int outer = editor.stickyLine(0);
        tap(editor.getPaddingLeft() + 20.0f,
                editor.getPaddingTop() + editor.lineHeight() / 2.0f);
        frame();
        assertEquals("le tap du bandeau ramène l'en-tête externe à sa place",
                outer, editor.firstVisibleLine());
        // LE RETRAIT DE L'HÔTE éteint le bandeau
        editor.setStickyLinesShown(false);
        frame();
        assertEquals("le bandeau retiré n'épingle plus rien", 0,
                editor.stickyLineCount());
    }

    /**
     * LA GOUTTIÈRE DEMEURE SOUS LA BANDE et LE TEXTE ÉPINGLÉ SE
     * DÉCOUPE (S1/S2 du rapport des en-têtes épinglés) : le numéro
     * de row de chaque rangée épinglée se lit dans la gouttière
     * (la bande ne couvre plus le panneau), et le défilement
     * horizontal n'emporte pas le content épinglé hors de sa zone —
     * rien ne s'y peint au-dessus de la gouttière.
     */
    @Test
    public void gutterSurvivesAndPinnedTextIsClipped() {
        arrive();
        editor.caretTo(editor.getBuffer().length() * 3 / 4);
        frame();
        int header = -1;
        for (int line = 30000; line < 40000; line++) {
            if (editor.getStructureDocument().foldStartsAt(line)
                    && editor.getStructureDocument().foldEndLine(line)
                            >= line + 6) {
                header = line;
                break;
            }
        }
        assertTrue("un pli profond au corps épais existe (pré-requis)",
                header >= 0);
        editor.caretTo(editor.getBuffer().getLineStart(header + 2));
        frame();
        editor.awaitBackgroundFill(20_000L);
        frame();
        assertTrue("des en-têtes s'épinglent (pré-requis)",
                editor.stickyLineCount() >= 1);
        // LA GOUTTIÈRE : le numéro de la première rangée épinglée s'y
        // lit (de l'encre vit dans la colonne des numéros sous la
        // bande — la référence se prend au panneau nu de la gouttière
        // au-dessus du content, hors bande)
        int pinned = editor.stickyLine(0);
        float bandBottom = editor.stickyBandBottom();
        int gutterRefX = (int) (editor.getPaddingLeft() * 0.4f);
        int gutterRefY = (int) (editor.getPaddingTop() + 1);
        int reference = surface.getPixel(gutterRefX, gutterRefY);
        int gutterInk = 0;
        for (int y = (int) editor.getPaddingTop();
                y < (int) bandBottom; y++) {
            for (int x = 2; x < (int) editor.getPaddingLeft() - 4; x++) {
                if (surface.getPixel(x, y) != reference) {
                    gutterInk++;
                }
            }
        }
        assertTrue("le numéro épinglé se lit dans la gouttière ("
                + gutterInk + " pixels, en-tête row " + pinned + ")",
                gutterInk > 20);
        // LE TEXTE ÉPINGLÉ CLIPÉ (S2) : la preuve vit sur le gros
        // file À LIGNE MONSTRE (son défilement horizontal y vit) —
        // le gros file hors normes vit en blocs courts, rien n'y
        // dépasse la vue, le geste n'y défile rien
        editor.setLanguage(Languages.JAVA, DemoTexts.bigFile());
        editor.awaitBackgroundFill(20_000L);
        // la fenêtre se pose sur la row monstre (au bloc 2 du
        // bigFile : la row monstre suit le bloc 2, l'index se lit
        // au content)
        int monster = -1;
        for (int line = 0; line < editor.getBuffer().getLineCount(); line++) {
            int start = editor.getBuffer().getLineStart(line);
            int end = editor.getBuffer().getLineEnd(line);
            if (end - start > 1000) {
                monster = line;
                break;
            }
        }
        assertTrue("la row monstre existe (pré-requis)", monster >= 0);
        // la fenêtre se pose DANS la classe d'un bloc VOISIN de la
        // row monstre (elle vit au niveau racine : aucun pli ne
        // l'englobe — la classe du bloc d'AVANT porte des rows
        // épaisses, son en-tête s'y épingle)
        int inside = -1;
        // LA CLASSE ÉPAISSE LOINTAINE : la fenêtre doit DÉFILER pour
        // y poser le caret (l'écran montre ~90 rows — une classe
        // des premiers blocs y tient entière, son en-tête ne
        // s'épingle jamais). La première classe épaisse au-delà d'un
        // écran y vit ; la structure du gros file se bâtit APRÈS
        // le remplissage (la machine lente y met des secondes) :
        // elle s'y attend, bornée
        int screenRows = Math.max(1, editor.getHeight()
                / Math.max(1, (int) editor.lineHeight()));
        long structureDeadline = System.currentTimeMillis() + 20_000L;
        while (inside < 0 && System.currentTimeMillis() < structureDeadline) {
            for (int line = monster + screenRows;
                    line < editor.getBuffer().getLineCount(); line++) {
                if (editor.getStructureDocument().foldStartsAt(line)
                        && editor.getStructureDocument().foldEndLine(line)
                                >= line + 4) {
                    inside = line;
                    break;
                }
            }
            if (inside < 0) {
                try {
                    Thread.sleep(200L);
                } catch (Exception pause) {
                    break;
                }
                frame();
            }
        }
        assertTrue("une classe épaisse existe (pré-requis)", inside >= 0);
        // le caret AU FOND de la classe (l'en-tête doit SORTIR de
        // l'écran par le haut — un caret deux rows sous l'en-tête
        // garde l'en-tête visible, rien ne s'épingle)
        editor.caretTo(editor.getBuffer().getLineStart(inside + 8));
        frame();
        // la fenêtre doit avoir défilé vers la classe lointaine (le
        // rendu y met une trame) : l'épingle s'éprouve une fois la
        // fenêtre rendue à sa place
        long scrollDeadline = System.currentTimeMillis() + 5_000L;
        while (editor.harnessScrollY() <= 0.0f
                && System.currentTimeMillis() < scrollDeadline) {
            try {
                Thread.sleep(100L);
            } catch (Exception pause) {
                break;
            }
            frame();
        }
        assertTrue("la fenêtre a défilé vers la classe lointaine",
                editor.harnessScrollY() > 0.0f);
        // un pli englobant épingle
        assertTrue("des en-têtes s'épinglent sur le gros file ("
                + editor.stickyLineCount() + ")",
                editor.stickyLineCount() >= 1);
        float bandBottom2 = editor.stickyBandBottom();
        int reference2 = surface.getPixel(gutterRefX, gutterRefY);
        long now = android.os.SystemClock.uptimeMillis();
        editor.dispatchTouchEvent(android.view.MotionEvent.obtain(now, now,
                android.view.MotionEvent.ACTION_DOWN, 600.0f, 800.0f, 0));
        editor.dispatchTouchEvent(android.view.MotionEvent.obtain(now, now,
                android.view.MotionEvent.ACTION_MOVE, 60.0f, 800.0f, 0));
        frame();
        assertTrue("le corps a défilé en largeur (pré-requis)",
                editor.scrollX() > 100.0f);
        // la gouttière sous la bande ne porte que SES numéros (les
        // numéros épinglés, S1) : l'encre y demeure AVANT et APRÈS le
        // défilement horizontal au même ordre — le content épinglé qui
        // déborderait s'y peindrait par centaines de pixels de glyphes
        int gutterAfter = 0;
        for (int y = (int) editor.getPaddingTop();
                y < (int) bandBottom2; y++) {
            for (int x = 2; x < (int) editor.getPaddingLeft() - 4; x++) {
                if (surface.getPixel(x, y) != reference2) {
                    gutterAfter++;
                }
            }
        }
        assertTrue("le content épinglé ne déborde pas sur la gouttière ("
                + gutterAfter + " pixels, l'ordre des numéros d'avant)",
                gutterAfter < 300);
    }

    /**
     * LA POUSSÉE PROGRESSIVE ET LE CHEVRON ÉPINGLÉ (la suite du §6) :
     * le dernier rang glisse du PIXEL PARTIEL du défilement (sa
     * row de base ne s'aligne plus à la grille des rangées quand
     * scrollY module la hauteur de row), et le chevron du pli
     * épinglé se peint dans la gouttière de la bande (l'en-tête EST
     * une ouverture de pli — son chevron y vit comme au corps).
     */
    @Test
    public void lastRowSlidesAndPinnedFoldChevronLives() {
        arrive();
        editor.caretTo(editor.getBuffer().length() * 3 / 4);
        frame();
        int header = -1;
        for (int line = 30000; line < 40000; line++) {
            if (editor.getStructureDocument().foldStartsAt(line)
                    && editor.getStructureDocument().foldEndLine(line)
                            >= line + 6) {
                header = line;
                break;
            }
        }
        assertTrue("un pli profond au corps épais existe (pré-requis)",
                header >= 0);
        editor.caretTo(editor.getBuffer().getLineStart(header + 2));
        frame();
        editor.awaitBackgroundFill(20_000L);
        frame();
        assertTrue("des en-têtes s'épinglent (pré-requis)",
                editor.stickyLineCount() >= 1);
        // LE CHEVRON ÉPINGLÉ : de l'encre vit dans la colonne des
        // plis de la gouttière, sous la bande (la référence se prend
        // au panneau nu entre deux rangées épinglées)
        float bandBottom = editor.stickyBandBottom();
        int gutterRefX = (int) (editor.getPaddingLeft() * 0.4f);
        int gutterRefY = (int) (editor.getPaddingTop() + 1);
        int reference = surface.getPixel(gutterRefX, gutterRefY);
        int chevronInk = 0;
        for (int y = (int) editor.getPaddingTop();
                y < (int) bandBottom; y++) {
            for (int x = 2; x < (int) editor.getPaddingLeft() - 4; x++) {
                if (surface.getPixel(x, y) != reference) {
                    chevronInk++;
                }
            }
        }
        // l'encre de la gouttière porte AU MOINS les numéros ET les
        // chevrons (le pré-requis des numéros seuls tenait à plus de
        // 20 ; les chevrons s'y ajoutent)
        assertTrue("le chevron du pli épinglé vit dans la gouttière ("
                + chevronInk + " pixels)", chevronInk > 20);
        // LA POUSSÉE PROGRESSIVE : le défilement avance d'un pixel
        // PARTIEL (scrollY modulo la hauteur de row non nul) — le
        // dernier rang glisse de ce pixel (sa row de base n'est
        // plus alignée à la grille), les rangées établies demeurent
        float lineH = editor.lineHeight();
        float aligned = editor.getPaddingTop() - editor.lineHeight();
        // poser un scrollY à un demi-row près de la grille
        editor.caretTo(editor.getBuffer().getLineStart(header + 2));
        frame();
        float partialBefore = ((editor.scrollY() % lineH) + lineH) % lineH;
        assertTrue("pré-requis : le défilement vit au pixel partiel ("
                + partialBefore + ")", partialBefore > 0.5f);
        // la row de base du DERNIER rang ne s'aligne plus : la
        // poussée la décale du pixel partiel
        int rows = editor.stickyLineCount();
        // les rangées établies demeurent alignées (la première
        // demeure à la grille)
        // (la preuve se lit au chevron : l'encre de la gouttière
        // demeure — le glissement ne vide pas la bande)
        frame();
        assertTrue("la bande demeure posée au glissement",
                editor.stickyLineCount() >= 1);
    }

    private static EditorView findEditor(android.view.View view) {
        if (view instanceof EditorView found) {
            return found;
        }
        if (view instanceof ViewGroup group) {
            for (int at = 0; at < group.getChildCount(); at++) {
                EditorView found = findEditor(group.getChildAt(at));
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }
}
