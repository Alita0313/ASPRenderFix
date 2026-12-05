package com.server.asprenderfix.mixin.client;

import com.chocohead.advsolar.renders.PrettyMolecularTransformerModel;
import net.minecraft.client.renderer.GlStateManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * ASP 分子重组仪模型：半透明工作区（coreWorkZone）改为不写深度。
 *
 * 半透明几何写深度会挡住其后的所有绘制 —— 原版中能量核心光效位于工作区内部，
 * 深度测试开着时会被工作区表面完全遮住。让半透明盒子不写深度后：
 * 光效从工作区四周正常透出（四周正常看），而顶板/底座/电极臂等不透明部件
 * 依然正常遮挡光效（顶部和底部不透视）。透过玻璃能看到其后之物本就是
 * 物理正确行为，对所有机器无条件生效。
 *
 * GL 状态一律走 GlStateManager（缓存感知），见项目铁律第 7 条。
 *
 * 注入点（已从 4.3.0 生产 jar 字节码核实）：
 * 模型渲染方法为 func_78088_a（ModelBase.render 的 SRG 名，生产环境真名）；
 * 其中第 10 处（ordinal 9）ModelRenderer.func_78785_a(F)V 调用即 coreWorkZone。
 */
@Mixin(value = PrettyMolecularTransformerModel.class, remap = false)
public abstract class MixinTransformerModel {

    @Inject(method = "func_78088_a", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/model/ModelRenderer;func_78785_a(F)V", ordinal = 9))
    private void aspfix$beforeWorkZone(CallbackInfo ci) {
        GlStateManager.depthMask(false); // 半透明工作区不写深度
    }

    @Inject(method = "func_78088_a", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/model/ModelRenderer;func_78785_a(F)V", ordinal = 9, shift = At.Shift.AFTER))
    private void aspfix$afterWorkZone(CallbackInfo ci) {
        GlStateManager.depthMask(true); // 恢复，不影响其余部件的深度
    }
}
