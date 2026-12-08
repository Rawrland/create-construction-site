package dev.rawrland.constructionsite.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import javax.annotation.Nullable;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.world.phys.Vec3;

/**
 * Draws plated surfaces in code from the mod's base materials (use-plated-textures): a material's
 * plain fill repeated once per block, never stretched, and its frame (outline, then bevel) taken
 * pixel for pixel from the edges of the material's framed block texture, along the edges that are
 * the surface's real edges. So every block drawn in code looks like the plating blocks and follows
 * them when a material's texture changes, without textures of its own per colour.
 *
 * A surface lies in a plane: a point given in pixels (a, b) lies at origin + a * aStep + b * bStep.
 * "Up" in the texture is toward higher b: texel row 0 lies at the high-b edge of a tile. The fill's
 * tiles start at a = 0 and b = 0, so the place of the origin decides where the fill's grain lies.
 * Set the plane with {@link #on} before drawing; the tools ({@link ToolPainter}) and the bars
 * ({@link HydraulicCylinderRenderer.Prism}) each set it for every face they draw.
 */
final class PlatedSurface {

    /** How wide the frame round a surface is, in pixels: the texture's outline plus its bevel. */
    static final float BORDER = 2.0F;
    static final float TILE = 16.0F;
    /** How much of a connected texture's edge is kept at a surface's real edge, in pixels: the frame of Create's casings. */
    private static final float CONNECTED_BORDER = 5.0F;

    private final VertexConsumer buffer;
    private final PoseStack.Pose pose;
    private final int light;
    private int red = 255;
    private int green = 255;
    private int blue = 255;
    private boolean turned;
    @Nullable
    private ConnectedLook connected;
    // The plane: origin, one pixel along a, one pixel along b, the normal.
    private float ox, oy, oz, ax, ay, az, bx, by, bz, nx, ny, nz;

    PlatedSurface(VertexConsumer buffer, PoseStack.Pose pose, int light) {
        this.buffer = buffer;
        this.pose = pose;
        this.light = light;
    }

    /** The plane to draw in: its origin, one pixel along a and along b, and its normal. */
    PlatedSurface on(float ox, float oy, float oz, float ax, float ay, float az,
                     float bx, float by, float bz, float nx, float ny, float nz) {
        this.ox = ox;
        this.oy = oy;
        this.oz = oz;
        this.ax = ax;
        this.ay = ay;
        this.az = az;
        this.bx = bx;
        this.by = by;
        this.bz = bz;
        this.nx = nx;
        this.ny = ny;
        this.nz = nz;
        return this;
    }

    /** As above, from vectors: aStep and bStep are one pixel long. */
    PlatedSurface on(Vec3 origin, Vec3 aStep, Vec3 bStep, Vec3 normal) {
        return on((float) origin.x, (float) origin.y, (float) origin.z, (float) aStep.x, (float) aStep.y,
            (float) aStep.z, (float) bStep.x, (float) bStep.y, (float) bStep.z, (float) normal.x, (float) normal.y,
            (float) normal.z);
    }

    /** The colour the textures are tinted with, as {red, green, blue} (white: as they are). */
    PlatedSurface colour(int[] colour) {
        red = colour[0];
        green = colour[1];
        blue = colour[2];
        return this;
    }

    /** True lays the fill's texture on its side: its "up" then runs along a instead of b (a lying log on a copycat tool). */
    PlatedSurface turned(boolean turned) {
        this.turned = turned;
        return this;
    }

    /** The connected textures to draw surfaces with from now on (a copied casing), or null for none. */
    PlatedSurface connected(@Nullable ConnectedLook connected) {
        this.connected = connected;
        return this;
    }

    // ------------------------------------------------------------ plain tiling

    /** A rectangle covered with one texture, repeated once per block on the plane's grid, never stretched. */
    void fill(TextureAtlasSprite sprite, float a0, float a1, float b0, float b1) {
        if (connected != null) {
            // Surrounded on all sides: the texture's inside, without a frame.
            tiles(ConnectedLook.ALL, a0, a1, b0, b1);
            return;
        }
        if (a1 - a0 < 0.001F || b1 - b0 < 0.001F) {
            return;
        }
        for (float aFrom = a0; aFrom < a1 - 0.001F; ) {
            float aTileStart = (float) Math.floor(aFrom / TILE + 0.0001F) * TILE;
            float aTo = Math.min(a1, aTileStart + TILE);
            for (float bFrom = b0; bFrom < b1 - 0.001F; ) {
                float bTileStart = (float) Math.floor(bFrom / TILE + 0.0001F) * TILE;
                float bTo = Math.min(b1, bTileStart + TILE);
                if (turned) {
                    turnedRegion(sprite, aFrom, aTo, bFrom, bTo,
                        bFrom - bTileStart, bTo - bTileStart, TILE - (aFrom - aTileStart), TILE - (aTo - aTileStart));
                    bFrom = bTo;
                    continue;
                }
                // Texel columns from the left, texel rows from the top (the texture's top is up).
                region(sprite, aFrom, aTo, bFrom, bTo,
                    aFrom - aTileStart, aTo - aTileStart, TILE - (bTo - bTileStart), TILE - (bFrom - bTileStart));
                bFrom = bTo;
            }
            aFrom = aTo;
        }
    }

    // ---------------------------------------------------------- plated look

    /** A rectangular surface of a material, with a frame all round. */
    void rect(ToolPainter.Material m, float a0, float a1, float b0, float b1) {
        cell(m, a0, a1, b0, b1, true, true, true, true, false, false, false, false);
    }

    /** A rectangular surface framed only along the given edges (left: low a, bottom: low b). */
    void rect(ToolPainter.Material m, float a0, float a1, float b0, float b1,
              boolean left, boolean right, boolean bottom, boolean top) {
        cell(m, a0, a1, b0, b1, left, right, bottom, top, false, false, false, false);
    }

    /**
     * A surface made of a grid of cells, of which some are filled. The fill runs
     * across all filled cells; the frame follows the outline of the filled cells.
     *
     * @param aEdges the cell edges along a, rising
     * @param bEdges the cell edges along b, rising
     * @param filled filled[i][j] for the cell between aEdges[i], aEdges[i+1] and bEdges[j], bEdges[j+1]
     */
    void panel(ToolPainter.Material m, float[] aEdges, float[] bEdges, boolean[][] filled) {
        int na = aEdges.length - 1;
        int nb = bEdges.length - 1;
        for (int i = 0; i < na; i++) {
            for (int j = 0; j < nb; j++) {
                if (!filled[i][j]) {
                    continue;
                }
                boolean left = !has(filled, i - 1, j);
                boolean right = !has(filled, i + 1, j);
                boolean bottom = !has(filled, i, j - 1);
                boolean top = !has(filled, i, j + 1);
                cell(m, aEdges[i], aEdges[i + 1], bEdges[j], bEdges[j + 1],
                    left, right, bottom, top,
                    !left && !bottom && !has(filled, i - 1, j - 1),
                    !right && !bottom && !has(filled, i + 1, j - 1),
                    !left && !top && !has(filled, i - 1, j + 1),
                    !right && !top && !has(filled, i + 1, j + 1));
            }
        }
    }

    private static boolean has(boolean[][] filled, int i, int j) {
        return i >= 0 && j >= 0 && i < filled.length && j < filled[i].length && filled[i][j];
    }

    /**
     * One cell of a surface: the fill in the middle, a frame strip along every
     * open edge, a frame corner where two open edges meet, and a single outline
     * pixel at an inner corner (where the outline turns inward around a missing
     * diagonal neighbour), so the outline never has a gap.
     */
    void cell(ToolPainter.Material m, float a0, float a1, float b0, float b1,
              boolean left, boolean right, boolean bottom, boolean top,
              boolean innerBottomLeft, boolean innerBottomRight, boolean innerTopLeft, boolean innerTopRight) {
        if (a1 - a0 < 0.001F || b1 - b0 < 0.001F) {
            return;
        }
        if (connected != null) {
            connectedCell(a0, a1, b0, b1, left, right, bottom, top,
                innerBottomLeft, innerBottomRight, innerTopLeft, innerTopRight);
            return;
        }
        if (m.frame() == null) {
            fill(m.fill(), a0, a1, b0, b1);
            return;
        }
        TextureAtlasSprite frame = m.frame();
        // The frame is as wide everywhere; only a cell too small for it gets a narrower one, and then
        // only if it has a frame on both sides. So the frame lines of a stepped panel meet cleanly.
        float ba = Math.min(BORDER, (a1 - a0) / (left && right ? 2.0F : 1.0F));
        float bb = Math.min(BORDER, (b1 - b0) / (bottom && top ? 2.0F : 1.0F));
        // Where the middle part starts and ends.
        float ia0 = left ? a0 + ba : a0;
        float ia1 = right ? a1 - ba : a1;
        float ib0 = bottom ? b0 + bb : b0;
        float ib1 = top ? b1 - bb : b1;

        // Frame strips. Texel columns 6 to 10 and rows 6 to 10 are the even middle
        // of the frame's sides; stretching them along an edge looks the same as repeating them.
        if (left) {
            region(frame, a0, ia0, ib0, ib1, 0, ba, 6, 10);
        }
        if (right) {
            region(frame, ia1, a1, ib0, ib1, TILE - ba, TILE, 6, 10);
        }
        if (bottom) {
            region(frame, ia0, ia1, b0, ib0, 6, 10, TILE - bb, TILE);
        }
        if (top) {
            region(frame, ia0, ia1, ib1, b1, 6, 10, 0, bb);
        }
        // Outer corners: the texture's own corners.
        if (left && bottom) {
            region(frame, a0, ia0, b0, ib0, 0, ba, TILE - bb, TILE);
        }
        if (right && bottom) {
            region(frame, ia1, a1, b0, ib0, TILE - ba, TILE, TILE - bb, TILE);
        }
        if (left && top) {
            region(frame, a0, ia0, ib1, b1, 0, ba, 0, bb);
        }
        if (right && top) {
            region(frame, ia1, a1, ib1, b1, TILE - ba, TILE, 0, bb);
        }

        // The middle, with a one-pixel outline dot cut out at each inner corner.
        float dot = Math.min(1.0F, Math.min((ia1 - ia0) / 2.0F, (ib1 - ib0) / 2.0F));
        boolean lowRow = innerBottomLeft || innerBottomRight;
        boolean highRow = innerTopLeft || innerTopRight;
        float midB0 = lowRow ? ib0 + dot : ib0;
        float midB1 = highRow ? ib1 - dot : ib1;
        fill(m.fill(), ia0, ia1, midB0, midB1);
        if (lowRow) {
            cornerRow(m, ia0, ia1, ib0, midB0, dot, innerBottomLeft, innerBottomRight);
        }
        if (highRow) {
            cornerRow(m, ia0, ia1, midB1, ib1, dot, innerTopLeft, innerTopRight);
        }
    }

    /**
     * A rectangle all in the material's outline colour (the frame texture's outermost column),
     * for rims too thin to hold a frame and a fill, such as the bucket's front ring or the rim
     * round the boom's shaft socket.
     */
    void outline(ToolPainter.Material m, float a0, float a1, float b0, float b1) {
        if (m.frame() == null) {
            fill(m.fill(), a0, a1, b0, b1);
            return;
        }
        region(m.frame(), a0, a1, b0, b1, 0, 1, 7, 8);
    }

    /**
     * A strip along one edge of a surface in the look of the material's frame at that edge: the
     * outline at the edge, then the bevel (light where the frame is light, at a low a or a high b;
     * dark at a high a or a low b), then fill. The strip's width runs across a (acrossA) or across b,
     * with its edge at the low or the high side. Each line comes from one texel of the frame, so it
     * runs clean along the whole strip (owner, 27 November 2026: the bucket's lip "from the dark
     * grey block, the metal edge").
     */
    void edge(ToolPainter.Material m, float a0, float a1, float b0, float b1, boolean acrossA, boolean edgeAtLow) {
        if (m.frame() == null) {
            fill(m.fill(), a0, a1, b0, b1);
            return;
        }
        float width = acrossA ? a1 - a0 : b1 - b0;
        if (acrossA) {
            // Columns: outline 0 and light bevel 1 at a low edge; outline 15 and dark bevel 14 at a high one.
            region(m.frame(), a0, a1, b0, b1, edgeAtLow ? 0 : TILE - width, edgeAtLow ? width : TILE, 7, 8);
        } else {
            // Rows from the top at high b: outline 0 and light bevel 1 at a high edge; 15 and 14 at a low one.
            region(m.frame(), a0, a1, b0, b1, 7, 8, edgeAtLow ? TILE - width : 0, edgeAtLow ? TILE : width);
        }
    }

    /**
     * Only the frame of a rectangle, width w all round, in the look of the material's frame: its
     * corners straight from the frame texture's corners, its sides as clean edge strips.
     */
    void ring(ToolPainter.Material m, float a0, float a1, float b0, float b1, float w) {
        if (connected != null) {
            connectedFrame(a0, a1, b0, b1, w, w, true, true, true, true);
            return;
        }
        if (m.frame() == null) {
            fill(m.fill(), a0, a1, b0, b0 + w);
            fill(m.fill(), a0, a1, b1 - w, b1);
            fill(m.fill(), a0, a0 + w, b0 + w, b1 - w);
            fill(m.fill(), a1 - w, a1, b0 + w, b1 - w);
            return;
        }
        // Corners: top left, top right, bottom left, bottom right of the texture.
        region(m.frame(), a0, a0 + w, b1 - w, b1, 0, w, 0, w);
        region(m.frame(), a1 - w, a1, b1 - w, b1, TILE - w, TILE, 0, w);
        region(m.frame(), a0, a0 + w, b0, b0 + w, 0, w, TILE - w, TILE);
        region(m.frame(), a1 - w, a1, b0, b0 + w, TILE - w, TILE, TILE - w, TILE);
        // Sides between them.
        edge(m, a0 + w, a1 - w, b1 - w, b1, false, false);
        edge(m, a0 + w, a1 - w, b0, b0 + w, false, true);
        edge(m, a0, a0 + w, b0 + w, b1 - w, true, true);
        edge(m, a1 - w, a1, b0 + w, b1 - w, true, false);
    }

    // ------------------------------------------------------ connected textures

    /**
     * As {@link #cell}, with a copied block's connected textures: its inside across the middle, its frame
     * along the open edges. The frame lies at the surface's real edge, also where that is not the edge of a
     * block (inside the bucket), so it is never cut off.
     */
    private void connectedCell(float a0, float a1, float b0, float b1,
                               boolean left, boolean right, boolean bottom, boolean top,
                               boolean innerBottomLeft, boolean innerBottomRight, boolean innerTopLeft, boolean innerTopRight) {
        float ba = Math.min(CONNECTED_BORDER, (a1 - a0) / (left && right ? 2.0F : 1.0F));
        float bb = Math.min(CONNECTED_BORDER, (b1 - b0) / (bottom && top ? 2.0F : 1.0F));
        connectedFrame(a0, a1, b0, b1, ba, bb, left, right, bottom, top);
        float ia0 = left ? a0 + ba : a0;
        float ia1 = right ? a1 - ba : a1;
        float ib0 = bottom ? b0 + bb : b0;
        float ib1 = top ? b1 - bb : b1;

        // The middle, with a corner of frame where the outline turns inward.
        float d = Math.min(CONNECTED_BORDER, Math.min((ia1 - ia0) / 2.0F, (ib1 - ib0) / 2.0F));
        float midB0 = innerBottomLeft || innerBottomRight ? ib0 + d : ib0;
        float midB1 = innerTopLeft || innerTopRight ? ib1 - d : ib1;
        tiles(ConnectedLook.ALL, ia0, ia1, midB0, midB1);
        tiles(ConnectedLook.ALL, innerBottomLeft ? ia0 + d : ia0, innerBottomRight ? ia1 - d : ia1, ib0, midB0);
        tiles(ConnectedLook.ALL, innerTopLeft ? ia0 + d : ia0, innerTopRight ? ia1 - d : ia1, midB1, ib1);
        if (innerBottomLeft) {
            area(ConnectedLook.ALL & ~ConnectedLook.BOTTOM_LEFT, ia0, ia0 + d, ib0, midB0, 0, d, TILE - d, TILE);
        }
        if (innerBottomRight) {
            area(ConnectedLook.ALL & ~ConnectedLook.BOTTOM_RIGHT, ia1 - d, ia1, ib0, midB0, TILE - d, TILE, TILE - d, TILE);
        }
        if (innerTopLeft) {
            area(ConnectedLook.ALL & ~ConnectedLook.TOP_LEFT, ia0, ia0 + d, midB1, ib1, 0, d, 0, d);
        }
        if (innerTopRight) {
            area(ConnectedLook.ALL & ~ConnectedLook.TOP_RIGHT, ia1 - d, ia1, midB1, ib1, TILE - d, TILE, 0, d);
        }
    }

    /** The frame along the open edges of a rectangle, wa wide at its left and right and wb at its bottom and top. */
    private void connectedFrame(float a0, float a1, float b0, float b1, float wa, float wb,
                                boolean left, boolean right, boolean bottom, boolean top) {
        int noLeft = ConnectedLook.ALL & ~(ConnectedLook.LEFT | ConnectedLook.BOTTOM_LEFT | ConnectedLook.TOP_LEFT);
        int noRight = ConnectedLook.ALL & ~(ConnectedLook.RIGHT | ConnectedLook.BOTTOM_RIGHT | ConnectedLook.TOP_RIGHT);
        int noBottom = ConnectedLook.ALL & ~(ConnectedLook.BOTTOM | ConnectedLook.BOTTOM_LEFT | ConnectedLook.BOTTOM_RIGHT);
        int noTop = ConnectedLook.ALL & ~(ConnectedLook.TOP | ConnectedLook.TOP_LEFT | ConnectedLook.TOP_RIGHT);
        float ia0 = left ? a0 + wa : a0;
        float ia1 = right ? a1 - wa : a1;
        float ib0 = bottom ? b0 + wb : b0;
        float ib1 = top ? b1 - wb : b1;
        // Sides, block by block along the edge.
        for (float from = ib0; from < ib1 - 0.001F; ) {
            float start = (float) Math.floor(from / TILE + 0.0001F) * TILE;
            float to = Math.min(ib1, start + TILE);
            if (left) {
                area(noLeft, a0, ia0, from, to, 0, wa, TILE - (to - start), TILE - (from - start));
            }
            if (right) {
                area(noRight, ia1, a1, from, to, TILE - wa, TILE, TILE - (to - start), TILE - (from - start));
            }
            from = to;
        }
        for (float from = ia0; from < ia1 - 0.001F; ) {
            float start = (float) Math.floor(from / TILE + 0.0001F) * TILE;
            float to = Math.min(ia1, start + TILE);
            if (bottom) {
                area(noBottom, from, to, b0, ib0, from - start, to - start, TILE - wb, TILE);
            }
            if (top) {
                area(noTop, from, to, ib1, b1, from - start, to - start, 0, wb);
            }
            from = to;
        }
        // Corners.
        if (left && bottom) {
            area(noLeft & noBottom, a0, ia0, b0, ib0, 0, wa, TILE - wb, TILE);
        }
        if (right && bottom) {
            area(noRight & noBottom, ia1, a1, b0, ib0, TILE - wa, TILE, TILE - wb, TILE);
        }
        if (left && top) {
            area(noLeft & noTop, a0, ia0, ib1, b1, 0, wa, 0, wb);
        }
        if (right && top) {
            area(noRight & noTop, ia1, a1, ib1, b1, TILE - wa, TILE, 0, wb);
        }
    }

    /** A rectangle covered with one tile of the connected textures, repeated once per block. */
    private void tiles(int neighbours, float a0, float a1, float b0, float b1) {
        for (float aFrom = a0; aFrom < a1 - 0.001F; ) {
            float aStart = (float) Math.floor(aFrom / TILE + 0.0001F) * TILE;
            float aTo = Math.min(a1, aStart + TILE);
            for (float bFrom = b0; bFrom < b1 - 0.001F; ) {
                float bStart = (float) Math.floor(bFrom / TILE + 0.0001F) * TILE;
                float bTo = Math.min(b1, bStart + TILE);
                area(neighbours, aFrom, aTo, bFrom, bTo,
                    aFrom - aStart, aTo - aStart, TILE - (bTo - bStart), TILE - (bFrom - bStart));
                bFrom = bTo;
            }
            aFrom = aTo;
        }
    }

    /** As {@link #region}, from a tile of the connected textures. */
    private void area(int neighbours, float a0, float a1, float b0, float b1,
                      float c0, float c1, float r0, float r1) {
        if (a1 - a0 < 0.001F || b1 - b0 < 0.001F) {
            return;
        }
        float[] tile = connected.tile(neighbours);
        float uSpan = tile[1] - tile[0];
        float vSpan = tile[3] - tile[2];
        float u0 = tile[0] + uSpan * c0 / TILE;
        float u1 = tile[0] + uSpan * c1 / TILE;
        float vHigh = tile[2] + vSpan * r0 / TILE;
        float vLow = tile[2] + vSpan * r1 / TILE;
        vertex(a0, b0, u0, vLow);
        vertex(a1, b0, u1, vLow);
        vertex(a1, b1, u1, vHigh);
        vertex(a0, b1, u0, vHigh);
    }

    /** A thin row of fill with an outline dot at its left end, its right end, or both. */
    private void cornerRow(ToolPainter.Material m, float a0, float a1, float b0, float b1,
                           float dot, boolean dotLeft, boolean dotRight) {
        float fillFrom = dotLeft ? a0 + dot : a0;
        float fillTo = dotRight ? a1 - dot : a1;
        fill(m.fill(), fillFrom, fillTo, b0, b1);
        // The outline colour: the frame texture's outermost column, halfway down.
        if (dotLeft) {
            region(m.frame(), a0, fillFrom, b0, b1, 0, 1, 7, 8);
        }
        if (dotRight) {
            region(m.frame(), fillTo, a1, b0, b1, 0, 1, 7, 8);
        }
    }

    // ------------------------------------------------------------------ quads

    /**
     * One quad showing a part of a texture: texel columns c0 to c1 from the left
     * across a, texel rows r0 to r1 from the top (r0 at high b, r1 at low b).
     */
    private void region(TextureAtlasSprite sprite, float a0, float a1, float b0, float b1,
                        float c0, float c1, float r0, float r1) {
        if (a1 - a0 < 0.001F || b1 - b0 < 0.001F) {
            return;
        }
        float uSpan = sprite.getU1() - sprite.getU0();
        float vSpan = sprite.getV1() - sprite.getV0();
        float u0 = sprite.getU0() + uSpan * c0 / TILE;
        float u1 = sprite.getU0() + uSpan * c1 / TILE;
        float vHigh = sprite.getV0() + vSpan * r0 / TILE;
        float vLow = sprite.getV0() + vSpan * r1 / TILE;
        vertex(a0, b0, u0, vLow);
        vertex(a1, b0, u1, vLow);
        vertex(a1, b1, u1, vHigh);
        vertex(a0, b1, u0, vHigh);
    }

    /** As region, with the texture on its side: texel columns c0 to c1 across b, texel rows r0 to r1 across a. */
    private void turnedRegion(TextureAtlasSprite sprite, float a0, float a1, float b0, float b1,
                              float c0, float c1, float r0, float r1) {
        float uSpan = sprite.getU1() - sprite.getU0();
        float vSpan = sprite.getV1() - sprite.getV0();
        float u0 = sprite.getU0() + uSpan * c0 / TILE;
        float u1 = sprite.getU0() + uSpan * c1 / TILE;
        float v0 = sprite.getV0() + vSpan * r0 / TILE;
        float v1 = sprite.getV0() + vSpan * r1 / TILE;
        vertex(a0, b0, u0, v0);
        vertex(a1, b0, u0, v1);
        vertex(a1, b1, u1, v1);
        vertex(a0, b1, u1, v0);
    }

    private void vertex(float a, float b, float u, float v) {
        buffer.addVertex(pose, ox + a * ax + b * bx, oy + a * ay + b * by, oz + a * az + b * bz)
            .setColor(red, green, blue, 255)
            .setUv(u, v)
            .setOverlay(OverlayTexture.NO_OVERLAY)
            .setLight(light)
            .setNormal(pose, nx, ny, nz);
    }
}
