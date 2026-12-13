# L'avis honnête — le système des popups est-il bien géré, facile à utiliser ?

La question du propriétaire (session 23) : « est-ce que le système des
popups est bien géré et est-ce qu'il est facile à utiliser ? » La
réponse se lit dans le code, avec les chiffres et les scénarios du
harnais pour preuves — et deux réserves honnêtes.

## Bien géré : OUI — l'architecture parle

**Un seul chef d'exclusion.** `PopupHost` est LE gestionnaire : un
seul objet sait quelle popup est active, les cartes s'y inscrivent
avec un rôle (`FLOATING`, `KEYBOARD`, `TYPING`, `SELECTION`) et une
fermeture. Le défaut d'avant (D-P4 du rapport : 23 appels de
fermeture manuels, l'exclusion mutuelle codée à la main, une carte
oubliée d'une liste restait vivante et invisible — LE POPUP
FANTÔME) est mort : plus personne ne gère les popups à la main.

**Le style et les chaînes centralisés.** `PopupStyle` (le style
porté par l'hôte) et `PopupStrings` (la source unique des libellés —
D-P8 : aucune chaîne codée en dur) s'appliquent en UNE boucle par le
`PopupCoordinator` : une carte née APRÈS le style reçoit le style
courant, comme l'écriture séquentielle d'avant.

**Aucun fil d'horloge.** `PopupAnimation`, `PopupFloat` et `BadgePop`
sont purs : la vue avance les progressions à chaque trame. Le
harnais et l'appareil cadancent pareil — c'est ce qui rend les
scénarios de popups éprouvables au harnais du tout.

**Les actions définies une seule fois.** `ActionRegistry` (R-A) : la
carte d'actions rapides et l'étage Édition du débordement servent la
MÊME liste — la dérive d'avant (une action ajoutée à l'une manquait
à l'autre) est morte.

**L'accessibilité y vit.** `VirtualRows` (D-P9) : les rangées se
disent au service de lecture en nœuds virtuels.

**Le harnais l'éprouve.** Les scénarios de popups (30 à 40 du harnais
d'ouverture : la première génération, la seconde du serveur,
l'exclusion de l'hôte, les diagnostics et l'ampoule, la recherche,
l'aller-à, le clavier…) passent verts, passage après passage, avec
le reste des 52.

## Facile à utiliser : OUI côté hôte — quatre points d'accroche

L'application porteuse n'ouvre JAMAIS une popup elle-même : elles
naissent de l'état de l'éditeur (la frappe ouvre la complétion, la
sélection ouvre la barre, l'ampoule de la gouttière ouvre les
actions rapides, le diagnostic ouvre sa carte). Ce que l'hôte pose :

1. **Le style** : `PopupStyle.builder()…build()` — le sample règle
   cinq champs en six lignes (`EditorHost`, la colonne du contenu).
2. **Les chaînes** : `setPopupStrings` — optionnel, les défauts
   vivent déjà.
3. **Les actions de l'hôte** : une `List<QuickActionCard.Entry>`
   (libellé, callback, glyphe) — le sample en pose deux en cinq
   lignes.
4. **Les déclencheurs de menu** : `toggleSearchPopup()`,
   `toggleGotoPopup()` pour le câblage des menus.

Et le CONTRAT CLAVIER (`KeyboardCard`) tient la promesse la plus
dure de la plateforme : aucune carte ne prend le focus — le clavier
logiciel reste à l'éditeur, pas de conflit avec l'IME, pas de jeton
de fenêtre. Le curseur de champ clignotant est dessiné à la main
(`FieldCaret`).

## Les deux réserves honnêtes

**Le chef d'orchestre est un monolithe.** `ServerMenus` porte TOUT le
câblage des popups : 2 358 lignes, 400 mentions de cartes et barres.
Les cartes sont factorisées (`CardBase`, `ListCard`) mais leur
conducteur ne l'est pas — ajouter une popup, c'est y toucher. La
suite naturelle : le découper par famille, comme le paquetage des
cartes.

**La migration vers la base est inachevée.** 15 cartes vivent sur la
base (4 `CardBase` directes, 11 `ListCard`) ; environ 9 portent
encore leur propre pose (CompletionCard, SignatureCard,
QuickActionCard, OverflowCard, HistoryCard, RevertCard, RenameCard,
ColorPickerCard…) — la Javadoc de `CardBase` le dit elle-même : « la
carte qui n'y vit pas encore garde sa facture d'avant, au pixel
près ». La prudence est assumée (une carte à la fois), mais le
travail reste.

## Le verdict

Bien géré : **oui** — un gestionnaire unique, des rôles, le style et
les chaînes centralisés, l'animation à la trame, l'accessibilité,
et un harnais qui l'éprouve. Facile à utiliser : **oui côté hôte**
(quatre points d'accroche, les popups s'ouvrent seules, le contrat
clavier tient) ; **moyen côté contributeur** (le monolithe
`ServerMenus` et la migration inachevée). La suite utile, dans
l'ordre : découper `ServerMenus`, finir la migration des 9 cartes.
