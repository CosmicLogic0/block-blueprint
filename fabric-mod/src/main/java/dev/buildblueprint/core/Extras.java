package dev.buildblueprint.core;

import java.util.ArrayList;
import java.util.List;

/** A build's entities and block details as one line of text, to keep them next to a build code (which doesn't carry them). */
public final class Extras {
    private Extras() {}
    private static final char SEP = '\u0001', REC = '\u0002', FIELD = '\u0003';

    public static String encode(Blueprint bp) {
        StringBuilder sb = new StringBuilder();
        for (Blueprint.Ent e : bp.entities)
            sb.append('E').append(FIELD).append(e.type).append(FIELD).append(e.x).append(FIELD).append(e.y).append(FIELD).append(e.z)
              .append(FIELD).append(e.yaw).append(FIELD).append(e.item == null ? "" : e.item).append(REC);
        for (Blueprint.Detail d : bp.details) {
            sb.append('D').append(FIELD).append(d.x).append(FIELD).append(d.y).append(FIELD).append(d.z).append(FIELD).append(d.kind).append(FIELD);
            for (int i = 0; i < d.lines.length; i++) { if (i > 0) sb.append(SEP); sb.append(d.lines[i].replace(SEP, ' ').replace(REC, ' ').replace(FIELD, ' ')); }
            sb.append(REC);
        }
        return java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(sb.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    /** The build with the entities and details from encode() put back (the build as it is when that text is empty or broken). */
    public static Blueprint decode(Blueprint bp, String text) {
        if (bp == null || text == null || text.isEmpty()) return bp;
        try {
            String s = new String(java.util.Base64.getUrlDecoder().decode(text), java.nio.charset.StandardCharsets.UTF_8);
            List<Blueprint.Ent> ents = new ArrayList<>();
            List<Blueprint.Detail> dets = new ArrayList<>();
            for (String rec : s.split(String.valueOf(REC))) {
                if (rec.isEmpty()) continue;
                String[] f = rec.split(String.valueOf(FIELD), -1);
                if (f[0].equals("E") && f.length >= 7)
                    ents.add(new Blueprint.Ent(f[1], Double.parseDouble(f[2]), Double.parseDouble(f[3]), Double.parseDouble(f[4]), Float.parseFloat(f[5]), f[6].isEmpty() ? null : f[6]));
                else if (f[0].equals("D") && f.length >= 6)
                    dets.add(new Blueprint.Detail(Integer.parseInt(f[1]), Integer.parseInt(f[2]), Integer.parseInt(f[3]), f[4], f[5].split(String.valueOf(SEP), -1)));
            }
            return new Blueprint(bp.name, bp.sx, bp.sy, bp.sz, bp.palette, bp.cells, ents, dets);
        } catch (Exception e) { return bp; }
    }
}
