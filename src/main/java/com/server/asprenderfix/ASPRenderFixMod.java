package com.server.asprenderfix;

import net.minecraftforge.fml.common.Mod;
import zone.rong.mixinbooter.ILateMixinLoader;

import java.util.Collections;
import java.util.List;

@Mod(
        modid = ASPRenderFixMod.MODID,
        name = ASPRenderFixMod.NAME,
        version = ASPRenderFixMod.VERSION,
        dependencies = "required-after:mixinbooter;after:advanced_solar_panels"
        // 无 acceptableRemoteVersions：本模组含服务端逻辑修复（wait 溢出钳制），
        // 要求客户端与服务端同时安装，未装一端将拒绝连接
)
public class ASPRenderFixMod implements ILateMixinLoader {

    public static final String MODID = "asprenderfix";
    public static final String NAME = "ASP Molecular Transformer Render Fix";
    public static final String VERSION = "1.0.3";

    @Override
    public List<String> getMixinConfigs() {
        return Collections.singletonList("mixins.asprenderfix.json");
    }
}
