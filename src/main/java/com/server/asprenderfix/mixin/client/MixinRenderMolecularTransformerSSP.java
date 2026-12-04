package com.server.asprenderfix.mixin.client;

import com.denfop.ssp.molecular.PrettyMolecularTransformerTESR;
import com.denfop.ssp.molecular.TileEntityMolecularAssembler;
import net.minecraft.client.renderer.ActiveRenderInfo;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.opengl.GL11;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * SSP 分子重组仪动效修复。
 *
 * 1. SSP 的 drawActiveCore 为编译期常量 false，原 render() 中整段能量核心绘制被常量折叠
 *    删除 —— 在 render() 收尾按原绘制序列补画（矩阵压栈 + 关光照 + renderCore + 开光照 + 弹栈）。
 * 2. @Overwrite 修复 renderCore（与 ASP 版同一份坏代码）：原实现等离子体四边形
 *    未写顶点色（GL11.glColor4f 不进入 BLOCK 顶点格式颜色属性）、两个四边形均未写
 *    lightmap，加色混合下完全不可见。修复 = 每顶点补 .color 与 .lightmap(240,240)。
 */
@Mixin(value = PrettyMolecularTransformerTESR.class, remap = false)
public abstract class MixinRenderMolecularTransformerSSP extends TileEntitySpecialRenderer<TileEntityMolecularAssembler> {

    @Unique
    private static final ResourceLocation aspfix$PLAZMA = new ResourceLocation("super_solar_panels", "textures/models/plazma.png");

    @Unique
    private static final ResourceLocation aspfix$PARTICLES = new ResourceLocation("super_solar_panels", "textures/models/particles.png");

    @Unique
    private static int aspfix$ticker = 0;

    @Inject(method = "render", at = @At("RETURN"))
    private void aspfix$onRenderReturn(TileEntityMolecularAssembler tile, double x, double y, double z,
                                       float partialTicks, int destroyStage, float alpha, CallbackInfo ci) {
        if (tile != null && tile.getActive()) {
            GL11.glPushMatrix();
            // ASP 原版在 renderCore 外套有 pushAttrib/popAttrib 状态保护，SSP 的常量折叠
            // 把它连同能量核心一起删了 —— 缺失保护会导致 renderCore 内改的混合/深度状态
            // 泄漏到选中方块线框等后续渲染（线条加深、斜线）。此处按 ASP 原版补齐。
            GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
            GlStateManager.disableLighting();
            ((PrettyMolecularTransformerTESR) (Object) this).renderCore(tile, x, y, z);
            GlStateManager.enableLighting();
            GL11.glPopAttrib();
            GL11.glPopMatrix();
        }
    }

    /**
     * 修复版能量核心绘制（替换原 renderCore，动画观感与原设计一致）
     */
    @Overwrite
    public void renderCore(TileEntity te, double x, double y, double z) {
        aspfix$ticker++;
        if (aspfix$ticker > 160) {
            aspfix$ticker = 0;
        }
        int plazmaSize = PrettyMolecularTransformerTESR.getTextureSize(aspfix$PLAZMA.getResourcePath(), 64);
        int particleSize = PrettyMolecularTransformerTESR.getTextureSize(aspfix$PARTICLES.getResourcePath(), 32);

        float rotationX = ActiveRenderInfo.getRotationX();
        float rotationXZ = ActiveRenderInfo.getRotationXZ();
        float rotationZ = ActiveRenderInfo.getRotationZ();
        float rotationYZ = ActiveRenderInfo.getRotationYZ();
        float rotationXY = ActiveRenderInfo.getRotationXY();

        float posX = (float) x + 0.5F;
        float posY = (float) y + 0.5F;
        float posZ = (float) z + 0.5F;

        Tessellator tessellator = Tessellator.getInstance();
        BufferBuilder buffer = tessellator.getBuffer();

        // ---- 等离子体四边形：原色 Color(12648447) = (192, 255, 255) ----
        GL11.glPushMatrix();
        GL11.glDepthMask(false);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
        this.bindTexture(aspfix$PLAZMA);

        int phase = aspfix$ticker % 16;
        float quadPlazmaSize = plazmaSize * 4;
        float plasmaEdge = plazmaSize - 0.01F;
        float xBottom = (phase % 4 * plazmaSize) / quadPlazmaSize;
        float xTop = (phase % 4 * plazmaSize + plasmaEdge) / quadPlazmaSize;
        float yBottom = (phase / 4 * plazmaSize) / quadPlazmaSize;
        float yTop = (phase / 4 * plazmaSize + plasmaEdge) / quadPlazmaSize;

        float scaleCore = 0.35F;
        buffer.begin(7, DefaultVertexFormats.BLOCK);
        aspfix$vertex(buffer, posX - rotationX * scaleCore - rotationYZ * scaleCore, posY - rotationXZ * scaleCore,
                posZ - rotationZ * scaleCore - rotationXY * scaleCore, xTop, yTop, 192, 255, 255);
        aspfix$vertex(buffer, posX - rotationX * scaleCore + rotationYZ * scaleCore, posY + rotationXZ * scaleCore,
                posZ - rotationZ * scaleCore + rotationXY * scaleCore, xTop, yBottom, 192, 255, 255);
        aspfix$vertex(buffer, posX + rotationX * scaleCore + rotationYZ * scaleCore, posY + rotationXZ * scaleCore,
                posZ + rotationZ * scaleCore + rotationXY * scaleCore, xBottom, yBottom, 192, 255, 255);
        aspfix$vertex(buffer, posX + rotationX * scaleCore - rotationYZ * scaleCore, posY - rotationXZ * scaleCore,
                posZ + rotationZ * scaleCore - rotationXY * scaleCore, xBottom, yTop, 192, 255, 255);
        tessellator.draw();
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glDepthMask(true);
        GL11.glPopMatrix();

        // ---- 粒子四边形：白色，尺寸带呼吸动画 ----
        GL11.glPushMatrix();
        GL11.glDepthMask(false);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
        this.bindTexture(aspfix$PARTICLES);

        phase += 24;
        float octParticleSize = particleSize * 8;
        plasmaEdge = particleSize - 0.01F;
        xBottom = (phase % 8 * particleSize) / octParticleSize;
        xTop = (phase % 8 * particleSize + plasmaEdge) / octParticleSize;
        yBottom = (phase / 8 * particleSize) / octParticleSize;
        yTop = (phase / 8 * particleSize + plasmaEdge) / octParticleSize;

        scaleCore = 0.4F + MathHelper.sin(aspfix$ticker / 10.0F) * 0.1F;

        buffer.begin(7, DefaultVertexFormats.BLOCK);
        GlStateManager.disableLighting();
        aspfix$vertex(buffer, posX - rotationX * scaleCore - rotationYZ * scaleCore, posY - rotationXZ * scaleCore,
                posZ - rotationZ * scaleCore - rotationXY * scaleCore, xTop, yTop, 255, 255, 255);
        aspfix$vertex(buffer, posX - rotationX * scaleCore + rotationYZ * scaleCore, posY + rotationXZ * scaleCore,
                posZ - rotationZ * scaleCore + rotationXY * scaleCore, xTop, yBottom, 255, 255, 255);
        aspfix$vertex(buffer, posX + rotationX * scaleCore + rotationYZ * scaleCore, posY + rotationXZ * scaleCore,
                posZ + rotationZ * scaleCore + rotationXY * scaleCore, xBottom, yBottom, 255, 255, 255);
        aspfix$vertex(buffer, posX + rotationX * scaleCore - rotationYZ * scaleCore, posY - rotationXZ * scaleCore,
                posZ + rotationZ * scaleCore - rotationXY * scaleCore, xBottom, yTop, 255, 255, 255);
        GlStateManager.enableLighting();
        tessellator.draw();
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glDepthMask(true);
        GL11.glPopMatrix();
    }

    /** 单顶点：位置 + 顶点色 + UV + 全亮 lightmap（原实现缺后两者导致不可见） */
    @Unique
    private static void aspfix$vertex(BufferBuilder buffer, float x, float y, float z,
                                      float u, float v, int r, int g, int b) {
        buffer.pos(x, y, z).color(r, g, b, 255).tex(u, v).lightmap(240, 240).endVertex();
    }
}
