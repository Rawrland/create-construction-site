package dev.rawrland.constructionsite.client;

import javax.annotation.Nullable;
import net.minecraft.world.item.DyeColor;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.simibubi.create.AllBlocks;
import dev.rawrland.constructionsite.CreateConstructionSite;
import dev.rawrland.constructionsite.content.bucket.BucketGroup;
import dev.rawrland.constructionsite.content.tool.CopycatToolBlock;
import dev.rawrland.constructionsite.content.tool.ToolPaint;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Vec3i;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Draws the mod's tools in code: flat faces and boxes with textures.
 *
 * Coordinates are the tool's own, in pixels (1/16 block): x along the tool's
 * width, y up, z from the working side toward the back, counted from the anchor
 * block's front bottom left corner. The painter knows which way the tool is
 * turned, so the drawing code never has to think about directions.
 *
 * <b>Connected look.</b> A surface of a material is drawn like Create's
 * connected textures (item vaults, casings): one calm fill across the whole
 * surface, however many blocks it covers, and a frame only around its outer
 * edge. The fill is a plain texture repeated once per block, never stretched.
 * The frame is taken from the edges of the material's framed block texture.
 * A surface whose outline is not a rectangle (a side wall with steps) is given
 * as a grid of cells; the frame then follows the outline and leaves out the
 * edges between filled cells.
 *
 * Faces: a face "along" axis 0 looks along x, axis 1 along y, axis 2 along z.
 * It spans a (x for axes 1 and 2, z for axis 0) and b (y for axes 0 and 2, z for axis 1).
 * "Up" in the texture is toward higher b.
 */
final class ToolPainter {

    /**
     * A material: its plain fill and its framed block texture. A frame of null means no frame is drawn.
     * With a copied look (copycat tools) every side shows that block's own texture instead.
     */
    record Material(TextureAtlasSprite fill, @Nullable TextureAtlasSprite frame, @Nullable CopiedLook copied) {
        Material(TextureAtlasSprite fill, @Nullable TextureAtlasSprite frame) {
            this(fill, frame, null);
        }
    }

    /**
     * The body of a copycat tool without a look: Create's own empty copycat, so it matches all the others
     * (owner, 7 December 2026). Taken from the installed Create, not part of this mod.
     */
    static Material copycatBody() {
        return copied(AllBlocks.COPYCAT_BASE.getDefaultState());
    }

    /** The body of a copycat tool that looks like the given block: its texture once per block, like those blocks side by side. */
    static Material copied(BlockState state) {
        // The mod's own platings: one frame round the whole surface, exactly as on a painted tool.
        String plating = MetalBlockTextures.platingOf(state);
        if (plating != null) {
            return framed(plating);
        }
        CopiedLook look = CopiedLook.of(state);
        return new Material(look.side(1, 1).sprite(), null, look);
    }

    /*
     * The tools are drawn with the textures of the mod's plating blocks, so every part of a tool
     * looks like a block you can build with (owner, 20 October 2026). The names come from
     * MetalBlockTextures, which gives the same textures to the blocks.
     */

    /** The body of a tool: Brass Plating when bare, Brass Plating of its colour when painted. */
    static Material body(@Nullable DyeColor colour) {
        return framed(MetalBlockTextures.brassPlating(colour));
    }

    /**
     * The body of a tool by its block: its plating or paint, or on a copycat version the block it looks like
     * (null: no look yet). Everything else on a tool never changes (owner, 7 December 2026).
     */
    static Material body(Block block, @Nullable BlockState copied) {
        if (block instanceof CopycatToolBlock) {
            return copied == null ? copycatBody() : copied(copied);
        }
        return body(ToolPaint.of(block));
    }

    /**
     * Dark Steel Plating: frames, plates, pins and hinges, and the working edges (teeth, the blade's cutting
     * edge) on every version, so the bare tools match the painted ones (owner, 20 October 2026).
     */
    static final String DARK_STEEL = MetalBlockTextures.DARK_STEEL;

    // Box faces, for leaving faces out of a box.
    static final int FRONT = 1;   // z low
    static final int BACK = 2;    // z high
    static final int LEFT = 4;    // x low
    static final int RIGHT = 8;   // x high
    static final int BOTTOM = 16; // y low
    static final int TOP = 32;    // y high

    private final PlatedSurface surface;
    // The tool's own directions, one pixel long: right, up, back; and where pixel 0 lies.
    private final float rx, ry, rz, ux, uy, uz, bx, by, bz, wx, wy, wz;
    // The same, one block long, for the normals.
    private final Vec3i right, up, back;

    ToolPainter(VertexConsumer buffer, PoseStack.Pose pose, BucketGroup.Axes axes, int packedLight) {
        this.surface = new PlatedSurface(buffer, pose, packedLight);
        right = axes.right().getNormal();
        up = axes.up().getNormal();
        back = axes.back().getNormal();
        rx = right.getX() / 16.0F;
        ry = right.getY() / 16.0F;
        rz = right.getZ() / 16.0F;
        ux = up.getX() / 16.0F;
        uy = up.getY() / 16.0F;
        uz = up.getZ() / 16.0F;
        bx = back.getX() / 16.0F;
        by = back.getY() / 16.0F;
        bz = back.getZ() / 16.0F;
        // The anchor block's front bottom left corner, measured from the block's centre.
        wx = 0.5F - 0.5F * (right.getX() + up.getX() + back.getX());
        wy = 0.5F - 0.5F * (right.getY() + up.getY() + back.getY());
        wz = 0.5F - 0.5F * (right.getZ() + up.getZ() + back.getZ());
    }

    /** A material with a frame: textures "name" (framed) and "name_fill" (plain). */
    static Material framed(String name) {
        return new Material(sprite(texture(name + "_fill")), sprite(texture(name)));
    }

    /** A material without a frame, for small parts like teeth and pins. */
    static Material plain(String name) {
        return new Material(sprite(texture(name + "_fill")), null);
    }

    private static ResourceLocation texture(String name) {
        return ResourceLocation.fromNamespaceAndPath(CreateConstructionSite.MODID, "block/" + name);
    }

    /** A texture from the block atlas, where Minecraft puts every texture under textures/block. */
    static TextureAtlasSprite sprite(ResourceLocation texture) {
        return Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(texture);
    }

    /**
     * Sets the plated surface's plane to a face of the tool: along axis 0 (a = z, b = y), 1 (a = x,
     * b = z) or 2 (a = x, b = y), at the given tool pixel, looking toward facing (+1 or -1).
     */
    private PlatedSurface plane(int axis, int facing, float at) {
        return switch (axis) {
            case 0 -> surface.on(wx + at * rx, wy + at * ry, wz + at * rz, bx, by, bz, ux, uy, uz,
                facing * right.getX(), facing * right.getY(), facing * right.getZ());
            case 1 -> surface.on(wx + at * ux, wy + at * uy, wz + at * uz, rx, ry, rz, bx, by, bz,
                facing * up.getX(), facing * up.getY(), facing * up.getZ());
            default -> surface.on(wx + at * bx, wy + at * by, wz + at * bz, rx, ry, rz, ux, uy, uz,
                facing * back.getX(), facing * back.getY(), facing * back.getZ());
        };
    }

    /** The material as it shows on a face: for a copied look that side's texture, tint and direction. */
    private Material on(Material m, int axis, int facing) {
        return on(surface, m, axis, facing, CopiedLook.WHITE);
    }

    /** As above, for anything drawn with a plated surface, tinted with a colour on top. */
    static Material on(PlatedSurface surface, Material m, int axis, int facing, int[] colour) {
        if (m.copied() == null) {
            surface.colour(colour).turned(false).connected(null);
            return m;
        }
        CopiedLook.Side side = m.copied().side(axis, facing);
        int[] tint = side.tint();
        surface.colour(new int[] {tint[0] * colour[0] / 255, tint[1] * colour[1] / 255, tint[2] * colour[2] / 255})
            .turned(side.turned()).connected(side.connected());
        return new Material(side.sprite(), null);
    }

    // ------------------------------------------------------------ plain tiling

    /**
     * A face covered with one texture, repeated once per block on the grid that
     * starts at the anchor corner, never stretched. Used for fills and for the
     * bucket's content.
     */
    void face(TextureAtlasSprite sprite, int axis, int facing, float at,
              float a0, float a1, float b0, float b1) {
        plane(axis, facing, at).colour(CopiedLook.WHITE).turned(false).connected(null).fill(sprite, a0, a1, b0, b1);
    }

    // ---------------------------------------------------------- connected look

    /** A rectangular surface of a material, with a frame all around. */
    void rect(Material m, int axis, int facing, float at, float a0, float a1, float b0, float b1) {
        plane(axis, facing, at).rect(on(m, axis, facing), a0, a1, b0, b1);
    }

    /**
     * A surface made of a grid of cells, of which some are filled. The fill runs
     * across all filled cells; the frame follows the outline of the filled cells
     * (see {@link PlatedSurface#panel}).
     */
    void panel(Material m, int axis, int facing, float at, float[] aEdges, float[] bEdges, boolean[][] filled) {
        plane(axis, facing, at).panel(on(m, axis, facing), aEdges, bEdges, filled);
    }

    /**
     * A rectangle all in the material's outline colour (the frame texture's outermost column),
     * for rims too thin to hold a frame and a fill, such as the bucket's front ring.
     */
    void outline(Material m, int axis, int facing, float at, float a0, float a1, float b0, float b1) {
        plane(axis, facing, at).outline(on(m, axis, facing), a0, a1, b0, b1);
    }

    /** A strip along one edge of a surface, in the look of the material's frame there (PlatedSurface#edge). */
    void edge(Material m, int axis, int facing, float at, float a0, float a1, float b0, float b1,
              boolean acrossA, boolean edgeAtLow) {
        plane(axis, facing, at).edge(on(m, axis, facing), a0, a1, b0, b1, acrossA, edgeAtLow);
    }

    /** Only the frame of a rectangle, width w all round (PlatedSurface#ring). */
    void ring(Material m, int axis, int facing, float at, float a0, float a1, float b0, float b1, float w) {
        plane(axis, facing, at).ring(on(m, axis, facing), a0, a1, b0, b1, w);
    }

    // ------------------------------------------------------------------- boxes

    /** A box with its sides along the tool's directions, every side a framed surface. */
    void box(Material m, float x0, float y0, float z0, float x1, float y1, float z1) {
        box(m, x0, y0, z0, x1, y1, z1, 0);
    }

    /** A box that leaves out the given sides (FRONT, BACK, LEFT, RIGHT, BOTTOM, TOP added together). */
    void box(Material m, float x0, float y0, float z0, float x1, float y1, float z1, int leaveOut) {
        if ((leaveOut & FRONT) == 0) {
            rect(m, 2, -1, z0, x0, x1, y0, y1);
        }
        if ((leaveOut & BACK) == 0) {
            rect(m, 2, 1, z1, x0, x1, y0, y1);
        }
        if ((leaveOut & LEFT) == 0) {
            rect(m, 0, -1, x0, z0, z1, y0, y1);
        }
        if ((leaveOut & RIGHT) == 0) {
            rect(m, 0, 1, x1, z0, z1, y0, y1);
        }
        if ((leaveOut & BOTTOM) == 0) {
            rect(m, 1, -1, y0, x0, x1, z0, z1);
        }
        if ((leaveOut & TOP) == 0) {
            rect(m, 1, 1, y1, x0, x1, z0, z1);
        }
    }
}
