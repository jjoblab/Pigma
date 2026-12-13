# USAGE — les popups côté hôte

> Le catalogue des quarante-neuf vues vit dans
> [LES-POPUPS.md](LES-POPUPS.md), l'avis honnête (bien géré ?
> facile ?) dans [POPUPS-AVIS.md](POPUPS-AVIS.md). Ce guide dit
> l'USAGE : comment une application porteuse vit AVEC les popups
> de l'éditeur — ce qu'elle pose, ce qui s'ouvre tout seul, ce
> qu'elle ne doit jamais faire. L'intégration générale de la
> bibliothèque vit dans [INTEGRATION.md](../INTEGRATION.md).

## Le principe : l'hôte n'ouvre rien

La règle qui porte tout le système : **les popups naissent de
l'état de l'éditeur, pas d'un appel de l'hôte**. La frappe ouvre
la complétion, la sélection ouvre la barre de sélection,
l'ampoule de la gouttière ouvre les actions rapides, l'avis du
serveur ouvre sa carte. L'application porteuse ne gère NI leur
ouverture NI leur fermeture NI leur exclusion mutuelle — le
`PopupHost` de la bibliothèque porte tout cela (les rôles
`FLOATING`, `KEYBOARD`, `TYPING`, `SELECTION` : une popup par
rôle, les autres se rangent seules, aucune popup fantôme).

Ce que l'hôte pose se compte sur les doigts d'une main — et c'est
précisément le contrat : peu de points d'accroche, tout le reste
vit dans la bibliothèque.

## Ce qui s'ouvre tout seul (et pourquoi)

| Le geste | La popup | Le rôle |
| --- | --- | --- |
| la frappe au clavier | la carte de complétion | `TYPING` |
| la parenthèse ouvrante | la carte d'aide de signature | `TYPING` |
| un appui long sur la sélection | la barre de sélection | `SELECTION` |
| le tap sur l'ampoule de la gouttière | la carte d'actions rapides | `FLOATING` |
| le tap sur la ligne ondulée | la carte du diagnostic | `FLOATING` |
| le connecteur branché (LSP) | les cartes du serveur (problèmes, structure, aller-à…) | `FLOATING` |

Aucune de ces lignes ne demande un appel de l'hôte : elles suivent
l'état de la vue et les fournisseurs branchés (le langage, le
serveur de langage, l'IA). L'hôte qui ne branche AUCUN serveur
n'a quand même les popups du tampon : complétion lexicale,
sélection, recherche, actions rapides.

## Les points d'accroche (dans l'ordre où on les pose)

### 1. Le style — `PopupStyle`

La bibliothèque pose un style sobre par défaut ; l'hôte pose le
sien quand sa charte l'exige. Tout se règle par le constructeur —
le sample de ce dépôt (`sample/…/EditorHost.java`) le fait en six
lignes :

```java
editor.serverMenus().setPopupStyle(PopupStyle.builder()
        .backgroundArgb(0xD9F6F8FA)
        .borderArgb(0xA8B5B5B5)
        .cornerRadiusDp(20)
        .minCardWidthDp(400)
        .maxCardWidthDp(500)
        .build());
```

Le constructeur porte la couleur de fond, la bordure, l'accent,
les couleurs de texte (courant, secondaire, indice, erreur,
avertissement, ampoule), les tailles de texte, la hauteur des
rangées et des têtes, le rayon des coins, les largeurs de carte.
Le style posé s'applique aux popups déjà nées ET à celles qui
naîtront (une popup qui apparaît après le changement reçoit le
style courant — l'hôte n'a pas à retenir quoi que ce soit).

### 2. Les chaînes — `PopupStrings`

Chaque libellé des popups vit dans `PopupStrings` (aucune chaîne
codée en dur dans la bibliothèque). L'hôte traduit ou renomme
sans toucher au code :

```java
editor.serverMenus().setPopupStrings(PopupStrings.builder()
        .structure("Structure")
        .gotoBarInvite("Aller à la ligne")
        .searchRow("Chercher")
        .build());
```

Le constructeur porte une centaine de libellés (les familles de
cartes, les invitations des barres, les mots des rangées) — le
guide complet vit dans la javadoc de `PopupStrings`.

Sans appel, les libellés par défaut (français) vivent déjà —
l'hôte ne pose que les chaînes qui diffèrent.

### 3. Les actions rapides de l'hôte — `setQuickActionProvider`

L'ampoule de la gouttière ouvre les actions rapides : celles du
serveur s'y ajoutent seules, celles de l'HÔTE s'y posent par un
fournisseur — une liste d'entrées (libellé, intention, glyphe),
rendue par ligne et colonne du curseur :

```java
editor.setQuickActionProvider((line, column) -> List.of(
        new QuickActionCard.Entry("Insérer la date du jour",
                () -> editor.insertAtCaret(
                        java.time.LocalDate.now().toString()),
                QuickActionCard.Glyph.CALENDAR),
        new QuickActionCard.Entry("Ouvrir la recherche",
                editor::toggleSearchPopup,
                QuickActionCard.Glyph.SEARCH)));
```

Le retour `List.of()` (aucune action) est honnête : l'ampoule de
cette ligne n'ouvre que les actions du serveur.

### 4. Les déclencheurs de menu — `toggleSearchPopup` / `toggleGotoPopup`

Deux popups seulement s'ouvrent aussi PAR l'hôte : la recherche
et l'aller-à — parce qu'un menu d'application veut bien les
proposer. `editor.toggleSearchPopup()` ouvre ou referme la barre
(selon son état) ; idem `toggleGotoPopup()`. C'est le SEUL endroit
où l'hôte touche l'ouverture — et c'est un interrupteur, pas une
gestion de vie.

## Le contrat clavier — la promesse la plus dure

AUCUNE popup ne prend le focus. L'éditeur garde le clavier, le
curseur de champ des popups est dessiné à la main (`FieldCaret`),
la frappe continue d'aller au tampon pendant que la complétion
vit. Pour l'hôte cela veut dire : jamais de conflit avec l'IME,
jamais de jeton de fenêtre à gérer, jamais de clavier qui
disparaît quand une carte s'ouvre. C'est le contrat
`KeyboardCard`, porté par toutes les popups de saisie.

## L'accessibilité — les rangées se disent

Les listes des popups s'exposent au service de lecture en nœuds
virtuels (`VirtualRows`) : le talkback lit la rangée, pas le
pixel. L'hôte n'a rien à poser — poser ses propres chaînes (le
point 2) rend l'annonce à sa langue.

## Ce que l'hôte ne doit JAMAIS faire

- **Ne jamais fermer une popup lui-même.** L'exclusion mutuelle,
  la fermeture au geste extérieur, la salve d'animations — tout
  vit dans le `PopupHost`. Un hôte qui viderait la pile lui-même
  recréerait le popup fantôme (le défaut d'avant la refonte D-P4).
- **Ne jamais retenir une référence de popup** pour la rouvrir :
  les vues naissent et meurent avec l'état. Le style et les
  chaînes (les points 1 et 2) survivent, eux, à tout.
- **Ne pas piloter la complétion à la main.** Le serveur de
  complétion (lexical seul, ou LSP branché, ou les deux) décide
  des rangées ; l'hôte branche ses fournisseurs de langage et
  c'est tout.

## Le réglage fin (rare)

L'anti-rebond du texte fantôme (le gris de complétion) se règle :
`editor.setGhostTimeoutMs(…)`. Tout le reste du comportement
(délais d'ouverture, animation, exclusion) vit dans la
bibliothèque — un besoin de réglage nouveau est une demande à
faire au dépôt, pas un contournement à écrire côté hôte.
