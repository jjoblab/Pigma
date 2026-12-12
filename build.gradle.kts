import org.gradle.api.plugins.JavaPlugin
import org.gradle.api.plugins.quality.Checkstyle
import org.gradle.api.plugins.quality.CheckstyleExtension
import org.gradle.api.publish.PublishingExtension
import org.gradle.api.publish.maven.MavenPublication
import org.gradle.api.tasks.compile.JavaCompile
import org.gradle.plugins.signing.SigningExtension

// Conventions communes de tous les modules, sans build-logic ni buildSrc :
// tout se déclare ici, dans un bloc subprojects court et lisible.

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
}

// Politique de langue et de commentaires (identifiants anglais ASCII,
// commentaires français, aucun motif de suivi ou d'historique).
val checkCodePolicy = tasks.register("checkCodePolicy", Exec::class) {
    group = "verification"
    description = "Vérifie la politique de langue et de commentaires du code Java."
    workingDir = rootDir
    commandLine("python3", rootProject.file("scripts/check-code-policy").absolutePath)
}

// Références interdites : les motifs vivent dans l'environnement local
// (variable PIGMA_FORBIDDEN_REFS ou fichier config/forbidden-refs.local),
// jamais dans les fichiers versionnés.
val checkForbiddenRefs = tasks.register("checkForbiddenRefs", Exec::class) {
    group = "verification"
    description = "Vérifie qu'aucune référence interdite ne figure dans les fichiers versionnés."
    workingDir = rootDir
    commandLine("python3", rootProject.file("scripts/check-forbidden-refs").absolutePath)
}

// Lexeurs générés versionnés : le code doit rester à jour des
// descriptions (le contrôle s'ignore proprement si JFlex est absent :
// définir JFLEX_CP ou TOOLS pour l'activer, cf. scripts/check-lexers-fresh).
val checkLexersFresh = tasks.register("checkLexersFresh", Exec::class) {
    group = "verification"
    description = "Vérifie que le code généré des lexeurs correspond aux descriptions."
    workingDir = rootDir
    commandLine("python3", rootProject.file("scripts/check-lexers-fresh").absolutePath)
}

// Harnais d'ouverture : les 40 scénarios du module éditeur au
// check racine (la preuve du dépôt, branchée au build — le rapport
// d'analyse demandait ce branchement ; les jars LSP du cache
// Gradle y sont requis, un ./gradlew check préalable les y dépose).
val checkOpenHarness = tasks.register("checkOpenHarness", Exec::class) {
    group = "verification"
    description = "Déroule les scénarios du harnais d'ouverture (stubs Android)."
    workingDir = rootDir
    environment("JAVA_HOME", System.getProperty("java.home"))
    commandLine("bash", rootProject.file("scripts/open-harness/run.sh").absolutePath)
}

// Captures du catalogue de versions : l'accesseur n'existe que pour le
// script racine, pas dans subprojects.
val checkstyleVersion = libs.versions.checkstyle.get()
val junitLibrary = libs.junit
val javaRelease = libs.versions.java.get().toInt()

subprojects {
    apply(plugin = "checkstyle")
    extensions.configure<CheckstyleExtension> {
        toolVersion = checkstyleVersion
        configFile = rootProject.file("config/checkstyle/checkstyle.xml")
    }
    tasks.withType<Checkstyle>().configureEach {
        maxWarnings = 0
        maxErrors = 0
    }

    // Tâche Checkstyle unique et explicite, identique pour tout module
    // (JVM ou Android) : un répertoire de sources inexistant est simplement
    // ignoré, un module sans sources produit une vérification vide.
    val checkstyleSources = tasks.register("checkstyleSources", Checkstyle::class) {
        group = "verification"
        description = "Vérifie le style des sources Java du module."
        source("src/main/java", "src/test/java")
        classpath = files()
    }

    // Modules JVM purs : Java 17 strict (drapeau release) et JUnit commun.
    plugins.withType<JavaPlugin> {
        tasks.withType<JavaCompile>().configureEach {
            options.release.set(javaRelease)
        }
        dependencies {
            "testImplementation"(junitLibrary)
        }
    }

    // Modules Android : JUnit commun, les autres dépendances restent dans
    // le module concerné.
    plugins.withId("com.android.application") {
        dependencies {
            "testImplementation"(junitLibrary)
        }
    }

    // La publication CENTRAL : les têtes de POM partagées par les six
    // modules (Central les exige — le nom, la description, la licence,
    // le compte, la forge) et la SIGNATURE à la clef de l'hôte. Les
    // clefs vivent dans le gradle.properties LOCAL, jamais commité :
    // sans elles, la signature s'ignore (le bac de sable n'en porte
    // pas, la publication locale vit) — le guide docs/PUBLICATION.md
    // dit tout (le compte, l'espace de noms, la clef, le dépôt).
    plugins.withId("maven-publish") {
        extensions.configure<PublishingExtension> {
            publications.withType<MavenPublication>().configureEach {
                pom {
                    name.set("Pigma "
                            + project.name.replaceFirstChar { it.uppercaseChar() })
                    description.set("Pigma — l'éditeur de code embarquable "
                            + "pour Android (module " + project.name + ")")
                    url.set("https://github.com/jjoblab/Pigma")
                    licenses {
                        license {
                            name.set("MIT License")
                            url.set("https://opensource.org/licenses/MIT")
                            distribution.set("repo")
                        }
                    }
                    developers {
                        developer {
                            id.set("jjoblab")
                            name.set("jjoblab")
                        }
                    }
                    scm {
                        url.set("https://github.com/jjoblab/Pigma")
                        connection.set(
                                "scm:git:https://github.com/jjoblab/Pigma.git")
                        developerConnection.set(
                                "scm:git:git@github.com:jjoblab/Pigma.git")
                    }
                }
            }
            // le dépôt d'étape : les six modules y posent leur arbre
            // d'un tenant (l'ensembler zippé se charge au portail
            // Central — le guide y dit la marche)
            repositories {
                maven {
                    name = "Staging"
                    url = rootProject.layout.buildDirectory
                            .dir("staging").get().asFile.toURI()
                }
            }
        }
        if (project.hasProperty("signingKey")) {
            apply(plugin = "signing")
            val signer = extensions.getByType(SigningExtension::class.java)
            signer.useInMemoryPgpKeys(
                    findProperty("signingKeyId")?.toString(),
                    project.property("signingKey").toString(),
                    project.property("signingPassword").toString())
            afterEvaluate {
                signer.sign(extensions
                        .getByType(PublishingExtension::class.java).publications)
            }
        }
    }

    tasks.matching { it.name == "check" }.configureEach {
        dependsOn(checkCodePolicy, checkForbiddenRefs, checkLexersFresh, checkstyleSources)
    }
}

// Raccourcis racine : « ./gradlew check » et « ./gradlew test » parcourent
// tout le dépôt sans viser un module en particulier.
tasks.register("check") {
    group = "verification"
    description = "Toutes les vérifications : tests, style, politique, références interdites, lexeurs, harnais."
    dependsOn(checkCodePolicy, checkForbiddenRefs, checkLexersFresh, checkOpenHarness)
    dependsOn(subprojects.map { "${it.path}:check" })
}

tasks.register("test") {
    group = "verification"
    description = "Tous les tests unitaires du dépôt."
    dependsOn(subprojects.map { "${it.path}:test" })
}
