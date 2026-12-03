plugins {
    id("java-library")
    `maven-publish`
}

// La publication Maven : le groupe et la version partagés
// (gradle.properties : pigmaGroup, pigmaVersion — le portail Central
// côté propriétaire, JitPack remappe le group au sien et construit le
// dépôt sur demande : com.github.jjoblab.Pigma:syntax:TAG, les dépendances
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
        register<MavenPublication>("syntax") {
            groupId = project.property("pigmaGroup").toString()
            artifactId = "pigma-syntax"
            version = project.property("pigmaVersion").toString()

            from(components.getByName("java"))
        }
    }
}

dependencies {
    // Le moteur consomme le tampon (lecture, lignes, écoute des
    // remplacements) et l'expose dans son API : dépendance de compilation.
    api(project(":core"))
    testImplementation(libs.archunit)
}
