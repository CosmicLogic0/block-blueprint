package dev.buildblueprint.core;

/** Which empty cells of a build are indoors: closed off from the outside by the build's own blocks (rooms, attics, cellars). */
public final class Inside {
    private Inside() {}

    /** One flag per cell (same order as Blueprint.cells). Air that touches the edge or the top of the box is outside, and so is all air joined to it. */
    public static boolean[] of(Blueprint bp) {
        int n = bp.cells.length;
        boolean[] out = new boolean[n];   // true = reached from outside
        int[] stack = new int[Math.max(16, Math.min(n, 4096))];
        int top = 0;
        int W = bp.sx, D = bp.sz, H = bp.sy, A = W * D;
        for (int i = 0; i < n; i++) {
            if (bp.cells[i] != 0 || out[i]) continue;
            int x = i % W, z = (i / W) % D, y = i / A;
            if (x != 0 && z != 0 && x != W - 1 && z != D - 1 && y != H - 1) continue;
            out[i] = true;
            if (top == stack.length) stack = java.util.Arrays.copyOf(stack, stack.length * 2);
            stack[top++] = i;
            while (top > 0) {
                int c = stack[--top], cx = c % W, cz = (c / W) % D, cy = c / A;
                for (int k = 0; k < 6; k++) {
                    int m;
                    if (k == 0) { if (cx == 0) continue; m = c - 1; } else if (k == 1) { if (cx == W - 1) continue; m = c + 1; }
                    else if (k == 2) { if (cz == 0) continue; m = c - W; } else if (k == 3) { if (cz == D - 1) continue; m = c + W; }
                    else if (k == 4) { if (cy == 0) continue; m = c - A; } else { if (cy == H - 1) continue; m = c + A; }
                    if (out[m] || bp.cells[m] != 0) continue;
                    out[m] = true;
                    if (top == stack.length) stack = java.util.Arrays.copyOf(stack, stack.length * 2);
                    stack[top++] = m;
                }
            }
        }
        boolean[] in = new boolean[n];
        for (int i = 0; i < n; i++) in[i] = bp.cells[i] == 0 && !out[i];
        return in;
    }
}
