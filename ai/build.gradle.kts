// Le module de l'intégration de l'IA : PUR JVM, aucun Android —
// des types de données et des interfaces, rien d'autre. Pigma n'y
// connaît AUCUNE intelligence artificielle : l'hôte implémente
// l'interface, Pigma prépare le contexte et applique les
// modifications en sécurité. Le test de pureté y veille comme au
// cœur.
plugins {
    id("java-library")
    `maven-publish`
}

// La publication Maven : le groupe et la version partagés
// (gradle.properties : pigmaGroup, pigmaVersion — le portail Central
// côté propriétaire, JitPack remappe le group au sien et construit le
// dépôt sur demande : com.github.jjoblab.Pigma:ai:TAG, les dépendances
// du POM s'y résolvent entre modules publiés). Les têtes de POM et la
// signature se posent au build racine — la marche entière vit dans
// docs/PUBLICATION.md.
// Central exige les JAR de sources et de javadoc par artefact
// (le plain jar seul s'y refuse).
java {
    withSourcesJar()
    withJavadocJar()
}

publishing {
    publications {
        register<MavenPublication>("ai") {
            groupId = project.property("pigmaGroup").toString()
            artifactId = "pigma-ai"
            version = project.property("pigmaVersion").toString()

            from(components.getByName("java"))
        }
    }
}

dependencies {
    testImplementation(libs.archunit)
}
