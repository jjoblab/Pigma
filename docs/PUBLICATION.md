# PUBLICATION — Central (et JitPack)

> Le moteur se consomme en une dépendance :
> `io.github.jjoblab:pigma-editor` (le portail Central) ou
> `com.github.jjoblab.Pigma:editor:<étiquette>` (JitPack). Ce guide
> dit la marche ENTIÈRE de la publication Central — les IDEs
> sur-appareil ne résolvent que Central/Google, la longue traîne
> d'hôtes s'y attend (la demande du filet de l'hôte JoIDE).

## Ce qui est déjà en place (le bac l'a fait)

- **Le groupe et la version partagés** (`gradle.properties`) :
  `pigmaGroup=io.github.jjoblab`, `pigmaVersion=1.10.0`. Les six
  artefacts : `pigma-core`, `pigma-syntax`, `pigma-analysis`,
  `pigma-lsp`, `pigma-ai`, `pigma-editor` (l'AAR). Les dépendances
  entre modules du POM portent le groupe — la résolution
  transitive vit sur Central.
- **Les têtes de POM exigées par Central** (le build racine les
  pose aux six) : nom, description, URL, licence MIT, développeur,
  SCM.
- **Le dépôt d'étape** : `./gradlew
  publishAllPublicationsToStagingRepository` pose l'arbre entier
  des six artefacts dans `build/staging/` — l'ensembler zippé se
  charge au portail.
- **La signature PGP** : branchée au build racine, elle ne vit QUE
  si les clefs sont posées dans le `gradle.properties` LOCAL
  (jamais commité) — sans elles la signature s'ignore (le build
  de développement n'en a pas besoin).
- **La javadoc de l'éditeur** : le Dokka d'AGP (1.4.32) ne lit pas
  les `record` du projet (« Record requires ASM8 ») — le javadoc
  du JDK 17 (lui les connaît) s'y branche à la main
  (`javadocRelease`/`javadocJarRelease`, la doclint y reste
  coupée : les références traversent les modules voisins). La
  chaîne d'outils javadoc d'AGP s'est ajoutée à la vérification
  des dépendances (`gradle/verification-metadata.xml`, +les
  sommes par Gradle même — `--write-verification-metadata`).
- **JitPack demeure** : la voie `com.github.jjoblab.Pigma`
  continue de se construire sur demande (JitPack remappe le
  groupe au sien et prend l'étiquette git pour version) — rien à
  refaire pour les hôtes actuels.

## Ce qui reste au propriétaire (le bac ne le peut pas)

Le compte, la clef et le geste final sont à toi — aucun bac de
sable n'a ton compte Sonatype ni ta clef privée.

### 1. Le compte et l'espace de noms (une fois)

1. Crée le compte au **portail Central** :
   <https://central.sonatype.com> — « Sign Up » (le compte
   Sonatype historique s'y convertit).
2. Vérifie l'espace de noms `io.github.jjoblab` : au portail,
   « Namespaces » → « Add Namespace » → `io.github.jjoblab`. Le
   portail le vérifie PAR LE COMPTE GitHub : il te demandera un
   dépôt d'essai (un court dépôt public au nom qu'il te dira) —
   crée-le, la vérification passe, tu peux le ranger.
   (Le préfixe `io.github.<compte>` suit le compte GitHub : il
   n'appartient qu'à toi.)
3. Crée un **jeton d'accès** au portail (« Account » → « Generate
   User Token ») — la publication automatisée s'y branche (utile
   plus tard ; le chargement manuel ci-dessous n'en a pas besoin).

### 2. La clef PGP (une fois)

```bash
gpg --full-generate-key        # RSA 4096, ton nom, ton courriel
gpg --keyserver keyserver.ubuntu.com \
     --send-keys <L'EMPREINTE>  # Central relit la clef publique
```

### 3. Les clefs au gradle.properties LOCAL (jamais commité)

Au `gradle.properties` de TON clone (le fichier est versionné —
pose les valeurs dans ta copie locale et NE LES COMMITTE PAS ;
`.gitignore` n'attrape pas gradle.properties racine : ne stage
jamais ces lignes) :

```properties
signingKeyId=<les 8 derniers caractères de l'empreinte>
signingKey=-----BEGIN PGP PRIVATE KEY BLOCK----- … multi-lignes : échappe chaque fin de ligne par \ (une seule propriété, une ligne)
signingPassword=<la phrase secrète de la clef>
```

### 4. La publication (à chaque version)

1. Pose la version (`gradle.properties` : `pigmaVersion`) et
   l'étiquette git (`v1.10.0` par exemple — JitPack la lit aussi).
2. `./gradlew clean publishAllPublicationsToStagingRepository`
   — l'arbre signé vit dans `build/staging/`.
3. Ensembler-le et le charger au portail :
   ```bash
   cd build/staging && zip -r ../pigma-1.10.0.zip . && cd ..
   ```
   puis <https://central.sonatype.com> → « Publish » →
   « Manual Upload » → le `pigma-1.10.0.zip`. Le portail valide
   (les POM complets, les signatures, les javadoc/jar-sources —
   attention : Central EXIGE un `-javadoc.jar` ou `-sources.jar`
   par artefact ; les modules JVM en posent déjà des sources,
   l'AAR aussi — vérifie l'arbre avant de charger).
4. « Publish » au portail : l'arbre paraît sur Central en quelques
   minutes (le « Drop » le range sans trace en cas de doute).

### 5. La vérification

Un hôte déclare :

```kotlin
implementation("io.github.jjoblab:pigma-editor:1.10.0")
```

et le tampon, la coloration, les plis, la recherche, le LSP, l'IA
y viennent par transitivité (le guide INTEGRATION.md dit le
reste).

## Les suites possibles (plus tard)

- **L'automatisation** : le jeton du portail à la place du
  chargement manuel (le plugin `com.vanniktech.maven.publish` le
  porte — une dépendance de build de plus, le manuel demeure
  sans elle par choix d'économie).
- **Les modules publiés sous une seule dépendance « pigma »** :
  six artefacts est la coutume (l'hôte n'en déclare qu'un) ; un
  agrégat « tout-en-un » se peut, il n'a pas été jugé utile.
- **La javadoc** : Central se contente des sources ; une javadoc
  assemblée se posera si un hôte la demande.

---

## Résumé du bac de sable

Le bac a préparé, vérifié par `publishAllPublicationsToStagingRepository`
(les POM relus un à un : les six têtes, les dépendances
inter-modules au groupe Central), mais n'a ni ton compte, ni ta
clef : **les étapes 1 à 4 restent à toi**.
