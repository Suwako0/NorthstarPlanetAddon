package com.suwako.northstarplanetaddon.industry.client.screen;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.suwako.northstarplanetaddon.industry.network.SelectOrbitalPayloadPacket;
import com.suwako.northstarplanetaddon.industry.orbital.OrbitalPayloads;
import com.suwako.northstarplanetaddon.industry.orbital.OrbitalStockSavedData;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 轨道定位信标 · 科技风径向轮盘选取界面（潜行右键打开）。
 *
 * <ul>
 *   <li>鼠标指向对应扇区即实时高亮预览（3D 弹头图标 + 名称 + 实时轨道库存 + 冷却时长）；</li>
 *   <li>左键 / 回车 / 空格 / 数字键 1~8 确认切换；滚轮可顺序微调；右键 / ESC 取消。</li>
 * </ul>
 */
public class OrbitalDesignatorWheelScreen extends Screen {

    private static final float OUTER_RADIUS = 114.0F;
    private static final float INNER_RADIUS = 50.0F;
    private static final float ICON_RADIUS = 82.0F;
    private static final float DEADZONE_RADIUS = 24.0F;

    private final InteractionHand hand;
    private final List<ResourceLocation> payloadIds;
    private final List<ItemStack> payloadStacks;
    private final Map<ResourceLocation, Integer> stockByPayload;
    private final int maxCapacity;
    private final int initialIndex;

    private int hoveredIndex;
    private int openTicks;

    public OrbitalDesignatorWheelScreen(InteractionHand hand,
                                        ResourceLocation currentPayload,
                                        Map<ResourceLocation, Integer> stockByPayload,
                                        int maxCapacity) {
        super(Component.translatable("screen.northstar_planet_addon.orbital_wheel.title"));
        this.hand = hand;
        this.payloadIds = new ArrayList<>(OrbitalPayloads.ids());
        this.payloadStacks = new ArrayList<>(this.payloadIds.size());
        for (ResourceLocation id : this.payloadIds) {
            Item item = BuiltInRegistries.ITEM.get(id);
            this.payloadStacks.add(item == Items.AIR ? ItemStack.EMPTY : new ItemStack(item));
        }
        this.stockByPayload = stockByPayload;
        this.maxCapacity = Math.max(1, maxCapacity);
        int idx = this.payloadIds.indexOf(currentPayload);
        this.initialIndex = idx >= 0 ? idx : 0;
        this.hoveredIndex = this.initialIndex;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void tick() {
        super.tick();
        this.openTicks++;
    }

    @Override
    public void renderBackground(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        // 轻度暗角遮罩，保留背后 3D 世界视野
        guiGraphics.fill(0, 0, this.width, this.height, 0x58060B14);
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(guiGraphics, mouseX, mouseY, partialTick);
        if (this.payloadIds.isEmpty()) {
            return;
        }

        float cx = this.width * 0.5F;
        float cy = this.height * 0.5F;
        int count = this.payloadIds.size();

        // 根据鼠标极角实时更新悬浮扇区
        double dx = mouseX - cx;
        double dy = mouseY - cy;
        double dist = Math.hypot(dx, dy);
        if (dist >= DEADZONE_RADIUS) {
            // 0° 在正上方 (-Y)，顺时针递增
            double angle = Math.atan2(dy, dx) + Math.PI * 0.5D;
            if (angle < 0.0D) {
                angle += Math.PI * 2.0D;
            }
            double step = (Math.PI * 2.0D) / count;
            int idx = (int) Math.floor(((angle + step * 0.5D) % (Math.PI * 2.0D)) / step);
            this.hoveredIndex = Mth.clamp(idx, 0, count - 1);
        }

        float openEase = Mth.clamp((this.openTicks + partialTick) / 5.0F, 0.0F, 1.0F);
        float scale = 0.86F + 0.14F * (1.0F - (1.0F - openEase) * (1.0F - openEase));
        float outerR = OUTER_RADIUS * scale;
        float innerR = INNER_RADIUS * scale;
        float iconR = ICON_RADIUS * scale;

        // 1. 绘制径向扇区底板、外环发光边与中枢圆盘
        renderWheelGeometry(guiGraphics, cx, cy, innerR, outerR, count);

        // 2. 绘制每个扇区的 3D 弹头图标与库存角标
        float stepRad = (float) (Math.PI * 2.0D / count);
        for (int i = 0; i < count; i++) {
            float midAngle = -Mth.HALF_PI + i * stepRad;
            boolean hovered = (i == this.hoveredIndex);
            boolean armed = (i == this.initialIndex);
            float r = hovered ? iconR + 4.0F : iconR;
            int ix = Math.round(cx + Mth.cos(midAngle) * r);
            int iy = Math.round(cy + Mth.sin(midAngle) * r);

            ResourceLocation id = this.payloadIds.get(i);
            int stock = this.stockByPayload.getOrDefault(id, 0);
            ItemStack stack = this.payloadStacks.get(i);

            guiGraphics.pose().pushPose();
            float itemScale = hovered ? 1.32F : 1.05F;
            guiGraphics.pose().translate(ix, iy - 4, 100);
            guiGraphics.pose().scale(itemScale, itemScale, 1.0F);
            guiGraphics.renderItem(stack, -8, -8);
            guiGraphics.pose().popPose();

            // 库存数字徽标
            String qtyStr = "×" + stock;
            int qtyColor = stock > 0 ? (hovered ? 0xFFF4FFE8 : 0xFF7CEEC8) : (hovered ? 0xFFFF8888 : 0xFF8C6872);
            guiGraphics.drawCenteredString(this.font, qtyStr, ix, iy + 10, qtyColor);

            // 快捷键编号（左上小字）
            if (i < 8) {
                int keyColor = hovered ? 0xFF8CE8FF : 0xAA7892B0;
                guiGraphics.drawCenteredString(this.font, String.valueOf(i + 1), ix - 14, iy - 16, keyColor);
            }
            // 当前已装定弹种角标
            if (armed) {
                guiGraphics.drawCenteredString(this.font, "◆", ix + 14, iy - 16, 0xFF5CE6E0);
            }
        }

        // 3. 中央战术核心信息面板（名称 / 库存 / 冷却）
        ResourceLocation activeId = this.payloadIds.get(this.hoveredIndex);
        ItemStack activeStack = this.payloadStacks.get(this.hoveredIndex);
        int activeStock = this.stockByPayload.getOrDefault(activeId, 0);
        int accent = accentColorFor(activeId);

        guiGraphics.pose().pushPose();
        guiGraphics.pose().translate(cx, cy - 11, 150);
        guiGraphics.pose().scale(1.65F, 1.65F, 1.0F);
        guiGraphics.renderItem(activeStack, -8, -8);
        guiGraphics.pose().popPose();

        Component nameComp = OrbitalPayloads.payloadName(activeId);
        guiGraphics.drawCenteredString(this.font, nameComp, Math.round(cx), Math.round(cy + 8), accent);

        Component stockLine = Component.translatable(
                "screen.northstar_planet_addon.orbital_wheel.stock", activeStock, this.maxCapacity);
        int stockColor = activeStock > 0 ? 0xFF7CEEC8 : 0xFFFF7A7A;
        guiGraphics.drawCenteredString(this.font, stockLine, Math.round(cx), Math.round(cy + 20), stockColor);

        float cdSec = OrbitalPayloads.cooldownFor(activeId) / 20.0F;
        Component cdLine = Component.translatable(
                "screen.northstar_planet_addon.orbital_wheel.cooldown", String.format("%.1f", cdSec));
        guiGraphics.drawCenteredString(this.font, cdLine, Math.round(cx), Math.round(cy + 31), 0xFFB0C4DE);

        // 4. 顶部标题与底部操作提示
        guiGraphics.drawCenteredString(this.font, this.title,
                Math.round(cx), Math.round(cy - outerR - 22), 0xFF8CE8FF);
        Component hint = Component.translatable("screen.northstar_planet_addon.orbital_wheel.hint");
        guiGraphics.drawCenteredString(this.font, hint,
                Math.round(cx), Math.round(cy + outerR + 12), 0xCC9CB2CC);
    }

    private void renderWheelGeometry(GuiGraphics guiGraphics, float cx, float cy,
                                     float innerR, float outerR, int count) {
        Matrix4f matrix = guiGraphics.pose().last().pose();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        float step = (float) (Math.PI * 2.0D / count);
        float gap = 0.025F;

        for (int i = 0; i < count; i++) {
            float aStart = -Mth.HALF_PI + (i - 0.5F) * step + gap;
            float aEnd = -Mth.HALF_PI + (i + 0.5F) * step - gap;
            boolean hovered = (i == this.hoveredIndex);
            boolean armed = (i == this.initialIndex);
            ResourceLocation id = this.payloadIds.get(i);
            boolean hasStock = this.stockByPayload.getOrDefault(id, 0) > 0;
            int accent = accentColorFor(id);

            int fillRgb;
            int fillAlpha;
            if (hovered) {
                fillRgb = blendColor(0x162438, accent, 0.36F);
                fillAlpha = 215;
            } else if (armed) {
                fillRgb = blendColor(0x111D2E, accent, 0.18F);
                fillAlpha = 188;
            } else {
                fillRgb = hasStock ? 0x101826 : 0x16121A;
                fillAlpha = 172;
            }

            float sectorOuter = hovered ? outerR + 6.0F : outerR;
            drawArcRing(buf, matrix, cx, cy, innerR + 2.0F, sectorOuter, aStart, aEnd, 10, fillRgb, fillAlpha);

            // 外缘发光科技描边
            int rimRgb = hovered ? accent : (armed ? blendColor(0x3D6A8A, accent, 0.55F) : 0x2F4666);
            int rimAlpha = hovered ? 245 : (armed ? 195 : 130);
            drawArcRing(buf, matrix, cx, cy, sectorOuter - (hovered ? 3.5F : 2.0F), sectorOuter,
                    aStart, aEnd, 10, rimRgb, rimAlpha);

            // 内缘高光弧
            if (hovered) {
                drawArcRing(buf, matrix, cx, cy, innerR + 2.0F, innerR + 4.5F,
                        aStart, aEnd, 10, accent, 220);
            }
        }

        // 中枢暗玻璃圆盘 + 青色外圈描边
        int activeAccent = accentColorFor(this.payloadIds.get(this.hoveredIndex));
        drawArcRing(buf, matrix, cx, cy, 0.0F, innerR, 0.0F, Mth.TWO_PI, 36, 0x0B1320, 225);
        drawArcRing(buf, matrix, cx, cy, innerR - 2.2F, innerR, 0.0F, Mth.TWO_PI, 36, activeAccent, 235);
        // 外围细科技装饰环
        drawArcRing(buf, matrix, cx, cy, outerR + 8.5F, outerR + 10.0F, 0.0F, Mth.TWO_PI, 48, 0x5CE6E0, 90);

        MeshData mesh = buf.build();
        if (mesh != null) {
            BufferUploader.drawWithShader(mesh);
        }
        RenderSystem.disableBlend();
    }

    private static void drawArcRing(BufferBuilder buf, Matrix4f m, float cx, float cy,
                                    float rIn, float rOut, float aStart, float aEnd,
                                    int segments, int rgb, int alpha) {
        int r = (rgb >> 16) & 0xFF;
        int g = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;
        for (int s = 0; s < segments; s++) {
            float a0 = Mth.lerp(s / (float) segments, aStart, aEnd);
            float a1 = Mth.lerp((s + 1) / (float) segments, aStart, aEnd);
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            buf.addVertex(m, cx + c0 * rIn, cy + s0 * rIn, 0).setColor(r, g, b, alpha);
            buf.addVertex(m, cx + c0 * rOut, cy + s0 * rOut, 0).setColor(r, g, b, alpha);
            buf.addVertex(m, cx + c1 * rOut, cy + s1 * rOut, 0).setColor(r, g, b, alpha);
            buf.addVertex(m, cx + c1 * rIn, cy + s1 * rIn, 0).setColor(r, g, b, alpha);
        }
    }

    private static int accentColorFor(ResourceLocation id) {
        if (OrbitalStockSavedData.PAYLOAD_PIERCE_ROD.equals(id)) {
            return 0xC6B2FF; // 宇宙合金星辉紫
        }
        if (OrbitalStockSavedData.PAYLOAD_FLARE_POD.equals(id)) {
            return 0xFFE59E; // 照明弹暖金
        }
        if (OrbitalStockSavedData.PAYLOAD_CLUSTER_MISSILE.equals(id)) {
            return 0xFF7A2E; // 集束温压橙焰
        }
        if (OrbitalStockSavedData.PAYLOAD_SHELTER_POD.equals(id)) {
            return 0x5CE6E0; // 庇护穹顶青光
        }
        if (OrbitalStockSavedData.PAYLOAD_SUPPLY_POD.equals(id)) {
            return 0x52E06A; // 补给舱翡翠绿
        }
        if (OrbitalStockSavedData.PAYLOAD_WEATHER_ROD.equals(id)) {
            return 0x8FE8FF; // 气象弹冰晶蓝
        }
        if (OrbitalStockSavedData.PAYLOAD_SCANNER_POD.equals(id)) {
            return 0xFFC845; // 声呐勘探琥珀金
        }
        if (OrbitalStockSavedData.PAYLOAD_SENTRY_GUN.equals(id)) {
            return 0x70D6FF; // 哨戒机枪战术青
        }
        return 0x5CE6E0;
    }

    private static int blendColor(int c0, int c1, float t) {
        int r0 = (c0 >> 16) & 0xFF, g0 = (c0 >> 8) & 0xFF, b0 = c0 & 0xFF;
        int r1 = (c1 >> 16) & 0xFF, g1 = (c1 >> 8) & 0xFF, b1 = c1 & 0xFF;
        int r = Math.round(Mth.lerp(t, r0, r1));
        int g = Math.round(Mth.lerp(t, g0, g1));
        int b = Math.round(Mth.lerp(t, b0, b1));
        return (r << 16) | (g << 8) | b;
    }

    // ------------------------------------------------------------------ 交互控制

    private void confirmAndClose() {
        if (this.hoveredIndex >= 0 && this.hoveredIndex < this.payloadIds.size()) {
            ResourceLocation chosen = this.payloadIds.get(this.hoveredIndex);
            PacketDistributor.sendToServer(new SelectOrbitalPayloadPacket(this.hand, chosen));
            if (this.minecraft != null) {
                this.minecraft.getSoundManager().play(
                        SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.35F, 0.6F));
            }
        }
        this.onClose();
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            this.confirmAndClose();
            return true;
        }
        if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
            this.onClose();
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (!this.payloadIds.isEmpty() && scrollY != 0.0D) {
            int dir = scrollY > 0.0D ? -1 : 1;
            int n = this.payloadIds.size();
            this.hoveredIndex = (this.hoveredIndex + dir + n) % n;
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            this.onClose();
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER || keyCode == GLFW.GLFW_KEY_SPACE) {
            this.confirmAndClose();
            return true;
        }
        if (keyCode >= GLFW.GLFW_KEY_1 && keyCode <= GLFW.GLFW_KEY_9) {
            int idx = keyCode - GLFW.GLFW_KEY_1;
            if (idx < this.payloadIds.size()) {
                this.hoveredIndex = idx;
                this.confirmAndClose();
                return true;
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }
}
