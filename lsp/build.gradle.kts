plugins {
    id("java-library")
    `maven-publish`
}

// La publication Maven : le groupe et la version partagés
// (gradle.properties : pigmaGroup, pigmaVersion — le portail Central
// côté propriétaire, JitPack remappe le group au sien et construit le
// dépôt sur demande : com.github.jjoblab.Pigma:lsp:TAG, les dépendances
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
        register<MavenPublication>("lsp") {
            groupId = project.property("pigmaGroup").toString()
            artifactId = "pigma-lsp"
            version = project.property("pigmaVersion").toString()

            from(components.getByName("java"))
        }
    }
}

dependencies {
    // Le client LSP convertit les positions du protocole (ligne,
    // colonne UTF-16) en offsets du tampon : la dépendance est
    // déclarée, l'hôte n'ajoute que :editor (qui l'expose). lsp4j
    // porte le protocole et le JSON-RPC (gson en transitif) — la
    // seule dépendance extérieure du dépôt, décision du propriétaire
    // au chantier 26 : le client ne réécrit plus le protocole.
    api(project(":core"))
    api(libs.lsp4j)
    api(libs.lsp4j.jsonrpc)
    // gson ÉPINGLÉ : lsp4j le veut en intervalle, le chiffre exact
    // l'y fixe (un build repris reprend sa Gson — le rapport
    // d'analyse y voyait une version non figée)
    api(libs.gson)
    testImplementation(libs.archunit)
}
