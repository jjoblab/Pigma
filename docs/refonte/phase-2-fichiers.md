# Phase 2 de la refonte du sample — les fichiers réels

Le livrable du plan : « Ouvrir, modifier, enregistrer, rouvrir ;
tests d'écriture atomique ». La suite du sample est VERTE (107
tests — les 98 du filet plus les 9 nouveaux), la canonique
complète passe avant chaque poussée.

## Ce qui vit dans le dépôt

| Pièce | Rôle |
| --- | --- |
| `data/DocumentStore` | la lecture (encodage par marque d'ordre, fins de ligne d'origine) et l'ÉCRITURE ATOMIQUE (temporaire puis renommage) avec GARDE DE DATE (`ConflictException` si le disque a changé) |
| `data/Samples` | le projet d'exemple copié AU PREMIER lancement : les douze documents d'onglet deviennent de vrais fichiers (à l'octet près des textes d'avant — les essais de caractérisation n'y voient rien) |
| `data/ProjectRepository` | l'espace privé (chemin réel — la décision du plan §10) + les dossiers SAF (lecture/écriture par le résolveur, sans dépendance nouvelle) |
| `data/Drafts` | les BROUILLONS du cache (le texte, le curseur) — la robustesse du plan §5 |
| `data/Prefs` | les préférences typistes (les derniers projets) |
| `domain/OpenDocuments` | le côté FICHIER de chaque onglet : le texte chargé (la référence du « modifié »), l'encodage, les fins de ligne, la sale-té |

## Le comportement

- **Onglets et fichiers** : les douze onglets lisent de VRAIS
  fichiers (le contenu en mémoire au graphe — l'écran n'attend
  jamais un disque, les essais gardent leur synchronisme).
- **Modifié = point** : la frappe marque le document (le tampon se
  compare au texte enregistré) — le point « ● » vit à la LIGNE DE
  STATUT (voir la note du harnais ci-dessous).
- **Enregistrer** : le tiroir porte le bouton — l'écriture part au
  SERVICE (jamais le fil d'interface), atomique, l'encodage et les
  fins de ligne d'origine ré-appliqués, le brouillon se nettoie.
- **Brouillons** : la salve de frappes ne paie qu'une écriture (le
  COALESCEUR : la capture au fil d'interface, l'écriture au
  service, la dernière salve gagne) — un processus tué rend le
  texte, le point et le curseur au premier passage.
- **Arrêt** : l'écran qui se ferme POUR DE BON (un finish, pas
  une rotation) enregistre tout — la rotation vit de l'état
  sauvegardé comme avant.
- **SAF** : « Ouvrir un dossier… » au tiroir — le cadre choisit,
  les documents s'y listent, l'ouverture part au service.
- **Barre d'état** : les colonnes du plan §4 (ligne:colonne,
  langage, encodage, fins de ligne, état LSP, point « ● »).

## Les leçons du filet (à retenir pour la suite)

1. **Le point d'onglet** : TROIS approches essayées, trois
   chorégraphies du harnais cassées — le libellé touché
   (`setText`) déclenche une passe de mise en page qui
   RÉ-MESURE l'éditeur (les essais le forcent à 1080×1800 — le
   trio popup/trames dorées tombe à 331 px) ; une vue
   personnalisée d'onglet casse le défilement du corps de popup ;
   l'icône de tab casse les cases du renommage. Le harnais de
   caractérisation (1886 lignes) épingle la rangée d'onglets au
   trait près : le point vit à la ligne de statut jusqu'à la
   migration du harnais (phase 6), puis il reviendra à l'onglet.
2. **Le brouillon amorti ne passe JAMAIS par la file de la vue**
   (`View.post` interfère avec la chorégraphie des popups du
   harnais) : la capture se fait dans l'écouteur (le fil
   d'interface seul touche le tampon), l'écriture part
   directement au service.
3. **La sale-té se marque AVANT de se lire** (un rafraîchissement
   de retard suffit à rater le point).
4. Les tests de conflit de date avancent l'horloge FRANCHEMENT
   (`setLastModified(+10 s)`) : deux écritures peuvent tomber dans
   la même milliseconde.
