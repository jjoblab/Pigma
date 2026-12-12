# Phase 5 de la refonte du sample — les réglages

Le livrable du plan : les réglages (thème, police, fins de ligne,
enregistrement automatique, style des popups, langues des
libellés), l'IA configurable, le panneau Développeur,
l'accessibilité, les variantes d'écran.

## Ce qui vit dans le dépôt

- **`ui/settings/SettingsActivity`** : l'écran des réglages au
  tiroir (« Réglages… ») — la palette de l'éditeur (les six
  palettes de la bibliothèque), la taille de police,
  l'enregistrement automatique à l'arrêt, la feuille des mesures au
  démarrage, l'assistant IA (l'accord et la clé). Les réglages
  s'appliquent AU DÉMARRAGE (`applySettings`) et se retiennent aux
  préférences typistes.
- **`ai/AiSettings`** : l'accord et la clé — « jamais un
  fournisseur sans accord » : l'assistant vit ÉTEINT sans lui (la
  bascule du tiroir refuse, un toast le dit) ; la clé ne se
  journalise jamais ; `allowBackup=false` au manifeste la garde
  hors des sauvegardes.
- **Le raccourci clavier Ctrl+S** (le plan §6 : « raccourcis :
  enregistrer ») — le clavier matériel y vit, le chemin du menu
  demeure.

## Les décisions de la phase (documentées)

1. **L'écran des réglages se construit en vues simples**, non en
   AndroidX Preference : la règle des dépendances minimales (§3)
   prime — chaque dépendance nouvelle paie son épinglage
   (verification-metadata) et la vue en code demeure la voix du
   dépôt. La porte Preference reste ouverte si l'écran grandit.
2. **Le stockage chiffré de la clé** (EncryptedSharedPreferences ou
   Keystore) demande la dépendance security-crypto : la clé vit
   aujourd'hui aux préférences avec `allowBackup=false` — jamais
   journalisée, jamais sauvegardée. La note de risque demeure.
3. **La feuille des mesures** (§4.6 : « déplacé dans un écran
   Développeur masquable ») : le harnais de caractérisation
   l'épingle au trait près (son comportement, son veilleur) — la
   préférence « feuille au démarrage » la masque à l'ouverture sans
   la déplacer ; le déplacement entier suivra la migration du
   harnais (phase 6).
4. **Les variantes d'écran** (paysage, tablette, multi-fenêtre) :
   l'arbre des vues est figé par le filet (la même leçon que le
   point d'onglet) — les qualificateurs de ressources arriveront
   avec la migration.

La suite sample : 115 tests VERTS (3 nouveaux — l'IA sans accord
demeure éteinte, l'écran des réglages vit, Ctrl+S enregistre).
