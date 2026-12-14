# Décision 008 — la surbrillance des occurrences en deux tiers

## Contexte

La surbrillance des occurrences du symbole sous le caret ne vivait
que de la réponse `textDocument/documentHighlight` du serveur de
langage. Sur un mot-clé (« import »), un segment de paquet
(« android »), hors d'un symbole résolu — ou dans un fichier sans
serveur (xml, gradle, texte simple) — la teinte restait éteinte.

L'éditeur de référence (CodeAssist, `CodeEditor.kt:2610`) demande la
réponse du moteur D'ABORD et, sur son silence, balaye le document :
le mot entier sous le caret, sensible à la casse, aux frontières
d'identifiant ; moins de deux occurrences ne se pointent pas.

## Choix

**La réponse résolue du serveur PRIME, le balayage textuel du mot
entier REPLIE.**

- la réponse du serveur ne compte que si elle COUVRE le mot du
  caret (une réponse d'ailleurs parle d'un autre symbole) ;
- la réponse vide, hors couverture ou en échec retombe sur le
  balayage local (`internal/usage/OccurrenceScan`) ;
- sans serveur (xml, gradle, texte), l'ordonnance part quand même
  et le balayage porte seul ;
- le balayage est PUR (les chaînes et les commentaires y comptent —
  la référence n'y filtre pas non plus), plafonné à 256 000
  caractères, sur l'INSTANTANÉ du tampon pris au fil d'interface
  (le tampon à trous ne se lit pas d'un autre fil), au fil démon
  dédié, périmé par génération, longueur et tampon.

Le plafond de 256 000 caractères se distingue volontairement du seuit
« gros fichier » de la référence (2 500 000) : ici le balayage ne
s'exécute qu'après un instantané copié, et la copie d'un fichier de
2,5 Mo à chaque pose de curseur ne se paierait pas sur un appareil
de budget.

## Conséquences

- le mot-clé, le segment de paquet et le fichier sans serveur
  s'illuminent quand même (le défaut du terrain est servi) ;
- le résolu garde sa précision (seuls les noms qui SONT ce symbole
  s'allument, un « x » local d'une autre fonction reste éteint) ;
- la sélection vivante éteint la teinte — sauf le mot exactement
  choisi (la leçon de la référence) ;
- la teinte se périme proprement (génération, tampon, longueur) ;
  l'édition et le changement de document la rangent comme avant.
