# Les popups de Pigma — la documentation des vues

Le paquetage `jo.pigma.editor.popups` (module `:editor`) porte TOUTES
les popups de l'éditeur : **49 classes**, plus le coordinateur du
paquetage interne (`PopupCoordinator`). Cette page les documente
toutes — l'architecture d'abord, puis chaque carte et barre par
famille, avec sa source (la Javadoc de chaque classe résume sa
raison d'être).

## Le dessin commun (les principes du paquetage)

- **DESSINÉ DANS LA VUE** : aucune popup n'est une fenêtre flottante
  Android — pas de `PopupWindow`, pas de jeton de fenêtre, pas de
  conflit de focus avec l'IME. Tout vit dans le canevas de
  `EditorView`.
- **JAMAIS LE FOCUS** : les cartes à champ (recherche, aller-à,
  renommage) ne prennent jamais le focus ; le clavier reste à
  l'éditeur, qui rend les verdicts des touches à la carte
  (`KeyboardCard`). Le curseur de champ clignotant est dessiné à la
  main (`FieldCaret`).
- **LA TRAME PORANTE ANIME** : aucune popup ne possède de fil
  d'horloge — la vue avance les progressions à chaque trame, le
  harnais et l'appareil cadancent pareil (`PopupAnimation`,
  `PopupFloat`, `BadgePop`).
- **LE STYLE ET LES CHAÎNES PORÉS PAR L'HÔTE** : l'application
  porteuse règle tout (`PopupStyle`, `PopupStrings`), appliqués en
  une boucle par le coordinateur (`PopupCoordinator`).

## L'architecture

| Classe | Rôle |
| --- | --- |
| `PopupHost` | LE GESTIONNAIRE — un seul objet sait quelle popup est ACTIVE ; l'exclusion mutuelle par rôles (`FLOATING`, `KEYBOARD`, `TYPING`, `SELECTION`) ; la carte oubliée d'une liste de fermeture ne vit plus (le popup fantôme est mort). |
| `CardBase` | LA BASE des cartes flottantes — l'état de vie, la pose (sous l'ancre, dessus sans la place), les murs, le style, la croix de fermeture, le texte coupé. |
| `ListCard` | LA BASE des cartes à LISTE — l'en-tête, la fenêtre de rangées défilante, le pied, la barre de défilement. |
| `KeyboardCard` | LE CONTRAT CLAVIER — la carte rend le verdict des touches qu'elle prend ; l'éditeur garde le clavier. |
| `VirtualRows` | LES RANGÉES VIRTUELLES — la carte à rangées se dit au service d'accessibilité (nœuds virtuels). |
| `PopupMetrics` | La géométrie de la vue hôte au moment du dessin (le paquetage ne connaît la vue que par ces nombres). |
| `PopupStyle` | Le style porté par l'hôte — fonds, encres, teintes de diagnostic, tailles de texte. |
| `PopupStrings` | LA SOURCE UNIQUE des libellés (aucune chaîne codée en dur). |
| `PopupAnimation` | L'ouverture et la sortie en fondu-glissement (ease-out cubique, une centaine de millisecondes ; la carte qui re-filtre ne rejoue pas l'animation). |
| `PopupFloat` | LE FLOT — la carte qui suit son ancre y GLISSE au lieu de sauter (glissement court amorti, la pose identique ne déclenche rien). |
| `PopupCoordinator` | Le coordinateur — le style et les chaînes appliqués en une boucle sur le registre des cartes vivantes. |
| `FieldCaret` | LE CURSEUR DE CHAMP QUI CLIGNOTE — le signe de focus des barres à champ, dessiné à la main. |
| `BadgePop` | Le pop de naissance de la pastille (ressort amorti, l'échelle part de la moitié). |
| `BulbIcon` | L'ampoule AU TRAIT — le glyphe du correctif (l'action, pas la faute). |
| `SeverityIcon` | L'icône de sévérité au trait — le cercle barré, le triangle, le « i ». |
| `ActionGlyphs` | LE PEINTRE DES GLYPHES D'ACTION, au trait, sur grille 24. |
| `ActionRegistry` | LE REGISTRE DES ACTIONS d'édition — la définition UNE SEULE FOIS (la carte d'actions rapides et l'étage Édition du débordement servent les mêmes). |
| `MarkdownDoc` | Le document balisé des serveurs (JVM pur) — titres, listes, code, filets, en blocs et portées de style. |
| `MarkdownPane` | La mise en page et le dessin des blocs `MarkdownDoc` — la même facture pour l'info et la documentation de complétion. |

## Les cartes de la frappe (TYPING — elles cohabitent avec la frappe)

| Classe | Rôle |
| --- | --- |
| `CompletionCard` | LA COMPLÉTION — les candidats du mot courant en colonnes (icône de nature, nom — les caractères qui poursuivent le préfixe à l'accent et au gras —, détail à droite), le pied de carte (compte, indice des touches). |
| `SignatureCard` | L'AIDE AUX PARAMÈTRES d'un appel en cours — le paramètre actif à l'accent et au gras, la fenêtre ne garde que les voisins de l'actif. |
| `SnippetCard` | LES EXTRAITS — insérer un squelette au caret (l'abbréviation à gauche, l'aperçu replié à droite). |
| `SnippetRegistry` | LE REGISTRE DES EXTRAITS — les squelettes et leur champ à remplir (le gabarit porte son trou). |

## Les cartes du diagnostic

| Classe | Rôle |
| --- | --- |
| `DiagnosticCard` | Les erreurs et avertissements d'une LIGNE — l'icône de sévérité, le message replié, le titre « Diagnostics · ligne N », L'ÉTAGE DES CORRECTIFS LOCAUX. |
| `QuickActionCard` | L'AMPOULE JAUNE de la gouttière — les actions de la ligne (les intentions de l'atelier), chaque rangée porte l'éclair de l'action. |
| `ImportBubbleCard` | LA BULLE D'IMPORT — « Importer x.y.Z ? » au-dessus du symbole non résolu, l'ampoule partagée au trait, le compte des candidats. |
| `ProblemsCard` | LA LISTE DES PROBLÈMES du document (la fenêtre Problems de l'atelier) — groupée par sévérité, l'étiquette du groupe, la rangée y saute à la ligne. |

## Les cartes de la navigation

| Classe | Rôle |
| --- | --- |
| `InfoPopup` | L'INFO ANCRÉE — la documentation rapide d'un mot : le titre en gras, le corps balisé replié (`MarkdownPane`). |
| `PreviewCard` | LA DÉFINITION EN APERÇU (le Quick Definition) — lire la déclaration sans quitter la position ; le bouton « Ouvrir » y saute. |
| `TargetCard` | LE CHOIX DE CIBLES — le serveur renvoie PLUSIEURS places (surcharges, implémentations) : une rangée par cible, l'extrait dessous. |
| `UsageCard` | LES USAGES d'un symbole — chaque référence en rangée, le choix y navigue. |
| `GotoBar` | L'ALLER À LA LIGNE — barre à champ dessinée dans la vue (les chiffres s'y posent, la validation y va). |
| `GotoCard` | L'ALLER AU SYMBOLE / FICHIER (le Ctrl+N de l'atelier au tactile) — le filtre à la frappe resserre la liste des DEUX sources (symboles, fichiers). |
| `StructureCard` | LA STRUCTURE DU FICHIER (la table des matières) — chaque symbole en rangée, l'icône de sa nature (glyphes partagés de la complétion), le symbole courant s'y détache. |
| `RecentCard` | LES FICHIERS RÉCENTS (le Ctrl+E au tactile) — les FAMILLES groupées : fichiers, puis emplacements. |
| `RecentFiles` | LA MÉMOIRE des fichiers récents — l'hôte y enregistre ses documents ouverts et les navigations. |

## Les barres et cartes de la sélection (SELECTION)

| Classe | Rôle |
| --- | --- |
| `SelectionBar` | LA BARRE DE SÉLECTION — les actions en pastilles pleines sur la pilule (Copier, Couper, Coller — seulement quand le presse-papiers porte du texte —, Tout sélectionner…). |
| `OverflowCard` | LE DÉBORDEMENT de la barre — les actions repliées en ÉTAGES par famille (navigation, édition, presse-papiers, historique, hôte). |
| `ClipboardCard` | L'HISTORIQUE DU PRESSE-PAPIERS — chaque copie d'avant en rangée (l'aperçu troncé, l'ancienneté), le choix y colle au caret. |
| `ClipboardHistory` | LA MÉMOIRE du presse-papiers — vingt entrées au plafond, la plus récente au sommet. |
| `SurroundCard` | L'ENTOUREMENT (le Surround With) — les PAIRES de signes et les BLOCS du langage. |
| `RenameCard` | LE RENOMMAGE du symbole — barre à champ de la famille recherche / aller-à (rien ne prend le focus). |
| `RenamePreviewCard` | L'APERÇU DU RENOMMAGE — chaque occurrence en rangée avec sa case à cocher (le renommage partiel vit). |
| `HistoryCard` | L'HISTORIQUE LOCAL d'une partie du code — les traces qui touchent la sélection, la pastille « Restaurer » remet la ligne du passé (une unité d'annulation). |
| `LocalHistory` | LA MÉMOIRE de l'historique local — la frappe s'y regroupe par pause (deux secondes), un collage ou une complétion vit sa version à soi. |
| `RevertCard` | LE RETOUR D'UN CHANGEMENT — le tap sur une barre de la gouttière ouvre ce que les lignes touchées ÉTAIENT (une unité d'annulation). |

## Les barres à champ (KEYBOARD — elles prennent le clavier)

| Classe | Rôle |
| --- | --- |
| `SearchBar` | LA RECHERCHE ET REMPLACEMENT — dessinée dans la vue, le clavier reste à l'éditeur ; le doigt sur le champ y lève le clavier. |
| `GotoBar` | L'aller-à-ligne (voir navigation). |
| `RenameCard` | Le renommage (voir sélection). |
| `AiEditBar` | LA BARRE D'INSTRUCTION DE L'ASSISTANT — « Modifier avec l'IA… » : la sélection se modifie PAR INSTRUCTION, l'IA de l'hôte y répond. |

## Les cartes de l'assistant

| Classe | Rôle |
| --- | --- |
| `AiEditBar` | (voir ci-dessus — la famille des barres à champ). |
| `AiDiffCard` | L'APERÇU DE LA MODIFICATION — la réponse qui ÉCRIT ne se pose JAMAIS d'elle-même : « Avant » / « Après », l'instruction au titre, les TROIS VERDICTS au pied (Accepter / Refuser / Modifier l'instruction). |

## Les cartes diverses

| Classe | Rôle |
| --- | --- |
| `ColorPickerCard` | LE SÉLECTEUR DE COULEUR — l'en-tête AVANT/APRÈS, le champ saturation-valeur, la teinte au cran. |
| `KeyboardCard` | (le contrat — voir architecture). |

## La vue du point de vue de l'hôte

L'application porteuse voit les popups par les poseurs de la vue
(`setPopupStyle`, `setPopupStrings`, les fournisseurs de contenus —
complétion, diagnostics, actions rapides, documentation…), par le
`PopupHost` qui gère l'exclusion mutuelle, et par le harnais qui
éprouve chaque carte (`docs` du dépôt, scénarios « popups » du
harnais d'ouverture : 30 à 40).
