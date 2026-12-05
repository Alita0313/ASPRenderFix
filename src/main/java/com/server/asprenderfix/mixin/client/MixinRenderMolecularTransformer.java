package com.server.asprenderfix.mixin.client;

import com.chocohead.advsolar.renders.PrettyMolecularTransformerTESR;
import com.chocohead.advsolar.tiles.TileEntityMolecularAssembler;
import net.minecraft.client.renderer.ActiveRenderInfo;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.MathHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * ASP 分子重组仪动效修复。
 *
 * 动效开关完全由 ASP 自身配置控制：
 * config/advanced_solar_panels.cfg → [general] → "Draw Molecular Transformer active animation"=true
 * （配置在客户端 preInit 读入并写入 drawActiveCore 静态字段，接线已验证无缺陷）
 *
 * 本 mixin 只修一处：@Overwrite 修复 renderCore —— 原实现自旧版本移植后顶点数据不完整：
 * 等离子体四边形从未写顶点色（GL11.glColor4f 不会进入 BLOCK 顶点格式的颜色属性，
 * 缓冲区残留 0 → alpha=0），两个四边形均未写 lightmap（残留 0 → 采样最暗光照），
 * 在加色混合下等于画了个寂寞 —— 这就是作者把该功能默认关闭的原因。
 * 修复：每顶点补 .color(...) 与 .lightmap(240,240)（全亮，能量光效本应自发光），
 * 动画相位 / 尺寸 / GL 状态序列与原实现完全一致。
 */
@Mixin(value = PrettyMolecularTransformerTESR.class, remap = false)
public abstract class MixinRenderMolecularTransformer extends TileEntitySpecialRenderer<TileEntityMolecularAssembler> {

    @Unique
    private static final ResourceLocation aspfix$PLAZMA = new ResourceLocation("advanced_solar_panels", "textures/models/plazma.png");

    @Unique
    private static final ResourceLocation aspfix$PARTICLES = new ResourceLocation("advanced_solar_panels", "textures/models/particles.png");

    /** 动画相位计数（原实现用实例字段 ticker，此处用自有字段避开 @Shadow） */
    @Unique
    private static int aspfix$ticker = 0;

    /**
     * 关键修复：TESR 的 popAttrib（func_179099_b）之后把混合状态强制同步回规范环境。
     *
     * 实测（diag 日志）：本环境下 popAttrib 只恢复了 blend 开关，没恢复混合因子——
     * renderCore 用的加色因子 (770,1) 会残留到后续渲染；而 GlStateManager 缓存仍
     * 记作 (770,771)，后续所有托管 blendFunc(SRC_ALPHA, ONE_MINUS_SRC_ALPHA) 调用
     * 都因缓存命中被跳过，泄漏自持——之后画的一切（箱子等不自管混合因子的
     * TileEntity）都按加色混合渲染，观感即"整机半透明/幽灵化"。
     *
     * 在这里用 GlStateManager 显式重设（同时更新缓存与真实 GL），把状态收敛回
     * TESR 段的规范环境（blend 开、标准因子、光照开、深度写开、白色）。
     */
    @Inject(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/GlStateManager;func_179099_b()V", shift = At.Shift.AFTER))
    private void aspfix$afterPopAttrib(TileEntityMolecularAssembler te, double x, double y, double z,
                                       float partialTicks, int destroyStage, float alpha, CallbackInfo ci) {
        GlStateManager.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        GlStateManager.enableLighting();
        GlStateManager.depthMask(true);
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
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
        // 注意全部走 GlStateManager（缓存感知）：裸 GL11 调用会绕过状态缓存，
        // 一旦 popAttrib 没能恢复混合因子，缓存认为还是 (770,771) 而真实 GL 已是
        // (770,1)，后续所有托管 blendFunc 调用都会因缓存命中被跳过 → 加色因子
        // 永久泄漏 → 之后渲染的箱子/机器全部被加色洗成半透明（幽灵化）。
        // （1.7.10 没有 GlStateManager 缓存层，裸 GL11 无此问题。）
        GlStateManager.pushMatrix();
        GlStateManager.depthMask(false);
        GlStateManager.enableBlend();
        GlStateManager.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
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
        GlStateManager.disableBlend();
        GlStateManager.depthMask(true);
        GlStateManager.popMatrix();

        // ---- 粒子四边形：白色，尺寸带呼吸动画 ----
        GlStateManager.pushMatrix();
        GlStateManager.depthMask(false);
        GlStateManager.enableBlend();
        GlStateManager.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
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
        GlStateManager.disableBlend();
        GlStateManager.depthMask(true);
        GlStateManager.popMatrix();
    }

    /** 单顶点：位置 + 顶点色 + UV + 全亮 lightmap（原实现缺后两者导致不可见） */
    @Unique
    private static void aspfix$vertex(BufferBuilder buffer, float x, float y, float z,
                                      float u, float v, int r, int g, int b) {
        buffer.pos(x, y, z).color(r, g, b, 255).tex(u, v).lightmap(240, 240).endVertex();
    }
}
