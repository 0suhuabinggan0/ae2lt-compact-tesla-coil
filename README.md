# AE2LT 紧凑型特斯拉线圈

独立 NeoForge 模组 **Compact Tesla Coil (AE2LT)**，为 Minecraft 1.21.1 的 AE2 Lightning Tech（AE2LT）增加一个紧凑型单方块特斯拉线圈，不修改原版 AE2LT 的 JAR。

当前版本：**1.4.5**

## 功能概览

- 独立单方块，可接入 AE2 网络，保留 HV / EHV 的插入与提取逻辑。
- 默认 **64 并行**，每批固定 **5 tick** 完成。
- 材料按 64 倍消耗；库存或网络能量不足时会自动降低本次并行数，满足单个配方即可启动。
- 高压模式：每次配方消耗 25,000 FE + 2 个 `ae2lt:overload_crystal_dust`。
- 极高压模式：每次配方消耗 500,000 FE + 8 个 HV 能量，并需要 `ae2lt:lightning_collapse_matrix` 作为矩阵催化剂；另有“极高压直产升级卡”可直接用 FE + 水晶粉产出 EHV。
- 水晶粉槽为单格大堆叠槽，支持超过 64 / 1,024 的水晶粉数量；矩阵与升级卡各占一格。
- 界面沿用 AE2LT 特斯拉线圈风格，包含频率绑定、模式切换、电量条、批次进度条、悬停提示和升级卡槽。
- 附带 JEI 19.76+ 数量重复显示的兼容 Mixin；不会修改原版 AE2LT JAR。

## 配方

### 紧凑型特斯拉线圈

在 AE2LT **过载处理工厂** 中制作，消耗 50,000,000 FE + 128 EHV：

```text
64 × ae2lt:tesla_coil
4  × ae2lt:ultimate_overload_core
16 × ae2lt:overload_processor
16 × ae2:crystal_resonance_generator
→ 1 × ae2lt_compact:compact_tesla_coil
```

### 极高压直产升级卡

工作台无序合成：

```text
1 × ae2:advanced_card
2 × ae2lt:overload_processor
1 × ae2lt:ultimate_overload_core
2 × ae2:crystal_resonance_generator
→ 1 × ae2lt_compact:direct_ehv_upgrade
```

模组 JAR 已内置以上配方。`recipes/kubejs_compact_tesla_coil.js` 是可选 KubeJS 脚本，仅在需要覆盖或调试配方时使用。

## 安装

1. 正常关闭 Minecraft（不要在游戏运行时替换 JAR）。
2. 移除整合包 `mods` 目录中旧的 `ae2lt_compact-*.jar`。
3. 将 [`dist/ae2lt_compact-1.4.5.jar`](dist/ae2lt_compact-1.4.5.jar) 放入 `mods` 目录。
4. 启动游戏，确认依赖的 AE2、AE2LT 与 Thunderbolt 均已安装。

物品 ID：`ae2lt_compact:compact_tesla_coil`  
升级卡 ID：`ae2lt_compact:direct_ehv_upgrade`

完整安装说明和测试清单见 [`docs/安装与测试.md`](docs/安装与测试.md)。

## 仓库结构

```text
src/main/java/        Java 源码
src/main/resources/   模型、贴图、语言、配方、mods.toml、Mixin 配置
recipes/              可选 KubeJS 配方脚本
dist/                 已构建 JAR 与 SHA-256 校验文件
docs/                 安装与测试说明
```

当前构建产物 SHA-256：

```text
2D174428358FD4435DE9A227D22E3BE0DAD71BDF0FC31D32BB01ECC8379178C7  ae2lt_compact-1.4.5.jar
```

## 说明

- 这是独立附属模组，不修改原版 AE2LT JAR。
- 界面与部分模型、贴图素材移植自 AE2LT；本仓库目前作为私有备份使用，对外公开或再发布前请确认相关素材许可。
- 构建环境为 Minecraft 1.21.1 / NeoForge 21.1.x / AE2 19.2.x / AE2LT 2.1.x；当前仓库保存的是已验证的 1.4.5 构建结果与源码。
