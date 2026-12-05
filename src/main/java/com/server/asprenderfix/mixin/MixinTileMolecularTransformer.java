package com.server.asprenderfix.mixin;

import com.chocohead.advsolar.tiles.TileEntityMolecularAssembler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * ASP 4.3.0 分子重组仪服务端两处逻辑缺陷修复。
 *
 * 缺陷一：断电宽限计数器溢出。
 * updateEntityServer() 中配方进行且 energyIn <= 0 时 wait 每 tick 自增，
 * wait >= 40 即视为不应工作（熄灭）。但 wait 是 byte——熄灭后它仍在自增，
 * 127 + 1 溢出为 -128 后 "-128 < 40" 判定重新成立，机器再次点亮并持续
 * 168 tick，形成"亮 8.4 秒 / 灭 4.4 秒"的 12.8 秒周期闪烁循环。
 * 修复：tick 头部检测 wait 溢出（负值）即钳回 40，保持"≥40 = 熄灭"稳定。
 *
 * 缺陷二：无能量点亮（与 1.7.10 行为不一致）。
 * 原版 1.12.2 逻辑中"有进行中配方 / canWork()"即 shouldWork=true，先点亮
 * 再等 40 tick 宽限——新机器放入物品、0 EU/t 供电也会先亮 2 秒。
 * 1.7.10（3.5.1）语义：setActive(true) 只在 energyBuffer > 0（当 tick 真有
 * 能量注入）时发生，无能量流入绝不点亮。
 * 修复：Redirect updateEntityServer 内的 setActive 调用，机器当前熄灭且
 * 本 tick 无能量流入时拒绝点亮；其余翻转（有能量点亮、任何熄灭）放行。
 * 断电宽限保持原版 40 tick——只作用于"曾亮过"的机器（先点亮后才有得灭）。
 *
 * wait / energyIn 均为目标类自身声明字段（非继承链），@Shadow 直接解析，
 * 无 MixinBooter 继承解析兼容问题。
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

    @Redirect(method = "updateEntityServer", at = @At(value = "INVOKE",
            target = "Lcom/chocohead/advsolar/tiles/TileEntityMolecularAssembler;setActive(Z)V"))
    private void aspfix$gateActive(TileEntityMolecularAssembler self, boolean value) {
        // 注意不能用 energyIn 判断：vanilla 耗能分支在翻转点之前就把它清零了。
        // wait 才是可靠信号——耗能分支入口即置 0（先于任何消耗），断电分支自增，
        // 故翻转点时刻 wait == 0 ⟺ 本 tick 真有能量流入。
        if (value && !self.getActive() && this.wait != 0) {
            return; // 熄灭状态且本 tick 无能量流入：拒绝点亮（1.7.10 语义）
        }
        self.setActive(value);
    }
}
