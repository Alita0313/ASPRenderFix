# IC2 2.8.222 字段同步 & ASP 4.3.0 分子重组仪渲染 — 字节码级考据

> 考据对象：`libs/industrialcraft-2-2.8.222-ex112.jar`、`libs/Advanced+Solar+Panels-4.3.0.jar`、
> `Advanced Solar Panels-3.5.1.jar.src`（1.7.10 反编译参考，未入库）。
> 全部结论均由 `javap -c` 反汇编逐环节核实（2026-12-05），方法名均为生产 jar 真名。

## 〇、结论速览

| 问题 | 结论 |
|---|---|
| IC2 会不会自动同步 `active`？ | **会**。`TileEntityBlock.setActive()` 值变化时自动调 `updateTileEntityField(this, "active")` 下发 |
| ASP 4.3.0 翻转时走不走这条路？ | **走**。`updateEntityServer` 尾部 `if (getActive() != shouldWork) setActive(shouldWork)` |
| IC2 字段同步会不会串台（发错机器）？ | **不会**。全链路按 TE 实例 + 精确 BlockPos 路由，逐环节核实无共享状态 |
| 相邻的未工作机器核心发亮是为什么？ | **方块光借亮**：active 机器 `getLightValue()=12`，光照传到邻居；TESR 用 `getCombinedLight(自身位置)` 渲染模型 |
| ASP 光效原版不显示的真根因？ | `renderCore` 顶点数据不完整（缺顶点色 + lightmap），加色混合下画了寂寞，作者因此默认关闭动画 |
| 修好光效后邻居机器/箱子"幽灵化半透明"？ | **裸 GL11 混合因子泄漏 + 缓存跳过自持**，见 §六 |

## 一、IC2 字段同步全链路（服务端 → 客户端）

### 1. 入口：`TileEntityBlock.setActive(boolean)`（ic2.core.block）

```java
// 字节码还原：
if (this.active == state) return;          // 无变化不发包
this.active = state;
IC2.network.get(true).updateTileEntityField(this, "active");
```

- `SideGateway.get(boolean)`：**`true` → serverInstance，`false` → clientInstance**（别记反）。
- `active` 是 `TileEntityBlock` 的 `private boolean`，子类只能经 `setActive()` 修改 → **任何 flip 必然触发同步**。
- `getNetworkedFields()` 每次返回**新建** ArrayList：`["teBlk=<名>", "active", "facing"]`——
  `active` 天生在白名单里，"把 active 加进白名单"这类修复是无意义的死代码。

### 2. 服务端入队：`NetworkManager.updateTileEntityField`（ic2.core.network）

```java
if (isClient()) { /* 客户端→服务器修改字段路径，要求字段带 @ClientModifiable，否则告警丢弃 */ }
else getTeUpdateData(te).addGlobalField(field);   // 仅记字段名，不记值
```

- `getTeUpdateData(te)`：`WorldData.tesToUpdate` 是 `Map<TileEntity, TeUpdateDataServer>`——**按 TE 实例**分队列。
- `TeUpdateDataServer` 只存 `Set<String> globalFields` + `Map<EntityPlayerMP, Set<String>> playerFieldMap`。
- 值在**发送时**才从 TE 实例反射读取 → 队列阶段零值快照、零串台可能。

### 3. 序列化：`TeUpdate.send(WorldData, NetworkManager)`（tick 末统一发）

每个 TE 条目：

```
[BlockPos 编码] [short 字段数] [每字段: writeFieldData(te, name)]
```

- 先 `getPlayersInRange(world, pos)` 过滤收件人，没人看就跳过。
- `writeFieldData(te, name, buf)`：
  - 字段名含 `=`（如 `teBlk=xxx`）→ 拆成 `writeString("teBlk")` + 编码值字符串（静态伪字段，不反射）；
  - 普通 → `writeString(name)` + `DataEncoder.encode(ReflectionUtil.getValueRecursive(te, name))`——**值从该 TE 实例读**。
- 每玩家一个 `GrowingBuffer`（先 `writeInt(dimension)`），全局字段广播 + 玩家私有字段追加，字段数上限 65535。

### 4. 客户端解析：`TeUpdate.receive(GrowingBuffer)`

```
readInt(dimension) → 循环: decode(BlockPos) → readUnsignedShort(字段数) → 每字段(readString, decode值)
```

- 名字等于 `"teBlk"` 的字段：值经 `TeBlockRegistry.get(name).getTeClass()`（或 `Old-` 前缀走 `getOld`）解析出
  `TeData.teClass`——**只有 IC2 注册的 TeBlock 机器才有**，第三方 mod 的 TE 此处为 null。
- 其余进 `TeData.addField(name, value)`。
- 若 teClass 非空，顺手 `getFieldRecursive(teClass, name)` 缓存 `FieldData.field`，应用时省一次反射查找。

### 5. 客户端应用：`TeUpdate.apply(TeData, World)`（注入主线程执行）

```java
if (!world.isBlockLoaded(pos, false)) return;      // 区块没加载直接丢弃
te = world.getTileEntity(pos);                     // 精确坐标定位
if (teClass != null && (te == null || te.getClass() != teClass || te.isInvalid() || te.getWorld() != world)) {
    te = TileEntityBlock.instantiate(teClass);     // 仅 IC2 TeBlock 机器：缺失则按类重建
    world.setTileEntity(pos, te);
}
for (FieldData f : fields) {
    value = DataEncoder.getValue(f.value);         // 解引用（如 IResolvableValue）
    f.field != null ? ReflectionUtil.setValue(te, f.field, value)
                    : ReflectionUtil.setValueRecursive(te, f.name, value);
    if (te instanceof INetworkUpdateListener) te.onNetworkUpdate(f.name);   // ASP 在此刷新光照
}
```

**串台判定：不可能。** 定位 = `world.getTileEntity(BlockPos)`，写值 = 对该实例反射；唯一按类操作（instantiate）也发生在同一 pos 上。

## 二、ASP 4.3.0 关键事实（com.chocohead.advsolar）

| 位置 | 行为（字节码核实） |
|---|---|
| `TileEntityMolecularAssembler.updateEntityServer` 尾部 | `if (getActive() != shouldWork) { setActive(shouldWork); world.checkLightFor(BLOCK, pos); }` —— **同步靠 IC2 原生**，只补了个光照刷新 |
| `getLightValue()` | `getActive() ? 12 : 0` —— active 机器发 12 级方块光，向四周传播 |
| `onNetworkUpdate(String)` | super 后仅对 `"active"` 调 `world.checkLightFor(BLOCK, pos)`（客户端收包刷光照） |
| `getNetworkedFields()` | super 链 + `"energyUsed"` + `"energyIn"`（`active`/`facing` 继承自 IC2 基类） |
| TESR `PrettyMolecularTransformerTESR.render` | 核心光效条件三元组：`te != null && drawActiveCore(静态配置) && te.getActive()`（**客户端字段**） |
| TESR `getTileLighting(te, min)` | te 已加载 → `world.getCombinedLight(te.getPos(), min)` —— **模型亮度取自身位置世界光照（含邻居借光）**；未加载 → BLOCK 光与 min 取大 + 天光 |
| 模型渲染方法 | `func_78088_a`（ModelBase.render 的 SRG 名）；`coreWorkZone` = 第 10 处（ordinal 9）`ModelRenderer.func_78785_a(F)V` |
| 动效开关 | `config/advanced_solar_panels.cfg → [general] → "Draw Molecular Transformer active animation"`，客户端 preInit 读入静态字段 `drawActiveCore`，**默认 false**（作者知道画不出来） |
| `renderCore` 原版缺陷 | 等离子体四边形从不写顶点色（`glColor4f` 不进 BLOCK 顶点格式 → alpha=0）、两个四边形均无 lightmap（采样最暗光照），加色混合下不可见 —— 本项目 `@Overwrite` 补 `.color(...)` + `.lightmap(240,240)` 即修复 |

## 三、1.7.10（ASP 3.5.1）参考实现 —— 它为什么"从不串台"

- `getNetworkedFields()` 返回**空静态列表**，IC2 同步机制整体绕开。
- 翻转时：`setActive(state, network=true)` → `PacketChangeState.issue(te, 1/0, null)` —— 自定义包，携带精确 xyz。
- 客户端：`worldClient.getTileEntity(x, y, z)` → `instanceof IReceiveServerEvents` → `onServerEvent(id)` → `setActive(state, false)`（不再回发）。
- 另有 vanilla `onDataPacket`（S35）从 NBT 读 `active` 作兜底。
- 启示：**不是 IC2 同步会串台，是 1.7.10 作者干脆没用它**；两代实现路由都是精确坐标，无优劣之分。

## 四、诊断案例复盘：相邻未工作机器核心发亮

排查路径（依次排除）：

1. 服务端修复 mixin 串发？——否，注入回调 `this` 即目标 TE 自身，`updateTileEntityField(this,…)` 按自身位置打包。
2. IC2 客户端应用串台？——否，见 §一.5，全链路 BlockPos 精确路由（本文档即该排查的产物）。
3. **光照借亮（存活）**：`getLightValue()=12` → 方块光传到相邻位置（约 11 级）→ TESR 用 `getCombinedLight(自身位置)` 渲染**整个模型** → 未工作机器的核心贴图区域被照亮。属 vanilla 行为。

**判别口诀**：会旋转/呼吸的青白动态光斑 = `renderCore`（active 真·为 true）；核心贴图区域整体变亮但无动画 = 光照借亮。

## 五、附：本次考据用到的命令套路

```bash
# 解包（整 jar 解开再 grep 引用最稳，unzip 通配符模式在 Git Bash 下有坑）
unzip -q 某mod.jar -d 解包目录
grep -rla "ClassNameToFind" . --include="*.class"    # 二进制 grep 找类的引用方

# 看结构 → 看字节码（-p 含私有成员）
javap -p  com/example/Foo.class
javap -c -p com/example/Foo.class

# 只看某方法（sed 截到下一个空行）
javap -c -p Foo.class | sed -n '/方法名/,/^$/p'
```

## 六、1.12.2 GL 状态铁律 —— "幽灵化半透明"渲染 bug 全记录

**症状**：修好光效后，凡在 active 机器之后渲染的 TileEntity（含原版箱子）整体半透明，
视角/距离相关（实为渲染顺序相关），白天黑夜均复现。

**排查路径**（供复用）：静态字节码逐环节排除（IC2 同步、调度器、pushAttrib 范围、顶点数学
与 1.7.10 逐项一致）→ 插桩 dump GL 状态（`glGetInteger(GL_BLEND_SRC/DST)` 等）→ 二分法
清空 renderCore → 分层禁用 → **`after-popattrib` 采样点实锤：`popAttrib` 后 `src=770 dst=1`**。

**根因链**（三条环环相扣）：

1. 我们的 `renderCore` 用**裸 `GL11.glBlendFunc(770, 1)`**（加色）——绕过 `GlStateManager` 缓存；
2. TESR 自带的 `popAttrib`（`GlStateManager.pushAttrib(8256)` = LIGHTING|COLOR_BUFFER 位）实测**只恢复了
   blend 开关、没恢复混合因子**——(770,1) 泄漏进后续渲染；
3. 致命自持：缓存认为因子仍是 (770,771)，后续所有托管 `blendFunc(SA, OMSA)` 调用**因缓存命中被跳过**，
   再也没有真实 `glBlendFunc` 纠正它——之后画的一切（不自管混合因子的箱子等）全按加色渲染 = 幽灵化。

**两条铁律**：

1. **改 GL 状态一律走 `GlStateManager`（缓存感知），不要裸 `GL11.*`**——1.8+ 有 Java 侧状态缓存，
   缓存命中即跳过真实调用；裸调用改了真实 GL 却瞒着缓存，泄漏即永久化。1.7.10 没有缓存层，
   同样的裸代码无害——这就是旧代码移植过来的隐性坑。
2. **穿过任何 `pushAttrib`/`popAttrib` 边界后，用 GlStateManager 重新声明一次关键状态**
   （blendFunc/lighting/depthMask/color）——属性栈恢复的是真实 GL，同样不通知缓存。

**本项目修复**：renderCore 全部改 GlStateManager 调用 + 在 TESR 的 `popAttrib`（`func_179099_b`）
之后注入强制状态收敛（`blendFunc(SRC_ALPHA, ONE_MINUS_SRC_ALPHA)` + `enableLighting` +
`depthMask(true)` + `color(1,1,1,1)`）。

**插桩排查技巧**（本次用到）：在渲染路径注入 `dumpState`——`glGetBoolean(GL_BLEND)`、
`glGetInteger(GL_BLEND_SRC/GL_BLEND_DST/GL_MATRIX_MODE/GL_ACTIVE_TEXTURE)`、
`glGetFloat(GL_CURRENT_COLOR)` 取 alpha、属性栈深度 `glGetInteger(2992)`、`glGetError()`；
分"我们画完 / 跟在 active 后的机器 / 正常基线"三个采样点对照，泄漏一眼现形。

SRG 名 ↔ MCP 名对照见 [mcp-srg-cheatsheet.md](mcp-srg-cheatsheet.md)。
