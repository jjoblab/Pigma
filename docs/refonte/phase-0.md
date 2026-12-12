# Phase 0 de la refonte du sample — la base figée

Le plan : `plan.md` (reçu du propriétaire, lancé le 2026-12-12). Sa
condition de lancement est remplie : les deux agents d'audit
(noyau/coloration et LSP) sont terminés et fusionnés —
`docs/AUDIT_NOYAU_COLORATION.md` et `docs/VERIFICATION_LSP.md` sont
sur `main`.

## L'état figé

- `./gradlew test :sample:testDebugUnitTest` : **753 tests, 0 échec**
  (les 5 sauts préexistants mis à part — `@Ignore` documentés et
  `assumeTrue` faute de ressource ; les rapports d'audit en tiennent
  la liste).
- **La course du plein fermée avant le gel** : la notification
  CONNECTED d'une liaison morte, mise en file AVANT un débranchement
  et vidée APRÈS lui, re-marquait « vivante » la liaison débranchée
  (vue au plein de la suite complète chargée : `TabDocumentIT`
  échouait « le serveur Java ne vit plus à l'onglet XML »).
  `StaleConnectionIT` la rend déterministe (looper en pause — la
  course y devient rejouable) et le correctif la ferme : l'état
  COURANT de la façade tranche, pas la file de l'écran. Le gel se
  fait sur une base VERTE.

## Les mesures de référence (machine de build, JVM x86-64, JDK 17)

Rejouables : `sample/…/RefonteBaselineIT` (le banc imprime
« MESURE refonte-0 … » au vrai canevas natif) et `EngineMeasureTest`
du module `:syntax`. Le critère 6 du plan (« pas de régression »)
se lit en REJOUANT le banc après chaque phase et en comparant :

    ./gradlew :sample:testDebugUnitTest --tests "jo.pigma.sample.RefonteBaselineIT" …

| Lecture | Référence (en suite) |
| --- | --- |
| Démarrage : construction de l'écran | 198 ms |
| Démarrage : première trame (canevas natif) | 1,56 ms (moteur 0,00) |
| Démarrage : fond de la démo Java | 0,1 ms |
| Hors normes (52 004 lignes) : ouverture | 13 ms |
| Hors normes : remplissage du fond | 85,8 ms |
| Hors normes : trame après fond | 4,29 ms (moteur 0,01) |

**Le protocole** : la référence se rejoue DANS la suite canonique (le
banc y vit à chaud, classes chargées, environnements Robolectric déjà
montés — c'est la lecture stable d'un avant/après). Joué SEUL dans
son exécuteur neuf, le même banc paie l'amorçage de l'environnement
(~3 s de construction, ~20-60 ms de trame) : l'amorçage JVM/Robolectric
n'est pas la cible de la refonte, l'écran l'est. Les nombres
appareil restent `docs/perf.md` (relevé 10) : la machine de build
sert de plancher et de garde-fou, comme toujours dans ce dépôt.

## Les décisions du §11 (les questions à trancher avant de commencer)

Tranchées selon le corps même du plan — le propriétaire peut les
retourner à tout moment :

1. **Les projets d'exemple multi-fichiers : OUI** — l'objectif 3
   exige la démonstration du renommage multi-fichiers et de la
   navigation entre fichiers ; le projet d'exemple Java en portera la
   preuve (§4.1 prévoit Java, Kotlin, Lua, XML, JSON, SQL).
2. **Le panneau de mesures : écran « Développeur » masquable** — le
   §4.6 le décide ainsi (« déplacé dans un écran Développeur
   masquable »), la feuille basse actuelle y descend.
3. **Le serveur externe configurable : OUI, dès la phase 3** — le
   ServerCatalog du §3 le prévoit (« démo en processus, EmmyLua,
   serveurs externes ») et le §10 le tranche.
4. **Thème dynamique (Android 12+) et mode noir pur : OUI** — le
   §4.8 les liste parmi les réglages.

## Ce qui reste à la main du propriétaire

Le relevé appareil au fil des phases (le parcours du panneau demeure
la référence appareil — `docs/perf.md`) ; le retournement éventuel
des décisions ci-dessus ; la validation de chaque phase au fil de sa
livraison (un patch par phase, la note ici).
