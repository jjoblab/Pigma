plugins {
    alias(libs.plugins.android.library)
    `maven-publish`
}

android {
    namespace = "jo.pigma.editor"
    compileSdk = libs.versions.compileSdk.get().toInt()

    defaultConfig {
        minSdk = libs.versions.minSdk.get().toInt()
        // Les règles consommateur : un hôte qui minifie sa release
        // garde le client LSP vivant (lsp4j et Gson chargent leurs
        // protocoles par réflexion — le rapport d'analyse l'a demandé,
        // le fichier vit au module)
        consumerProguardFiles("consumer-rules.pro")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    // Les tests JVM des cartes du paquet popups : les pinceaux s'y
    // construisent (le style s'y pose au berceau) — leurs méthodes
    // hors logique rendent les valeurs par défaut au lieu de lever
    // (la logique des cartes — la pose, les listes, les sélecteurs —
    // se prouve SANS la mesure, qui vit au harnais réel du sample).
    testOptions {
        unitTests {
            isReturnDefaultValues = true
        }
    }

    // La publication Maven du variant release (AGP ne l'expose que
    // s'il y est dit de publier) : le composant « release » naît de
    // cette déclaration, la publication s'y attache dessous.
    publishing {
        singleVariant("release") {
            // Central exige le JAR de sources (le javadoc se branche
            // à la main plus bas — le Dokka d'AGP, 1.4.32, ne lit pas
            // les RECORDS du projet : « Record requires ASM8 », le
            // javadoc du JDK 17, lui, les connaît)
            withSourcesJar()
        }
    }

}

dependencies {
    // La bibliothèque d'édition expose tout ce qu'un hôte touche :
    // l'application hôte ne déclare QU'ELLE (le cas courant de
    // l'architecture — une seule dépendance)
    api(project(":core"))
    api(project(":syntax"))
    api(project(":analysis"))
    // La couche d'intégration de l'IA y vit aussi : la façade
    // editor/ai/AiAssistant câble le moteur de l'hôte à la vue à la
    // place de l'hôte (le contrat que le module :ai définit — Pigma
    // n'y connaît aucune intelligence artificielle). Le module
    // demeure pur ; l'hôte qui n'en veut pas ne branche jamais la
    // façade, rien ne se propose.
    api(project(":ai"))
    // Le client du serveur de langage y vit aussi : la façade
    // editor/lsp/LspEditor câble le serveur à la vue à la place de
    // l'hôte (l'étude de l'éditeur de référence — son module
    // d'intégration attache pareillement le serveur à la vue). Le
    // client demeure un module
    // à part dans les sources ; l'hôte qui n'en veut pas ne branche
    // jamais la façade, lsp4j dort.
    api(project(":lsp"))
    testImplementation(libs.junit)
}

// Le javadoc du JDK (17 lit les records) : sa source vit au
// module, son classpath porte le SDK Android et les classes des
// modules voisins — son jar se colle à la publication dessous.
val javadocRelease = tasks.register<Javadoc>("javadocRelease") {
    description = "Le javadoc du variant release (les sources " +
            "publiées, le classpath du SDK et des voisins)."
    source(android.sourceSets.getByName("main").java.srcDirs)
    classpath += files(android.bootClasspath)
    classpath += configurations.getByName("releaseCompileClasspath")
    options.encoding = "UTF-8"
    // la doclint se coupe : les références traversent les modules
    // voisins et le SDK (le jar porte le texte, la critique d'usage
    // demeure au politique de langue du dépôt)
    (options as StandardJavadocDocletOptions)
            .addStringOption("Xdoclint:none")
    title = "Pigma ${project.property("pigmaVersion")} — javadoc"
}
val javadocJarRelease = tasks.register<Jar>("javadocJarRelease") {
    description = "Le jar javadoc du variant release (Central l'exige)."
    archiveClassifier.set("javadoc")
    from(javadocRelease)
}

// La publication Maven : le groupe et la version partagés
// (gradle.properties : pigmaGroup, pigmaVersion — le portail Central
// côté propriétaire, JitPack remappe le group au sien et construit le
// dépôt sur demande : com.github.jjoblab.Pigma:editor:TAG). Les têtes
// de POM et la signature se posent au build racine — la marche entière
// vit dans docs/PUBLICATION.md. La bibliothèque ne se consomme qu'ainsi
// hors du dépôt : un hôte n'a QUE cette dépendance à déclarer (le
// variant publié est le release, sa source l'accompagne). Le composant
// « release » n'existe qu'après la configuration du plugin Android :
// la publication s'y attache à l'évaluation close (la façon du guide
// JitPack).
afterEvaluate {
    publishing {
        publications {
            create<MavenPublication>("editor") {
                groupId = project.property("pigmaGroup").toString()
                artifactId = "pigma-editor"
                version = project.property("pigmaVersion").toString()

                from(components["release"])
                // le javadoc du JDK (Dokka d'AGP ne lit pas les records)
                artifact(javadocJarRelease)
            }
        }
    }
}
