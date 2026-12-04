package com.server.asprenderfix.mixin.client;

import com.denfop.ssp.molecular.PrettyMolecularTransformerModel;
import org.lwjgl.opengl.GL11;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * SSP 分子重组仪模型：半透明工作区（coreWorkZone）不写深度。
 * 原理与 ASP 版一致，见 MixinTransformerModel 注释。
 * 注入点已从 SSP 1.4.0.2 生产 jar 字节码核实（func_78088_a，ordinal 9）。
 */
@Mixin(value = PrettyMolecularTransformerModel.class, remap = false)
public abstract class MixinTransformerModelSSP {

    @Inject(method = "func_78088_a", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/model/ModelRenderer;func_78785_a(F)V", ordinal = 9))
    private void aspfix$beforeWorkZone(CallbackInfo ci) {
        GL11.glDepthMask(false);
    }

    @Inject(method = "func_78088_a", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/model/ModelRenderer;func_78785_a(F)V", ordinal = 9, shift = At.Shift.AFTER))
    private void aspfix$afterWorkZone(CallbackInfo ci) {
        GL11.glDepthMask(true);
    }
}
