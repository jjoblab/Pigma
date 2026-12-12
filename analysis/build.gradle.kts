plugins {
    id("java-library")
    `maven-publish`
}

// La publication Maven : le groupe et la version partagés
// (gradle.properties : pigmaGroup, pigmaVersion — le portail Central
// côté propriétaire, JitPack remappe le group au sien et construit le
// dépôt sur demande : com.github.jjoblab.Pigma:analysis:TAG, les dépendances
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
        register<MavenPublication>("analysis") {
            groupId = project.property("pigmaGroup").toString()
            artifactId = "pigma-analysis"
            version = project.property("pigmaVersion").toString()

            from(components.getByName("java"))
        }
    }
}

dependencies {
    // L3 lit le tampon (plages absolues) et les jetons de L1, la
    // profondeur de L2 entre dans le producteur : dépendances de
    // compilation, l'annotateur les expose dans son API.
    api(project(":core"))
    api(project(":syntax"))
    testImplementation(libs.archunit)
}
