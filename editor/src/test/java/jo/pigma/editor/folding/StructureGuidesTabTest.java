package jo.pigma.editor.folding;

import static org.junit.Assert.assertEquals;

import jo.pigma.core.TextBuffer;
import jo.pigma.syntax.Languages;
import jo.pigma.syntax.StructureDocument;
import jo.pigma.syntax.SyntaxDocument;

import org.junit.Test;

/**
 * Le taquet de l'hôte : la tabulation d'une ligne d'ouverture compte
 * au taquet posé (l'indentation du guide s'y aligne au même niveau
 * que l'éditeur qui la rend), la variante à cinq arguments garde le
 * taquet hérité de quatre.
 */
public final class StructureGuidesTabTest {

    /** Un bloc ouvert à la tabulation, refermé deux lignes plus bas. */
    private static final String BLOCK = "\tif (a) {\n    body\n}\n";

    /** Le harnais : la table des guides du bloc, au taquet donné. */
    private static StructureGuides tableOf(TextBuffer buffer,
            SyntaxDocument syntax, StructureDocument structure,
            int tabColumns) {
        return StructureGuides.of(buffer, syntax, structure, 0,
                buffer.getLineCount() - 1, tabColumns);
    }

    /** La table du bloc, posée au taquet hérité (quatre). */
    private static StructureGuides tableOfDefault(TextBuffer buffer,
            SyntaxDocument syntax, StructureDocument structure) {
        return StructureGuides.of(buffer, syntax, structure, 0,
                buffer.getLineCount() - 1);
    }

    /**
     * Le guide suit le taquet : la ligne d'ouverture vit à une
     * tabulation — sa marge s'aligne au taquet posé (deux compte
     * deux, quatre compte quatre, huit compte huit).
     */
    @Test
    public void theGuideFollowsTheHostTabStop() {
        TextBuffer buffer = TextBuffer.create(BLOCK);
        SyntaxDocument syntax = SyntaxDocument.open(buffer, Languages.JAVA);
        StructureDocument structure = StructureDocument.open(buffer, syntax);
        for (int tabColumns = 2; tabColumns <= 8; tabColumns += 2) {
            StructureGuides table = tableOf(buffer, syntax, structure,
                    tabColumns);
            assertEquals("la table porte son guide", 1, table.size());
            assertEquals("la marge compte le taquet " + tabColumns,
                    tabColumns, table.guide(0).column());
        }
    }

    /**
     * La variante à cinq arguments garde le taquet hérité : les hôtes
     * qui ne posent pas leur largeur de tabulation gardent
     * l'alignement d'avant.
     */
    @Test
    public void theFiveArgumentsOverloadKeepsTheLegacyStop() {
        TextBuffer buffer = TextBuffer.create(BLOCK);
        SyntaxDocument syntax = SyntaxDocument.open(buffer, Languages.JAVA);
        StructureDocument structure = StructureDocument.open(buffer, syntax);
        assertEquals("le taquet hérité demeure quatre",
                4, tableOfDefault(buffer, syntax, structure)
                        .guide(0).column());
    }

    /**
     * Les bornes du réglage : le taquet inférieur compte deux, le
     * supérieur huit — le compte y reste lisible aux deux bornes.
     */
    @Test
    public void theSettingKeepsReadableBounds() {
        TextBuffer buffer = TextBuffer.create(BLOCK);
        SyntaxDocument syntax = SyntaxDocument.open(buffer, Languages.JAVA);
        StructureDocument structure = StructureDocument.open(buffer, syntax);
        assertEquals("la borne basse", 2,
                tableOf(buffer, syntax, structure, 2).guide(0).column());
        assertEquals("la borne haute", 8,
                tableOf(buffer, syntax, structure, 8).guide(0).column());
    }
}
