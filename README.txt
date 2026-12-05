=====================================================
 ASP Molecular Transformer Render Fix
 分子重组仪光效修复（ASPRenderFix）
 版本 1.0.1 | Minecraft 1.12.2 | Forge
=====================================================

【这是什么】

一个专门修复《高级太阳能》(Advanced Solar Panels) 4.3.0 "分子重组仪"
（Molecular Transformer）工作光效问题的轻量补丁模组。

分子重组仪工作时，机器中心本应出现旋转的等离子核心与呼吸的粒子光效
（1.7.10 原版的经典效果），但移植到 1.12.2 后该效果从未正确显示过。
本模组在不改变任何游戏逻辑的前提下，让这个光效正常工作。

【修复的问题】

  1. 光效绘制数据残缺
     1.12.2 移植时光效绘制代码丢失了顶点颜色与光照贴图数据，
     导致画出的四边形完全不可见——这正是上游作者把该功能默认
     关闭的原因。现已按 1.7.10 原始设计补全。

  2. 混合状态泄漏导致邻居"幽灵化"
     上游移植自 1.7.10 的绘制代码用裸 GL11 调用设置加色混合，
     绕过了 1.12.2 的 GlStateManager 状态缓存；且 TESR 的
     popAttrib 实测不恢复混合因子——泄漏的加色因子会让之后
     渲染的方块实体（包括原版箱子）整体呈半透明。
     现已全部改为缓存感知调用，并在 popAttrib 后强制收敛状态。

  3. 断电宽限计数器溢出
     updateEntityServer 的 wait 计数器是 byte 类型，熄灭后仍在
     自增，溢出为负值后 "-128 < 40" 判定重新成立——0 EU/t 供电
     时机器以约 12.8 秒周期循环闪烁（亮 8.4 秒 / 灭 4.4 秒）。
     现已钳制溢出，断电 2 秒宽限后稳定熄灭（1.7.10 同样稳定）。

  4. 半透明工作区遮挡内部光效
     机器模型中央的半透明"工作区"玻璃罩原本会写深度缓冲，
     把内部光效整个挡住。现在光效可以从工作区正常透出，
     而顶板、底座等不透明部件依然会正确遮挡光效——顶部和
     底部不透视，符合物理直觉。

【工作状态同步说明】

字节码级核实：IC2 的 TileEntityBlock.setActive() 在值变化时原生就会
通过 IC2 网络下发 "active" 字段，ASP 4.3.0 的翻转路径完整走这条链路，
无需任何补丁——本模组不做也不需要做状态同步修复。

【游戏逻辑零改动】

本模组只修显示，不碰任何游戏机制：机器的转化速度、耗电、
断电判定（含原版 2 秒断电宽限）、配方、爆炸等行为与原版完全一致。

【光效开关】

光效开关沿用 ASP 自带配置项：
  config/advanced_solar_panels.cfg
  -> general -> "Draw Molecular Transformer active animation"=true
（默认 false，需要手动开启；不开启则光效保持原版关闭状态）

【安装】

 1. 需要 MixinBooter 12.3+（唯一硬依赖），客户端与服务端都要装。
 2. 将 ASPRenderFix-1.0.1.jar 放入 mods 文件夹即可。
 3. 本模组含服务端逻辑修复（断电宽限计数器钳制），客户端与服务端
    必须同时安装，单端缺失将拒绝连接。

【兼容性】

 - 与 IC2 2.8.221+ / IC2-Patcher 完全兼容
 - 与光影模组共存（光效自带全亮光照，暗处依然可见）
 - 未安装 ASP 时自动休眠，零副作用
 - 静默运行，不产生任何日志噪音

【技术说明】

基于 SpongePowered Mixin（经 MixinBooter 加载）实现，按目标类
存在性动态注入。注入目标均为上游模组自有明文方法，不涉及
Minecraft 混淆名，与 Forge 版本更新基本无关。

详细的字节码级考据（IC2 同步机制、渲染管线、GL 状态铁律）见
docs/ic2-asp-bytecode-notes.md 与 docs/mcp-srg-cheatsheet.md。

=====================================================

【从源码构建】

环境：JDK 8（项目自带 Gradle 5.6.4 wrapper，无需另装 Gradle）

编译需要以下第三方 jar，自行下载后放入项目根目录的 libs/ 文件夹
（因版权原因不入库，文件名需与下述完全一致）：

  !mixinbooter-12.6.jar          —— MixinBooter（GitHub: CleanroomMC/MixinBooter releases）
  Advanced+Solar+Panels-4.3.0.jar —— 高级太阳能（ CurseForge ）
  industrialcraft-2-2.8.222-ex112.jar —— 工业时代2（ CurseForge ）

构建命令：
  gradlew.bat build        （首次构建需联网下载 Forge 依赖）
  gradlew.bat build --offline  （依赖缓存后的推荐方式）

产物位于 build/libs/ASPRenderFix-1.0.1.jar

工具：tools/desrg.py 可将 1.12.2 反编译源码中的 SRG 混淆名批量替换
为可读名并清理反编译注释，便于对照分析其他模组。
