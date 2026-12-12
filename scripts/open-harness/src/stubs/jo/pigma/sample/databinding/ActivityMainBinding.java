package jo.pigma.sample.databinding;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.coordinatorlayout.widget.CoordinatorLayout;
import androidx.drawerlayout.widget.DrawerLayout;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.tabs.TabLayout;

import jo.pigma.editor.EditorView;

/**
 * LE BINDING DU HARNAIS (la mise en page du harnais d'ouverture) :
 * la classe générée du cadre n'existe pas au bac — l'arbre
 * équivalent au XML s'y construit à la main (le tiroir à la
 * racine, le coordinateur dedans, la colonne du contenu portant
 * l'éditeur, le statut et la rangée d'onglets ; les hôtes de
 * feuille et de menu y vivent à leur place d'origine, les
 * comportements y posés).
 */
public final class ActivityMainBinding {

    /** L'éditeur de code (la pièce maîtresse de l'arbre). */
    public final EditorView editor;

    /** La barre d'outils (le tiroir s'y ouvre). */
    public final MaterialToolbar toolbar;

    /** La rangée d'onglets de documents. */
    public final TabLayout tabLayout;

    /** La colonne du contenu (le Duo s'y insère). */
    public final LinearLayout contentColumn;

    /** La ligne d'état (le point du modifié s'y lit). */
    public final TextView status;

    /** Le coordinateur (la feuille des mesures s'y accroche). */
    public final CoordinatorLayout coordinator;

    /** Le panneau-hôte de la feuille (remplacé au contenu construit). */
    public final View sheetHost;

    /** Le panneau-hôte du menu du tiroir (remplacé au contenu construit). */
    public final View menuHost;

    /** La racine de la mise en page (le tiroir). */
    private final DrawerLayout root;

    /**
     * La mise en page se gonfle (l'arbre équivalent au XML s'y
     * construit — le harnais tient le rôle du gonfleur du cadre).
     *
     * @param inflater le gonfleur porteur du contexte
     * @return le binding, jamais null
     */
    public static ActivityMainBinding inflate(LayoutInflater inflater) {
        return new ActivityMainBinding(inflater.getContext());
    }

    /**
     * La mise en page se construit (le contexte porte l'arbre).
     *
     * @param context le contexte porteur
     */
    private ActivityMainBinding(Context context) {
        root = new DrawerLayout(context);
        coordinator = new CoordinatorLayout(context);
        root.addView(coordinator);
        toolbar = new MaterialToolbar(context);
        coordinator.addView(toolbar);
        contentColumn = new LinearLayout(context);
        coordinator.addView(contentColumn);
        editor = new EditorView(context);
        contentColumn.addView(editor);
        status = new TextView(context);
        contentColumn.addView(status);
        tabLayout = new TabLayout(context);
        contentColumn.addView(tabLayout);
        // le panneau-hôte de la feuille : enfant direct du
        // coordinateur, ses paramètres portent le comportement
        // (l'aperçu à demi-hauteur y vit, comme au XML)
        sheetHost = new View(context);
        CoordinatorLayout.LayoutParams sheetParams =
                new CoordinatorLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT);
        sheetParams.setBehavior(new BottomSheetBehavior<LinearLayout>());
        sheetHost.setLayoutParams(sheetParams);
        coordinator.addView(sheetHost);
        // le panneau-hôte du menu : enfant direct du tiroir (la
        // gravité à gauche y vit dans les paramètres du cadre)
        menuHost = new View(context);
        root.addView(menuHost);
    }

    /** La racine de la mise en page (le tiroir). */
    public View getRoot() {
        return root;
    }
}
