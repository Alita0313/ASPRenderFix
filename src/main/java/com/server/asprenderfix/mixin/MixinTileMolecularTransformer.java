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
 * Advanced Solar Panels 4.3.0 分子重组仪服务端状态同步。
 *
 * 注意 1：每个可选 mod 必须使用独立的单目标 mixin —— 多目标 mixin 在任一
 * 目标缺失时会被 mixin 框架整体标记失败。
 *
 * 注意 2：辅助类（TransformerActiveSync 等）不能放在 mixin 包里 —— mixin
 * 配置声明的包属于 mixin 框架命名空间，其中的非 mixin 类会被拒绝加载
 * （NoClassDefFoundError）。
 *
 * 注意 3：MixinBooter 12.3 的 mixin 分支解析继承层次 @Shadow 有缺陷，
 * 12.6 已修复；如需兼容 12.3，把 @Shadow 改回运行期强转
 * {@code ((ic2.core.block.TileEntityBlock)(Object)this).getActive()}。
 */
@Mixin(targets = "com.chocohead.advsolar.tiles.TileEntityMolecularAssembler", remap = false)
public abstract class MixinTileMolecularTransformer extends TileEntity {

    @Unique
    private final TransformerActiveSync aspfix$sync = new TransformerActiveSync();

    /**
     * 追加同步字段白名单：玩家进入机器所在区块时，IC2 底层会随初始数据
     * 下发 "active"，保证路过就能看到光效。幂等：基类已登记则跳过。
     */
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
        // 不用 @Shadow：本环境（MixinBooter 12.3/12.6 均复现）解析继承自 IC2 基类的
        // shadow 成员会失败；运行期强转 + 直调是普通字节码调用，环境免疫。
        boolean active = ((TileEntityBlock) (Object) this).getActive();
        this.aspfix$sync.tick(this, active);
    }
}
