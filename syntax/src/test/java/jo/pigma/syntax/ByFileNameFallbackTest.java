package jo.pigma.syntax;

import org.junit.Test;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;

/**
 * LA FRONTIÈRE DU CHANTIER 160 (le terrain du jour trois : « l'ouverture
 * d'un type de fichier non supporté crashe l'application ») : le registre
 * rend JAMAIS null — une extension inconnue sert la famille neutre, la
 * recette de la référence (sora-editor : la langue introuvable devient
 * l'EmptyLanguage, le fichier s'ouvre sans couleur plutôt que de tuer
 * l'atelier).
 */
public final class ByFileNameFallbackTest {

    /** L'INCONNU SERT LA FAMILLE NEUTRE : jamais null, toujours
     * éditable. */
    @Test
    public void unknownExtensionServesPlain() {
        assertSame("un png sert la famille neutre",
                Languages.PLAIN, Languages.byFileName("photo.png"));
        assertSame("un class sert la famille neutre",
                Languages.PLAIN, Languages.byFileName("Main.class"));
        assertSame("un jar sert la famille neutre",
                Languages.PLAIN, Languages.byFileName("libs.jar"));
        assertSame("sans extension, la famille neutre",
                Languages.PLAIN, Languages.byFileName("LICENSE"));
        assertSame("l'inconnu absolu, la famille neutre",
                Languages.PLAIN, Languages.byFileName("archive.zzz"));
    }

    /** LES CONNUS SONT CONNUS : le repli ne dérange pas les langages
     * livrés. */
    @Test
    public void knownExtensionsStillServeTheirLanguage() {
        assertSame(Languages.JAVA, Languages.byFileName("Main.java"));
        assertSame(Languages.KOTLIN, Languages.byFileName("Main.kt"));
        assertSame(Languages.KOTLIN, Languages.byFileName("build.gradle.kts"));
        assertSame(Languages.XML, Languages.byFileName("layout.xml"));
        assertSame(Languages.JSON, Languages.byFileName("data.json"));
        assertSame(Languages.YAML, Languages.byFileName("ci.yaml"));
        assertSame(Languages.PLAIN, Languages.byFileName("notes.txt"));
    }

    /** JAMAIS NULL, SUR TOUT LE SPECTRE : le contrat de la frontière. */
    @Test
    public void neverNullAcrossTheSpectrum() {
        for (String name : new String[] {
                "a.java", "b.kt", "c.xml", "d.json", "e.lua", "f.py",
                "g.js", "h.ts", "i.html", "j.css", "k.sql", "l.c",
                "m.cpp", "n.cs", "o.go", "p.rs", "q.swift", "r.php",
                "s.rb", "t.sh", "u.yaml", "v.toml", "w.ini", "x.txt",
                "y.png", "z.exe", "alpha", "beta.β", ".gitignore",
                "CHANGEMENTS.MD", "README.MARKDOWN"}) {
            assertNotNull("le registre ne rend jamais null : " + name,
                    Languages.byFileName(name));
        }
    }
}
