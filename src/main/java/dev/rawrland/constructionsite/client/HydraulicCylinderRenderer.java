package dev.rawrland.constructionsite.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.rawrland.constructionsite.CreateConstructionSite;
import dev.rawrland.constructionsite.content.cylinder.CylinderMountBlockEntity;
import dev.ryanhcode.sable.companion.ClientSubLevelAccess;
import dev.ryanhcode.sable.companion.SableCompanion;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Draws a hydraulic cylinder from its barrel end to its rod end (prototype).
 *
 * The two ends may sit on different contraptions, for example the excavator's body
 * and its boom. Each frame the rod end's centre is taken into the world with its
 * contraption's pose, then into this block's own frame with this contraption's pose
 * (Sable Companion; in the normal world both steps change nothing). The
 * cylinder is then drawn as boxes along that line: barrel from the barrel end,
 * rod from the rod end, overlapping in between.
 *
 * Barrel and rod are each one tube length long (set in the settings window). A cylinder
 * pulled longer than both together, or pushed shorter than one, is shown with a red
 * barrel: the tube would have to be longer or shorter for that movement.
 */
public class HydraulicCylinderRenderer implements BlockEntityRenderer<CylinderMountBlockEntity> {

    // Sizes in blocks (1/16 = one pixel).
    private static final float BARREL_HALF = 3.5F / 16F;
    private static final float COLLAR_HALF = 4.5F / 16F;
    private static final float ROD_HALF = 2.0F / 16F;
    private static final float EYE_HALF = 3.0F / 16F;
    private static final float COLLAR_LENGTH = 2.0F / 16F;
    /** Room left between a fully pushed-in part and the other pin. */
    private static final float CLEARANCE = 0.15F;
    /** How far the end collar sticks out past the barrel's end face (half a pixel). */
    private static final float COLLAR_OVERHANG = 0.5F / 16F;
    /** How far past either end of its reach the cylinder may be before the barrel shows red. */
    public static final double RED_SLACK = 0.2;

    public HydraulicCylinderRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(CylinderMountBlockEntity end, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        if (!end.isLinked() || !end.isBarrelEnd() || end.isRemoved() || end.getLevel() == null) {
            return;
        }
        CylinderMountBlockEntity rodEnd = end.partner();
        if (rodEnd == null) {
            return;
        }

        // Both pins in this block's own frame, measured from its lower corner.
        Vec3 origin = Vec3.atLowerCornerOf(end.getBlockPos());
        Vec3 a = new Vec3(0.5, 0.5, 0.5);
        Vec3 b = toOwnFrame(end, toWorld(rodEnd, partialTick), partialTick).subtract(origin);

        Vec3 line = b.subtract(a);
        double length = line.length();
        if (length < 1.0E-3) {
            return;
        }
        Vec3 dir = line.scale(1.0 / length);

        float barrel = end.barrelLength();
        float rod = end.rodLength();
        // Its reach: one tube length (fully in) to two (fully out). Only red beyond 0.2 blocks
        // past either end (owner, 30 October 2026): a loaded arm gives a little at the end stops.
        boolean overExtended = length > end.longestLength() + RED_SLACK;
        boolean overRetracted = length < end.shortestLength() - RED_SLACK;
        int[] barrelColour = overExtended || overRetracted ? new int[] {255, 110, 110} : new int[] {255, 255, 255};
        int[] plain = {255, 255, 255};

        double barrelDrawn = Math.max(0.2, Math.min(barrel, length - CLEARANCE));
        // Over-stretched: the rod still reaches into the barrel instead of leaving a gap
        // (the red barrel shows it is out of reach).
        double rodDrawn = Math.max(0.2, Math.min(Math.max(rod, length - barrelDrawn + 0.25), length - CLEARANCE));

        Prism prism = new Prism(bufferSource.getBuffer(RenderType.entityCutoutNoCull(InventoryMenu.BLOCK_ATLAS)),
            poseStack.last(), dir, packedLight);

        // Each part a plated bar in a base material (use-plated-textures): an outline and a light and
        // a dark bevel down both sides, the ends framed all round (owner, 6 November 2026: plain
        // colours looked "too perfect"). The brass collars in the cylinder's paint (owner,
        // 22 November 2026); barrel and eye dark steel.
        ToolPainter.Material steel = ToolPainter.framed(ToolPainter.DARK_STEEL);
        ToolPainter.Material brass = !end.isCopycat() ? ToolPainter.body(end.paint())
            : end.look().state() == null ? ToolPainter.copycatBody() : ToolPainter.copied(end.look().state());
        // The rod, 4 pixels across, is too thin for the plating's frame: it keeps its own strip, a
        // light and a dark edge from the polished iron palette, like the mount's pin.
        TextureAtlasSprite iron = sprite("cylinder_rod");
        TextureAtlasSprite ironEnd = sprite("cylinder_rod_end");

        // Barrel with a brass collar at each end.
        prism.plated(a, a.add(dir.scale(barrelDrawn)), BARREL_HALF, steel, barrelColour, true, true, false);
        prism.plated(a.add(dir.scale(0.12)), a.add(dir.scale(0.12 + COLLAR_LENGTH)), COLLAR_HALF, brass, plain,
            true, true, false);
        // The end collar reaches a hair past the barrel's end, so its end face covers the barrel's
        // instead of lying in the same spot and flickering through it (owner, 30 October 2026).
        prism.plated(a.add(dir.scale(barrelDrawn - COLLAR_LENGTH)), a.add(dir.scale(barrelDrawn + COLLAR_OVERHANG)),
            COLLAR_HALF, brass, plain, true, true, false);
        // Rod, coming out of the barrel, with an eye at the pin.
        prism.draw(b.subtract(dir.scale(rodDrawn)), b, ROD_HALF, iron, ironEnd, plain);
        prism.plated(b.subtract(dir.scale(0.2)), b.add(dir.scale(0.1)), EYE_HALF, steel, plain, true, true, false);
    }

    // ------------------------------------------------------------ frames (Sable)

    /** A block's centre in the world as the player sees it this frame. */
    private static Vec3 toWorld(CylinderMountBlockEntity end, float partialTick) {
        Vec3 centre = Vec3.atCenterOf(end.getBlockPos());
        ClientSubLevelAccess contraption = SableCompanion.INSTANCE.getContainingClient(end);
        return contraption == null ? centre : contraption.renderPose(partialTick).transformPosition(centre);
    }

    /** A world position in the frame this block is stored and drawn in. */
    private static Vec3 toOwnFrame(CylinderMountBlockEntity end, Vec3 world, float partialTick) {
        ClientSubLevelAccess contraption = SableCompanion.INSTANCE.getContainingClient(end);
        return contraption == null ? world : contraption.renderPose(partialTick).transformPositionInverse(world);
    }

    private static TextureAtlasSprite sprite(String name) {
        return Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS)
            .apply(ResourceLocation.fromNamespaceAndPath(CreateConstructionSite.MODID, "block/" + name));
    }

    // ---------------------------------------------------- telling the game what to draw

    /** The cylinder reaches far beyond its block: as far as the longest cylinder. */
    public AABB getRenderBoundingBox(CylinderMountBlockEntity end) {
        return new AABB(end.getBlockPos()).inflate(CylinderMountBlockEntity.MAX_LENGTH + 2.0);
    }

    /** Drawn even when the barrel's own block is out of view, or the cylinder would vanish. */
    @Override
    public boolean shouldRenderOffScreen(CylinderMountBlockEntity end) {
        return end.isBarrelEnd();
    }

    // ------------------------------------------------------------ a square bar

    /**
     * Draws square bars along one direction. Plated bars ({@link #plated}) are drawn from a base
     * material with {@link PlatedSurface}: each side the material's fill, repeated every block along
     * the bar and never stretched, with the plating's frame down both long edges; the end faces
     * framed all round. A bar of any width works, also wider than a block (the 2 x 2 telescopic boom):
     * the frame stays 2 pixels, the fill repeats.
     *
     * Bars too thin for the frame, or with a pattern (the rod, the triple boom's hazard head), are
     * drawn from a strip texture ({@link #draw}): across the bar each face shows the texture's first
     * columns pixel for pixel, as many as the bar is wide; along it the texture repeats every block.
     */
    static final class Prism {
        private final VertexConsumer buffer;
        private final PoseStack.Pose pose;
        private final int light;
        private final Vec3 dir;
        private final Vec3 side;
        private final Vec3 up;
        private final PlatedSurface surface;

        Prism(VertexConsumer buffer, PoseStack.Pose pose, Vec3 dir, int light) {
            this.buffer = buffer;
            this.surface = new PlatedSurface(buffer, pose, light);
            this.pose = pose;
            this.light = light;
            this.dir = dir;
            Vec3 reference = Math.abs(dir.y) < 0.99 ? new Vec3(0, 1, 0) : new Vec3(1, 0, 0);
            this.side = dir.cross(reference).normalize();
            this.up = side.cross(dir).normalize();
        }

        // ------------------------------------------------------- plated bars

        /**
         * A plated bar of a base material from one point to another, half wide each way (blocks).
         * Each side has the frame down both long edges, and across its start too if edgeAtFrom
         * (the boom's rearmost block). The end faces are framed all round; capFrom and capTo leave
         * one out where something else closes it.
         */
        void plated(Vec3 from, Vec3 to, float half, ToolPainter.Material m, int[] colour,
                    boolean capFrom, boolean capTo, boolean edgeAtFrom) {
            double length = to.subtract(from).length();
            if (length < 1.0E-4) {
                return;
            }
            float width = 32F * half;
            float along = (float) (16.0 * length);
            Vec3[] normals = {side, up, side.scale(-1), up.scale(-1)};
            Vec3[] across = {up, side.scale(-1), up.scale(-1), side};
            Vec3 back = dir.scale(-1.0 / 16.0);
            for (int i = 0; i < 4; i++) {
                // a across the face from its -across edge; b against the bar, so the texture's top
                // row (and the fill's grid) starts at the bar's start, as on the strips before.
                // A copied look lies on a bar as on a standing block, its top at the bar's start: a log
                // has its bark along the bar and its rings at the ends.
                ToolPainter.Material shown = ToolPainter.on(surface, m, i % 2 == 0 ? 0 : 2, i < 2 ? 1 : -1, colour);
                Vec3 origin = from.add(normals[i].scale(half)).subtract(across[i].scale(half));
                surface.on(origin, across[i].scale(1.0 / 16.0), back, normals[i])
                    .rect(shown, 0, width, -along, 0, true, true, false, edgeAtFrom);
            }
            if (capFrom) {
                plateCap(from, half, m, dir.scale(-1), colour);
            }
            if (capTo) {
                plateCap(to, half, m, dir, colour);
            }
        }

        /** A bar's end face: a square of the material, framed all round, light toward -up and -side. */
        void plateCap(Vec3 centre, float half, ToolPainter.Material m, Vec3 normal, int[] colour) {
            float width = 32F * half;
            Vec3 origin = centre.subtract(side.scale(half)).subtract(up.scale(half));
            ToolPainter.Material shown = ToolPainter.on(surface, m, 1, normal.dot(dir) > 0 ? -1 : 1, colour);
            surface.on(origin, side.scale(1.0 / 16.0), up.scale(-1.0 / 16.0), normal)
                .rect(shown, 0, width, -width, 0);
        }

        /**
         * An end face across the bar with a shaft socket in it, like a Create casing's: one framed
         * plate of the material over the whole face (light toward +up and -side), a 1-pixel rim in
         * the material's outline colour round a square opening, and the recess behind it. The
         * socket may sit off the face's middle (a 2 x 2 boom: in the shaft's corner); the plate has
         * no frame of its own round it. rim and opening are half widths in pixels; depth in blocks.
         */
        void socketFace(Vec3 centre, float half, Vec3 socketCentre, int outward, ToolPainter.Material m,
                        float rim, float opening, double depth, TextureAtlasSprite hole, int[] colour) {
            float w = 32F * half;
            float sa = 16F * (sideOf(socketCentre, centre) + half);
            float sb = 16F * (upOf(socketCentre, centre) - half);
            Vec3 origin = centre.subtract(side.scale(half)).add(up.scale(half));
            ToolPainter.Material shown = ToolPainter.on(surface, m, 1, -outward, colour);
            surface.on(origin, side.scale(1.0 / 16.0), up.scale(1.0 / 16.0), along(outward));
            // The plate round the rim: four pieces, framed only along the face's own edges.
            surface.rect(shown, 0, w, sb + rim, 0, true, true, false, true);
            surface.rect(shown, 0, w, -w, sb - rim, true, true, true, false);
            surface.rect(shown, 0, sa - rim, sb - rim, sb + rim, true, false, false, false);
            surface.rect(shown, sa + rim, w, sb - rim, sb + rim, false, true, false, false);
            // The rim round the opening.
            surface.outline(shown, sa - rim, sa + rim, sb + opening, sb + rim);
            surface.outline(shown, sa - rim, sa + rim, sb - rim, sb - opening);
            surface.outline(shown, sa - rim, sa - opening, sb - opening, sb + opening);
            surface.outline(shown, sa + opening, sa + rim, sb - opening, sb + opening);
            recess(socketCentre, opening / 16F, depth, outward, hole, colour);
        }

        // ------------------------------------------------------ strip bars

        void draw(Vec3 from, Vec3 to, float half, TextureAtlasSprite sprite, TextureAtlasSprite end, int[] colour) {
            draw(from, to, half, sprite, end, colour, true, true);
        }

        /** As above, leaving out the end face at the start or the end where something else closes it. */
        void draw(Vec3 from, Vec3 to, float half, TextureAtlasSprite sprite, TextureAtlasSprite end, int[] colour,
                  boolean capFrom, boolean capTo) {
            double length = to.subtract(from).length();
            if (length < 1.0E-4) {
                return;
            }
            // Side faces, one piece per block of length.
            Vec3[] normals = {side, up, side.scale(-1), up.scale(-1)};
            Vec3[] across = {up, side.scale(-1), up.scale(-1), side};
            float uSpan = sprite.getU1() - sprite.getU0();
            float vSpan = sprite.getV1() - sprite.getV0();
            float u0 = sprite.getU0();
            float u1 = sprite.getU0() + uSpan * (2F * half) * blocksAcross(sprite);
            // Pieces as long as the texture is tall.
            double piece = sprite.contents().height() / 16.0;
            for (double start = 0; start < length; start += piece) {
                double stop = Math.min(length, start + piece);
                Vec3 p0 = from.add(dir.scale(start));
                Vec3 p1 = from.add(dir.scale(stop));
                float v0 = sprite.getV0();
                float v1 = sprite.getV0() + vSpan * (float) ((stop - start) / piece);
                for (int i = 0; i < 4; i++) {
                    Vec3 out = normals[i].scale(half);
                    Vec3 w = across[i].scale(half);
                    quad(p0.add(out).subtract(w), p0.add(out).add(w), p1.add(out).add(w), p1.add(out).subtract(w),
                        u0, u1, v0, v1, normals[i], colour);
                }
            }
            // End caps: the framed square in the end texture's corner, pixel for pixel.
            float e0 = end.getU0();
            float e1 = end.getU0() + (end.getU1() - end.getU0()) * (2F * half) * blocksAcross(end);
            float c0 = end.getV0();
            float c1 = end.getV0() + (end.getV1() - end.getV0()) * (2F * half) * blocksAcrossV(end);
            if (capFrom) {
                cap(from, half, e0, e1, c0, c1, dir.scale(-1), colour);
            }
            if (capTo) {
                cap(to, half, e0, e1, c0, c1, dir, colour);
            }
        }

        /** The recess behind a square opening: its floor and its four walls. */
        void recess(Vec3 centre, float inner, double depth, int outward, TextureAtlasSprite hole, int[] colour) {
            Vec3 normal = dir.scale(outward);
            Vec3 floor = centre.subtract(normal.scale(depth));
            flat(floor, -inner, -inner, inner, inner, normal, hole, colour);
            float v0 = hole.getV0();
            float v1 = hole.getV0() + (hole.getV1() - hole.getV0()) * (float) depth;
            float u0 = hole.getU0() + (hole.getU1() - hole.getU0()) * (0.5F - inner);
            float u1 = hole.getU0() + (hole.getU1() - hole.getU0()) * (0.5F + inner);
            Vec3 s = side.scale(inner);
            Vec3 u = up.scale(inner);
            Vec3 back = normal.scale(-depth);
            quad(centre.add(u).subtract(s), centre.add(u).add(s), centre.add(u).add(s).add(back),
                centre.add(u).subtract(s).add(back), u0, u1, v0, v1, up.scale(-1), colour);
            quad(centre.subtract(u).subtract(s), centre.subtract(u).add(s), centre.subtract(u).add(s).add(back),
                centre.subtract(u).subtract(s).add(back), u0, u1, v0, v1, up, colour);
            quad(centre.add(s).subtract(u), centre.add(s).add(u), centre.add(s).add(u).add(back),
                centre.add(s).subtract(u).add(back), u0, u1, v0, v1, side.scale(-1), colour);
            quad(centre.subtract(s).subtract(u), centre.subtract(s).add(u), centre.subtract(s).add(u).add(back),
                centre.subtract(s).subtract(u).add(back), u0, u1, v0, v1, side, colour);
        }

        /**
         * A flat rectangle across the bar, given in side and up coordinates (blocks) from centre.
         * The texture's middle is at centre, pixel for pixel.
         */
        void flat(Vec3 centre, float a0, float b0, float a1, float b1, Vec3 normal,
                  TextureAtlasSprite sprite, int[] colour) {
            float uSpan = (sprite.getU1() - sprite.getU0()) * blocksAcross(sprite);
            float vSpan = (sprite.getV1() - sprite.getV0()) * blocksAcrossV(sprite);
            float uMid = (sprite.getU0() + sprite.getU1()) / 2F;
            float vMid = (sprite.getV0() + sprite.getV1()) / 2F;
            float u0 = uMid + uSpan * a0;
            float u1 = uMid + uSpan * a1;
            float v0 = vMid - vSpan * b1;
            float v1 = vMid - vSpan * b0;
            quad(centre.add(side.scale(a0)).add(up.scale(b1)), centre.add(side.scale(a1)).add(up.scale(b1)),
                centre.add(side.scale(a1)).add(up.scale(b0)), centre.add(side.scale(a0)).add(up.scale(b0)),
                u0, u1, v0, v1, normal, colour);
        }

        /**
         * A small box off the bar's middle: across from a0 to a1 (side) and b0 to b1 (up), along
         * from t0 to t1, all in blocks from origin. The texture's corner, pixel for pixel.
         */
        void block(Vec3 origin, float a0, float b0, float a1, float b1, double t0, double t1,
                   TextureAtlasSprite sprite, int[] colour) {
            Vec3[] p = new Vec3[8];
            for (int i = 0; i < 8; i++) {
                p[i] = origin.add(side.scale((i & 1) == 0 ? a0 : a1)).add(up.scale((i & 2) == 0 ? b0 : b1))
                    .add(dir.scale((i & 4) == 0 ? t0 : t1));
            }
            float us = (sprite.getU1() - sprite.getU0()) * blocksAcross(sprite);
            float vs = (sprite.getV1() - sprite.getV0()) * blocksAcrossV(sprite);
            float u0 = sprite.getU0();
            float v0 = sprite.getV0();
            float wa = (a1 - a0) * us;
            float wb = (b1 - b0) * us;
            float wt = (float) (t1 - t0) * vs;
            float hb = (b1 - b0) * vs;
            // Up and down, the two sides, the two ends.
            quad(p[2], p[3], p[7], p[6], u0, u0 + wa, v0, v0 + wt, up, colour);
            quad(p[4], p[5], p[1], p[0], u0, u0 + wa, v0, v0 + wt, up.scale(-1), colour);
            quad(p[1], p[3], p[7], p[5], u0, u0 + wb, v0, v0 + wt, side, colour);
            quad(p[4], p[6], p[2], p[0], u0, u0 + wb, v0, v0 + wt, side.scale(-1), colour);
            quad(p[4], p[5], p[7], p[6], u0, u0 + wa, v0, v0 + hb, dir, colour);
            quad(p[2], p[3], p[1], p[0], u0, u0 + wa, v0, v0 + hb, dir.scale(-1), colour);
        }

        /** Along the bar (outward = +1) or against it (-1). */
        Vec3 along(int outward) {
            return dir.scale(outward);
        }

        /** Where a point lies across the bar from centre, in side and up coordinates (blocks). */
        float sideOf(Vec3 point, Vec3 centre) {
            return (float) point.subtract(centre).dot(side);
        }

        float upOf(Vec3 point, Vec3 centre) {
            return (float) point.subtract(centre).dot(up);
        }

        /** 16 pixels over the texture's width: the part of it one block takes up, across. */
        private static float blocksAcross(TextureAtlasSprite sprite) {
            return 16F / sprite.contents().width();
        }

        private static float blocksAcrossV(TextureAtlasSprite sprite) {
            return 16F / sprite.contents().height();
        }

        private void cap(Vec3 centre, float half, float u0, float u1, float v0, float v1, Vec3 normal, int[] colour) {
            Vec3 s = side.scale(half);
            Vec3 u = up.scale(half);
            quad(centre.subtract(s).subtract(u), centre.add(s).subtract(u), centre.add(s).add(u), centre.subtract(s).add(u),
                u0, u1, v0, v1, normal, colour);
        }

        private void quad(Vec3 a, Vec3 b, Vec3 c, Vec3 d, float u0, float u1, float v0, float v1,
                          Vec3 normal, int[] colour) {
            vertex(a, u0, v0, normal, colour);
            vertex(b, u1, v0, normal, colour);
            vertex(c, u1, v1, normal, colour);
            vertex(d, u0, v1, normal, colour);
        }

        private void vertex(Vec3 p, float u, float v, Vec3 normal, int[] colour) {
            buffer.addVertex(pose, (float) p.x, (float) p.y, (float) p.z)
                .setColor(colour[0], colour[1], colour[2], 255)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(light)
                .setNormal(pose, (float) normal.x, (float) normal.y, (float) normal.z);
        }
    }
}
