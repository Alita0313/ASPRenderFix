package com.server.asprenderfix.mixin;

import com.server.asprenderfix.TransformerActiveSync;
import ic2.core.block.TileEntityBlock;
import net.minecraft.tileentity.TileEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/**
 * Super Solar Panels 1.4.0.2 分子重组仪服务端状态同步。
 * 逻辑与 ASP 版完全一致，见 {@link TransformerActiveSync}。
 * 单目标 / 辅助类位置 / @Shadow 兼容性的原因见 MixinTileMolecularTransformer 注释。
 */
@Mixin(targets = "com.denfop.ssp.molecular.TileEntityMolecularAssembler", remap = false)
public abstract class MixinTileMolecularTransformerSSP extends TileEntity {

    @Unique
    private final TransformerActiveSync aspfix$sync = new TransformerActiveSync();

    @Inject(method = "getNetworkedFields", at = @At("RETURN"))
    private void aspfix$onGetNetworkedFields(CallbackInfoReturnable<List<String>> cir) {
        List<String> fields = cir.getReturnValue();
        if (fields != null && !fields.contains("active")) {
            fields.add("active");
        }
    }

    @Inject(method = "updateEntityServer", at = @At("RETURN"))
    private void aspfix$onServerUpdateReturn(CallbackInfo ci) {
        if (this.world == null || this.world.isRemote) {
            return;
        }
        // 不用 @Shadow：见 MixinTileMolecularTransformer 注释
        boolean active = ((TileEntityBlock) (Object) this).getActive();
        this.aspfix$sync.tick(this, active);
    }
}
