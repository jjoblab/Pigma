package jo.pigma.lsp.codelsp;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Comparator;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * La résolution des distributions autonomes des serveurs de langage du
 * dépôt jjoblab/code-lsp : un zip par serveur (lspjava, lspkotlin,
 * lspxml — bin, lib, licences, LISEZMOI) attaché à la release GitHub
 * publique du dépôt, téléchargeable sans jeton.
 *
 * <p>Ordre de résolution : la variable d'environnement
 * {@code CODELSP_DISTS} d'abord (un répertoire qui CONTIENT les trois
 * distributions extraites — le cas d'un build local du dépôt), le
 * cache local ensuite (un téléchargement ne se refait jamais), le
 * téléchargement de la release enfin. Introuvable, la résolution rend
 * null et le test qui l'appelle s'ignore : le build reste vert là où
 * le réseau ou la release manquent.</p>
     */
final class CodeLspServers {

    /** Le serveur Java du dépôt code-lsp. */
    static final String JAVA = "lspjava";

    /** Le serveur Kotlin du dépôt code-lsp. */
    static final String KOTLIN = "lspkotlin";

    /** Le serveur XML du dépôt code-lsp. */
    static final String XML = "lspxml";

    /** La version publiée par défaut, surchargée par CODELSP_VERSION. */
    private static final String PUBLISHED_VERSION = "2.1.0";

    private CodeLspServers() {
    }

    /**
     * La distribution d'un serveur, extraite et prête à lancer.
     *
     * @param serverName le nom du serveur (lspjava, lspkotlin, lspxml)
     * @return le répertoire racine de la distribution, null si introuvable
     */
    static Path distribution(String serverName) {
        String explicit = System.getenv("CODELSP_DISTS");
        if (explicit != null && !explicit.isBlank()) {
            Path dist = Path.of(explicit.trim()).toAbsolutePath().resolve(serverName);
            if (jar(dist, serverName) != null) {
                return dist;
            }
        }
        Path cache = cacheRoot().resolve(serverName + "-" + version());
        if (jar(cache, serverName) != null) {
            return cache;
        }
        try {
            Path zip = cacheRoot().resolve(serverName + "-" + version() + ".zip");
            Files.createDirectories(cacheRoot());
            download(releaseUrl(serverName), zip);
            unzip(zip, cache);
            return jar(cache, serverName) == null ? null : cache;
        } catch (IOException | InterruptedException problem) {
            return null;
        }
    }

    /**
     * Le jar exécutable d'un serveur dans sa distribution.
     *
     * @param dist la racine de la distribution
     * @param serverName le nom du serveur
     * @return le chemin du jar, null si absent
     */
    static Path jar(Path dist, String serverName) {
        Path candidate = dist.resolve("lib").resolve(serverName + ".jar");
        return Files.isRegularFile(candidate) ? candidate : null;
    }

    /**
     * Le jar de la bibliothèque standard Kotlin dans la distribution du
     * serveur Kotlin : le moteur se nourrit d'un jar de classpath pour
     * analyser du vrai code (l'option --jar du serveur).
     *
     * @param dist la racine de la distribution lspkotlin
     * @return le chemin du jar de la stdlib, null si absent
     */
    static Path kotlinStdlibJar(Path dist) {
        try (Stream<Path> jars = Files.list(dist.resolve("lib"))) {
            Optional<Path> found = jars
                    .filter(path -> path.getFileName().toString().startsWith("kotlin-stdlib"))
                    .filter(path -> path.getFileName().toString().endsWith(".jar"))
                    .min(Comparator.comparing(path -> path.getFileName().toString()));
            return found.orElse(null);
        } catch (IOException problem) {
            return null;
        }
    }

    /**
     * L'adresse publique de l'archive d'un serveur sur la release GitHub.
     *
     * @param serverName le nom du serveur
     * @return l'URL de téléchargement, sans jeton
     */
    private static String releaseUrl(String serverName) {
        return String.format(Locale.ROOT,
                "https://github.com/jjoblab/code-lsp/releases/download/v%s/%s-%s.zip",
                version(), serverName, version());
    }

    /**
     * La version visée : la variable d'environnement CODELSP_VERSION
     * surcharge la version publiée par défaut.
     *
     * @return le numéro de version, sans « v »
     */
    private static String version() {
        String explicit = System.getenv("CODELSP_VERSION");
        return explicit == null || explicit.isBlank() ? PUBLISHED_VERSION : explicit.trim();
    }

    /**
     * Le répertoire de cache, sous build/ du module : un
     * téléchargement ne se refait jamais d'un lancement à l'autre.
     *
     * @return le répertoire (créé par l'appelant au besoin)
     */
    private static Path cacheRoot() {
        // ABSOLU : le processus du serveur tourne dans le répertoire du
        // projet analysé — un chemin relatif y deviendrait introuvable
        return Path.of("build", "codelsp-cache").toAbsolutePath();
    }

    /**
     * Le téléchargement d'une archive publique, redirections suivies.
     *
     * @param url l'adresse de l'archive
     * @param target le fichier local à écrire
     * @throws IOException si le réseau ou le disque échoue
     * @throws InterruptedException si le fil est interrompu
     */
    private static void download(String url, Path target) throws IOException, InterruptedException {
        HttpClient client = HttpClient.newBuilder()
                .followRedirects(HttpClient.Redirect.NORMAL)
                .connectTimeout(Duration.ofSeconds(30))
                .build();
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofMinutes(5))
                .GET()
                .build();
        client.send(request, HttpResponse.BodyHandlers.ofFile(target));
    }

    /**
     * L'extraction d'une archive zip, entrées protégées contre la
     * traversée de répertoire (aucune entrée ne sort de la cible).
     *
     * @param zip l'archive locale
     * @param target le répertoire d'extraction
     * @throws IOException si l'archive ou le disque échoue
     */
    private static void unzip(Path zip, Path target) throws IOException {
        Path normalized = target.toAbsolutePath().normalize();
        try (ZipInputStream stream = new ZipInputStream(Files.newInputStream(zip))) {
            ZipEntry entry;
            while ((entry = stream.getNextEntry()) != null) {
                Path out = normalized.resolve(entry.getName()).normalize();
                if (!out.startsWith(normalized)) {
                    throw new IOException("entrée hors cible : " + entry.getName());
                }
                if (entry.isDirectory()) {
                    Files.createDirectories(out);
                } else {
                    Files.createDirectories(out.getParent());
                    Files.copy(stream, out,
                            java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                }
            }
        }
    }
}
