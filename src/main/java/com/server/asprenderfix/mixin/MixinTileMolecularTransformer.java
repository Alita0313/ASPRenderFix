package com.server.asprenderfix.mixin;

import com.chocohead.advsolar.tiles.TileEntityMolecularAssembler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * ASP 4.3.0 分子重组仪断电宽限计数器溢出修复。
 *
 * updateEntityServer() 的断电宽限逻辑：配方进行中且 energyIn <= 0 时 wait 每 tick
 * 自增，wait >= 40 即视为不应工作（熄灭）。但 wait 是 byte——熄灭后它仍在自增，
 * 127 + 1 溢出为 -128 后 "-128 < 40" 判定重新成立，机器再次点亮并持续 168 tick，
 * 形成"亮 8.4 秒 / 灭 4.4 秒"的 12.8 秒周期闪烁循环。
 *
 * 1.7.10（3.5.1）无此问题：其 setActive(true) 只在 energyBuffer > 0（当 tick 真有
 * 能量注入）时调用，0 EU/t 输入机器稳定熄灭。
 *
 * 修复：tick 头部检测 wait 溢出（负值）即钳回 40，保持"≥40 = 熄灭"的稳定状态。
 * wait 为目标类自身声明字段（非继承链），@Shadow 直接解析，无 MixinBooter 兼容问题。
 */
@Mixin(value = TileEntityMolecularAssembler.class, remap = false)
public abstract class MixinTileMolecularTransformer {

    /** 断电宽限计数器（目标类自有 protected byte 字段） */
    @Shadow
    protected byte wait;

    @Inject(method = "updateEntityServer", at = @At("HEAD"))
    private void aspfix$clampWaitOverflow(CallbackInfo ci) {
        if (this.wait < 0) {
            this.wait = 40; // byte 溢出钳制：消除 0 EU/t 断电时的周期性闪烁
        }
    }
}
