package com.server.asprenderfix;

import net.minecraftforge.fml.common.Mod;
import zone.rong.mixinbooter.ILateMixinLoader;

import java.util.Collections;
import java.util.List;

@Mod(
        modid = ASPRenderFixMod.MODID,
        name = ASPRenderFixMod.NAME,
        version = ASPRenderFixMod.VERSION,
        dependencies = "required-after:mixinbooter;after:advanced_solar_panels;after:super_solar_panels",
        acceptableRemoteVersions = "*" // 允许单端或双端安装，不会因为另一端没装而拒绝连接
)
public class ASPRenderFixMod implements ILateMixinLoader {

    public static final String MODID = "asprenderfix";
    public static final String NAME = "ASP Molecular Transformer Render Fix";
    public static final String VERSION = "1.0.0";

    @Override
    public List<String> getMixinConfigs() {
        return Collections.singletonList("mixins.asprenderfix.json");
    }
}
