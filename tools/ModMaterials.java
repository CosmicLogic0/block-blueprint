import dev.buildblueprint.core.*;
import java.nio.file.*;
import java.util.*;

/**
 * Writes renderer/templates/mod-materials.tsv: which blocks every free build needs ("file, tab, item=count item=count"),
 * so the game can sort them by "I have the blocks". Run after the templates change:
 * mkdir -p /tmp/core && javac -d /tmp/core fabric-mod/src/main/java/dev/buildblueprint/core/*.java tools/ModMaterials.java && java -cp /tmp/core ModMaterials
 */
public class ModMaterials {
    public static void main(String[] a) throws Exception {
        Path t = Paths.get("renderer/templates");
        StringBuilder sb = new StringBuilder();
        int n = 0;
        for (String row : Files.readAllLines(t.resolve("mod-index.tsv"))) {
            String file = row.split("\t")[1];
            Blueprint bp = SchemCodec.read(Files.readAllBytes(t.resolve("schem").resolve(file)), file);
            Map<String, Integer> need = new TreeMap<>();
            for (int c : bp.cells) if (c > 0) {
                MaterialMap.Req r = MaterialMap.of(bp.palette[c - 1]);
                if (r != null) need.merge(r.itemId().replace("minecraft:", ""), r.count(), Integer::sum);
            }
            sb.append(file).append('\t');
            boolean first = true;
            for (Map.Entry<String, Integer> e : need.entrySet()) { if (!first) sb.append(' '); first = false; sb.append(e.getKey()).append('=').append(e.getValue()); }
            sb.append('\n'); n++;
        }
        Files.write(t.resolve("mod-materials.tsv"), sb.toString().getBytes("UTF-8"));
        System.out.println(n + " builds");
    }
}
