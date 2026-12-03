plugins {
    id("java-library")
    `maven-publish`
}

// La publication Maven : le groupe et la version partagés
// (gradle.properties : pigmaGroup, pigmaVersion — le portail Central
// côté propriétaire, JitPack remappe le group au sien et construit le
// dépôt sur demande : com.github.jjoblab.Pigma:core:TAG, les dépendances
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
        register<MavenPublication>("core") {
            groupId = project.property("pigmaGroup").toString()
            artifactId = "pigma-core"
            version = project.property("pigmaVersion").toString()

            from(components.getByName("java"))
        }
    }
}

dependencies {
    testImplementation(libs.archunit)
}
