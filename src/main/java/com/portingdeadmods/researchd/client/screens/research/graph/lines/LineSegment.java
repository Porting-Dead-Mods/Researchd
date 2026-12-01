package com.portingdeadmods.researchd.client.screens.research.graph.lines;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.portingdeadmods.researchd.Researchd;
import java.awt.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.renderer.RenderType;
import org.joml.Matrix4f;

/**
 * Represents a line segment between two points
 */
public class LineSegment implements Renderable {
    private final Point start;
    private final Point end;

    public LineSegment(Point start, Point end) {
        if ((start.x != end.x) && (start.y != end.y)) {
            Researchd.LOGGER.error(
                    "LineSegment must be either vertical or horizontal. Provided: (%d, %d) - (%d, %d)"
                            .formatted(start.x, start.y, end.x, end.y),
                    new IllegalArgumentException(
                            "LineSegment must be either vertical or horizontal. Provided: (%d, %d) - (%d, %d)"
                                    .formatted(start.x, start.y, end.x, end.y)));

            this.start = start;
            this.end = new Point(start.x, end.y);
        } else {
            this.start = start;
            this.end = end;
        }
    }

    /**
     * @return The starting point of the line
     */
    public Point a() {
        return this.start;
    }

    /**
     * @return The ending point of the line
     */
    public Point b() {
        return this.end;
    }

    public boolean isVertical() {
        return start.x == end.x;
    }

    public boolean isHorizontal() {
        return start.y == end.y;
    }

    public void render(GuiGraphics guiGraphics, int color) {
        if (isVertical()) {
            vLine(guiGraphics, start.x, Math.min(start.y, end.y), Math.max(start.y, end.y), color);
        } else if (isHorizontal()) {
            hLine(guiGraphics, Math.min(start.x, end.x), Math.max(start.x, end.x), start.y, color);
        }
    }

    /**
     * Like {@link GuiGraphics#hLine(int, int, int, int)}, but never thinner than one real pixel on screen.
     */
    public static void hLine(GuiGraphics guiGraphics, int minX, int maxX, int y, int color) {
        float half = lineThickness(guiGraphics) / 2;
        fill(guiGraphics, minX + 0.5f - half, y + 0.5f - half, maxX + 0.5f + half, y + 0.5f + half, color);
    }

    /**
     * Like {@link GuiGraphics#vLine(int, int, int, int)}, but never thinner than one real pixel on screen.
     */
    public static void vLine(GuiGraphics guiGraphics, int x, int minY, int maxY, int color) {
        float half = lineThickness(guiGraphics) / 2;
        // Vanilla's vLine excludes both end pixels (fills minY + 1 to maxY), unlike hLine. Lines and heads are laid
        // out around that, so the ends only grow by the extra thickness beyond 1
        float extra = half - 0.5f;
        fill(guiGraphics, x + 0.5f - half, minY + 1 - extra, x + 0.5f + half, maxY + extra, color);
    }

    /**
     * When the graph is zoomed out, a 1 unit line covers less than a framebuffer pixel and the rasterizer can drop
     * it entirely. Lines are widened to cover at least one framebuffer pixel, which is always rasterized.
     *
     * @return the thickness of a line in the current pose's units
     */
    private static float lineThickness(GuiGraphics guiGraphics) {
        float poseScale = guiGraphics.pose().last().pose().m00();
        double pixelsPerUnit = poseScale * Minecraft.getInstance().getWindow().getGuiScale();
        return pixelsPerUnit <= 0 ? 1 : (float) Math.max(1, 1 / pixelsPerUnit);
    }

    private static void fill(GuiGraphics guiGraphics, float minX, float minY, float maxX, float maxY, int color) {
        Matrix4f matrix = guiGraphics.pose().last().pose();
        VertexConsumer consumer = guiGraphics.bufferSource().getBuffer(RenderType.gui());
        consumer.addVertex(matrix, minX, minY, 0).setColor(color);
        consumer.addVertex(matrix, minX, maxY, 0).setColor(color);
        consumer.addVertex(matrix, maxX, maxY, 0).setColor(color);
        consumer.addVertex(matrix, maxX, minY, 0).setColor(color);
        // Same as GuiGraphics#fill, keeps the draw order with the immediately rendered nodes
        guiGraphics.flush();
    }

    @Override
    public void render(GuiGraphics guiGraphics, int i, int i1, float v) {
        render(guiGraphics, -1);
    }
}
