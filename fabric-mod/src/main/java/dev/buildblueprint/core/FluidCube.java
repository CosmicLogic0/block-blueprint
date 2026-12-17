package dev.buildblueprint.core;

/** The corners of a water / lava ghost: a cube (shorter on top, like a real source block) textured with the still-fluid picture. */
public final class FluidCube {
    private FluidCube() {}

    /** Gets each corner: position inside the block, texture spot and the face's normal. */
    public interface Sink { void vertex(float x, float y, float z, float u, float v, float nx, float ny, float nz); }

    // per face (down, up, north, south, west, east — Minecraft's Direction order): 4 corners x (x, y-is-top, z)
    private static final int[][] FACES = {
        {0,0,1, 0,0,0, 1,0,0, 1,0,1},
        {0,1,0, 0,1,1, 1,1,1, 1,1,0},
        {1,1,0, 1,0,0, 0,0,0, 0,1,0},
        {0,1,1, 0,0,1, 1,0,1, 1,1,1},
        {0,1,0, 0,0,0, 0,0,1, 0,1,1},
        {1,1,1, 1,0,1, 1,0,0, 1,1,0},
    };
    private static final float[][] NORMALS = {{0,-1,0},{0,1,0},{0,0,-1},{0,0,1},{-1,0,0},{1,0,0}};

    /** hide: one bit per face (same order) not to draw; top: height of the top (0..1); u0..v1: the sprite's corners on the atlas. */
    public static void draw(int hide, float top, float u0, float u1, float v0, float v1, Sink s) {
        float[] us = {u0, u0, u1, u1}, vs = {v0, v1, v1, v0};
        for (int f = 0; f < 6; f++) {
            if ((hide >> f & 1) != 0) continue;
            int[] c = FACES[f]; float[] n = NORMALS[f];
            for (int i = 0; i < 4; i++)
                s.vertex(c[i * 3], c[i * 3 + 1] == 1 ? top : 0f, c[i * 3 + 2], us[i], vs[i], n[0], n[1], n[2]);
        }
    }
}
