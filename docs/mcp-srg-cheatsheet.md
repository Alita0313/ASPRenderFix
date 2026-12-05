# Minecraft 1.12.2 MCP ↔ SRG 对照速查表

> 环境：Forge 1.12.2-14.23.5.2864 + MCP snapshot `20171003-1.12`（本项目构建所用映射）
> 生成于 2026-12-03，全部条目已从本机 Gradle 缓存的官方映射文件核对。

## 一、完整官方映射文件（就在本机）

| 文件 | 内容 | 用途 |
|---|---|---|
| `~/.gradle/caches/forge_gradle/minecraft_user_repo/de/oceanlabs/mcp/mcp_config/1.12.2-20200226.224830/srg_to_snapshot_20171003-1.12.tsrg` | **SRG ↔ MCP 名**（36076 行，按类分组） | 查 mixin / reobf 对照，最常用 |
| 同目录 `obf_to_srg.tsrg` | notch ↔ SRG | 查混淆原始名 |
| `~/.gradle/caches/forge_gradle/maven_downloader/de/oceanlabs/mcp/mcp_snapshot/20171003-1.12/mcp_snapshot-20171003-1.12.zip` | `fields.csv` / `methods.csv`（含**参数与用途说明列**） | 想知道方法干什么用时看这个 |
| `~/.gradle/caches/forge_gradle/minecraft_user_repo/net/minecraftforge/forge/1.12.2-..._mapped_snapshot.../forge-1.12.2-...jar` | MCP 名的完整 MC+Forge（可用 javap 看反编译签名） | 查 MCP 侧方法签名 |

### 快速查询命令

```bash
# 按 MCP 名查 SRG（例：pushMatrix）
grep -E " pushMatrix$" "$TSRG"

# 按类过滤（例：GlStateManager 全部成员）
awk '/^net\/minecraft\/client\/renderer\/GlStateManager /{f=1;next} f&&/^[^ \t]/{f=0} f' "$TSRG"

# 反向：生产 jar（如各类 1.12.2 mod）里看到 func_179094_E 不知道是啥
grep "func_179094_e " "$TSRG"    # 注意 tsrg 里是小写后缀原样

# 看方法用途说明（解压 mcp_snapshot zip 后）
grep -i "checklight" methods.csv
```

**实用技巧**：第三方 1.12.2 mod 的生产 jar 里**直接就是 SRG 名** —— `javap -c -cp 某mod.jar 包名.类名` 看到的 `func_xxxxx_x` 就是它运行时的真名；对照本表即得 MCP 名。

## 二、本项目实战用到的映射（已从 jar 字节码双重验证）

| MCP 名（开发期） | SRG 名（生产 jar） | 所属类 | 本项目用途 |
|---|---|---|---|
| `world` | `field_145850_b` | TileEntity | mixin 里判断端侧 |
| `pos` | `field_174879_c` | TileEntity | 定位日志 |
| `isRemote` | `field_72995_K` | World | 服务端过滤 |
| `getActive()` / `setActive()` | 明文（IC2 自有） | ic2 TileEntityBlock | 工作状态读写（setActive 自带网络同步，见 ic2-asp-bytecode-notes §一） |
| `updateEntityServer()` | 明文（IC2 自有） | ic2 TileEntityBlock | 服务端 tick（IC2 原生已同步 active，无需注入） |
| `getNetworkedFields()` | 明文（IC2 自有） | ic2 TileEntityBlock | 同步白名单（IC2 基类已含 active，曾误以为缺失） |
| `onNetworkUpdate(String)` | 明文（IC2 自有） | ic2 TileEntityBlock | 客户端收包回调 |
| `render(...)` | `func_192841_a`（桥方法） | TileEntitySpecialRenderer | TESR 渲染注入点 |

## 三、常用速查

### TileEntity 生命周期
| MCP | SRG |
|---|---|
| `update()`（ITickable） | `func_73660_a` |
| `markDirty()` | `func_70296_d` |
| `readFromNBT(NBT)` | `func_145839_a` |
| `writeToNBT(NBT)` | `func_189515_b` |
| `validate()` / `invalidate()` | `func_145829_t` / `func_145843_s` |
| `getWorld()` / `hasWorld()` | `func_145831_w` / `func_145830_o` |
| `getBlockType()` | `func_145838_q` |
| `getDistanceSq(DDD)` | `func_145835_a` |
| `getRenderBoundingBox()` | 无重映射（@SideOnly，1.12.2 仅客户端存在）|（默认 INFINITE_EXTENT_AABB，无限盒） |
| `getMaxRenderDistanceSquared()` | `func_145833_n`（默认 4096.0 = 64 格） |

### World 访问
| MCP | SRG |
|---|---|
| `getBlockState(pos)` | `func_180495_p` |
| `setBlockState(pos, state, flags)` | `func_180501_a` |
| `getTileEntity(pos)` | `func_175625_s` |
| `setBlockToAir(pos)` | `func_175698_g` |
| `checkLight(pos)` | `func_175664_x` |
| `checkLightFor(EnumSkyBlock, pos)` | `func_180500_c` |
| `getCombinedLight(pos, level)` | `func_175626_b` |
| `markChunkDirty(pos, te)` | `func_175646_b` |
| `playSound(...)` 多个重载 | `func_184133_a` / `func_184134_a` / `func_184148_a` |
| `getChunkFromBlockCoords(pos)` | `func_175726_f` |

### GlStateManager 渲染
| MCP | SRG |
|---|---|
| `pushMatrix()` / `popMatrix()` | `func_179094_E` / `func_179121_F` |
| `translate(FFF/DDD)` | `func_179109_b` / `func_179137_b` |
| `rotate(FFFF)` | `func_179114_b` |
| `scale(FFF)` | `func_179152_a`（DDD 版 `func_179139_a`） |
| `color(FFF)` / `color(FFFF)` | `func_179124_c` / `func_179131_c` |
| `enableBlend()` / `disableBlend()` | `func_179147_l` / `func_179084_k` |
| `blendFunc(II)` | `func_179112_b` |
| `enableLighting()` / `disableLighting()` | `func_179145_e` / `func_179140_f` |
| `matrixMode(I)` | `func_179128_n` |
| `disableTexture2D()` | `func_179090_x` |
| `bindTexture(I)`（纹理 id 版） | `func_179144_i` |

### TESR 渲染管线
| MCP | SRG |
|---|---|
| `TileEntitySpecialRenderer.render(te,DDD,FIF)` | `func_192841_a`（**mod 生产 jar 里 TESR 重写的就是它**，另有明文 `render` 桥） |
| `renderTileEntityAt(...)`（旧版抽象） | `func_180535_a` |
| `bindTexture(ResourceLocation)`（TESR 方法） | `func_147499_a` |
| `TileEntityRendererDispatcher.render(te,F,I)` | `func_180546_a` |
| `OpenGlHelper.setLightmapTextureCoords(I,F,F)` | `func_77475_a` |
| `OpenGlHelper.lightmapTexUnit` | `field_77476_b` |
| `Minecraft.getMinecraft()` | `func_71410_x` |
| `Minecraft.player` / `Minecraft.world` | `field_71439_g` / `field_71441_e` |
| `Tessellator.getInstance()` | `func_178181_a` |

## 四、本项目开发中沉淀的 1.12.2 mixin 铁律

1. **注入目标是 mod/IC2 自有方法 → 用明文名 + `remap = false`，无需 refmap**；目标是 MC 方法 → 名字必须走 refmap 或强转调用。
2. **mixin 方法体里的 MC 成员引用（如 `this.world`）由 `reobfJar` 自动重映射**，不用操心；但**注解字符串里的方法名不会被重映射**。
3. MixinBooter 12.3/12.6 的 shadow 解析不搜继承链 → 继承成员用 `((基类)(Object)this).方法()` 强转直调。
4. 多目标 mixin 任一目标缺失即整体失败 → 可选 mod 必须单目标单文件。
5. mixin 包里不能放普通辅助类（会被拒绝加载）。
6. 插件存在性探测用 `getResourceAsStream`，绝不能 `Class.forName`（重入加载会永久毒化目标类）。
7. **改 GL 状态一律走 `GlStateManager`，不要裸 `GL11.*`**——缓存命中即跳过真实调用，裸调用会让缓存与真实 GL 脱钩，泄漏自持（1.7.10 无缓存层故裸调用无害，旧代码移植的隐性坑）。
8. **穿过 `pushAttrib`/`popAttrib` 边界后，用 GlStateManager 重新声明关键状态**——属性栈只恢复真实 GL，不通知缓存；实测 8256 位掩码下混合因子甚至未被恢复。详见 ic2-asp-bytecode-notes §六。
