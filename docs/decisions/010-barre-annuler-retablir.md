# Décision 010 — la barre des pastilles Annuler/Rétablir

## Contexte

La section Annuler/Rétablir de la bande droite dessinait deux
pastilles de 28 dip avec un écart de 4 — 60 dip — centrées dans la
bande de la réglette qui n'en fait que 28 : seize dip débordaient à
gauche SUR LE TEXTE, le fond ne couvrait que la bande, et la zone
tactile (`buttonAt`) ne coupait qu'en moitiés de 14 dip —
décalées du dessin.

Le plan proposait deux solutions : (a) une VRAIE barre
horizontale plus large que la bande, ancrée au coin supérieur
droit ; (b) des pastilles plus petites tenant dans la bande. La
solution (a) était recommandée.

## Choix

**La solution recommandée (a) : une vraie barre horizontale.**

- la barre fait 68 dip (deux pastilles, l'écart, les marges de 4),
  ancrée au coin supérieur droit de la vue ;
- elle porte SON fond et SON filet ; la réglette (rail, graduations,
  pouce, bulle) reste dans la bande étroite dessous — aucun panneau
  sous la réglette (l'approche de la référence) ;
- UNE SEULE SOURCE DE VÉRITÉ : le rectangle de la barre
  (`barLeft`, `barWidth`) porte le dessin ET la zone tactile —
  plus aucune coupe en `width()/2` détachée du dessin ;
- les zones tactiles prennent les moitiés de la barre (34 × 56 dip
  chacune) : le doigt vise large, chaque pastille vit dans sa
  moitié ;
- l'entrée du geste au DOWN et au tap s'élargit de la bande (28) à
  la barre (68) : le tap sur la pastille de gauche — hors de
  l'ancienne bande — joue ENFIN.

## Conséquences

- les deux pastilles vivent côte à côte, ENTièrement visibles,
  sans chevauchement du texte ni du pouce ;
- chaque tap atteint la bonne action (la zone suit le dessin) ;
- le tap sous la barre, sur le texte au bord du rail, garde son
  comportement d'avant (seul le pouce tient la réglette) ;
- l'éprouve sur écran (portrait et paysage, 360 et 411 dip,
  thèmes clair et sombre, RTL) reste à faire sur appareil — la
  géométrie seule s'y prouve au talon.
