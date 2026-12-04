package com.server.asprenderfix;

import ic2.api.network.NetworkHelper;
import net.minecraft.tileentity.TileEntity;

/**
 * 分子重组仪 active 状态同步状态机（供 ASP / SSP 两个服务端 mixin 共用）。
 *
 * 边缘触发增量同步：active 翻转瞬间（上升/下降沿各一次）立即下发 IC2 字段更新，
 * 断电熄灭零延迟；无翻转时不发任何包。
 *
 * 根因（ASP/SSP 字节码均核实）：updateEntityServer() 在 active 翻转时只调用
 * setActive() 并刷新方块光照，从未通过 IC2 网络下发 "active" 字段；而客户端
 * onNetworkUpdate("active") 与 TESR 的 getActive() 能量核心判定一直在等这个包。
 */
public final class TransformerActiveSync {

    private boolean lastSyncedActive = false;

    /** 仅服务端调用（调用方自行过滤 world == null 或 isRemote）；self 为宿主方块实体 */
    public void tick(TileEntity self, boolean active) {
        if (active != this.lastSyncedActive) {
            this.lastSyncedActive = active;
            NetworkHelper.updateTileEntityField(self, "active");
        }
    }
}
