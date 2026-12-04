package com.server.asprenderfix.mixin;

import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;

/**
 * 按需动态加载插件：对每一个 mixin 注入目标逐一探测。
 * 目标类（来自 ASP 或 SSP）不存在时自动跳过对应注入，
 * 确保只装其中一个 mod、或两个都不装时，服务器/客户端零报错启动。
 */
public class ASPCompatMixinPlugin implements IMixinConfigPlugin {

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        return isClassOnClasspath(targetClassName);
    }

    /**
     * 纯 classpath 资源探测，绝不触发类加载。
     *
     * 注意：不能用 Class.forName —— shouldApplyMixin 在目标类的加载/转换过程中被回调，
     * 对其重入 Class.forName 会让 JVM 把目标类的定义缓存为失败，随后所有真实加载
     * 直接抛 NoClassDefFoundError（游戏初始化阶段即崩，堆栈只指向外层加载点）。
     * 资源探测零加载零链接零重入，也不会让目标类抢先以未混淆状态加载。
     */
    private static boolean isClassOnClasspath(String className) {
        String path = className.replace('.', '/').concat(".class");
        return ASPCompatMixinPlugin.class.getClassLoader().getResourceAsStream(path) != null;
    }

    @Override
    public void onLoad(String mixinPackage) {}

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {}

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}
}
