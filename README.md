# MCphone

把一部能用的智能手机塞进 Minecraft —— 拍照、翻相册、换壁纸、听歌、聊天、装 App。

**Minecraft 26.1.2**（NeoForge 26.1.2.100+ / Fabric、Java 25）· **Minecraft 1.21.11**（NeoForge 21.11.48+ / Fabric、Java 21）· **Minecraft 1.21.1**（NeoForge 21.1.200+ / Fabric）· **Minecraft 1.20.1**（Forge 47.4.0+ / Fabric）· 客户端与服务端都需安装

[下载：Modrinth](https://modrinth.com/mod/mcphone) ·
[CurseForge](https://www.curseforge.com/minecraft/mc-mods/mcphone) ·
[更新日志](../../releases)

## 文档在 wiki

**[📖 使用手册](../../wiki/Manual)** —— 每个 App 怎么用、设置、换肤、服主须知

**[🔌 附属接口文档](../../wiki/Addon-API)** —— 做一个自己的手机 App

**[🧩 附属一览](../../wiki/Addons)** —— 第三方基于 App SPI 做的模组

wiki 是文档的唯一真源，仓库里不再另存一份。

## 装了什么

十四个内建 App：相机、相册、音乐、聊天、时钟、天气、记事本、传送石、浏览器、阅读、任务书、终端、应用商店、设置。
手机放进副手可挂到画面上；主屏可拖动排序与分页；界面可缩放；整套 UI 可用资源包换肤。

**MCphone 自己一个前置都没有。** 装了 Curios、Waystones、MCEF、NetMusic、Patchouli、GuideME、
沉浸工程、FTB Quests、FTB Teams、AE2 / Refined Storage / Tom's Simple Storage 会各多一块内容，不装一切照常。
装了 FTB Teams 并在队伍中时，美西螈里会多出一行「FTB Teams 队伍聊天」，可在聊天设置或手机「设置 → App 管理器 → 美西螈」里开关。
详见 [wiki → 可选依赖](../../wiki/Getting-Started#可选依赖)。

## 支持的版本

一个分支，一次发版所有目标各出一个 jar，不按 Minecraft 版本或加载器分分支。
按分支划分时，非主力分支的更新依赖额外的「追平」提交，其时机不受任何机制约束，
老版本因而长期滞后。

支持哪些目标由 [`versions/targets.json`](versions/targets.json) 声明 ——
每个 Minecraft 版本都有 Forge / NeoForge / Fabric 三条，正式发布矩阵中的目标：

| 目标 | Minecraft | 加载器 | 状态 |
|---|---|---|---|
| `26.1.2-fabric` | 26.1.2 | Fabric | 产物进 Release |
| `26.1.2-neoforge` | 26.1.2 | NeoForge | 产物进 Release |
| `1.21.11-fabric` | 1.21.11 | Fabric | 产物进 Release |
| `1.21.11-neoforge` | 1.21.11 | NeoForge | 产物进 Release |
| `1.21.1-fabric` | 1.21.1 | Fabric | 产物进 Release |
| `1.21.1-neoforge` | 1.21.1 | NeoForge | 产物进 Release |
| `1.20.1-forge` | 1.20.1 | Forge | 产物进 Release |
| `1.20.1-fabric` | 1.20.1 | Fabric | 产物进 Release |

Minecraft 1.20.1 Fabric 需要 Java 17、Fabric Loader 0.16.14+ 和 Fabric API 0.92.2+1.20.1 或更新的 1.20.1 版本。该目标由 Java 21 启动 Gradle，并使用 Java 17 工具链编译。

Minecraft 1.21.11 Fabric 需要 Java 21、Fabric Loader 0.19.5+ 和适用于 1.21.11 的 Fabric API。

Minecraft 26.1.2 Fabric 请在客户端和服务端使用 Java 25、Fabric Loader 0.19.5+ 和对应的 Fabric API（构建版本为 `0.155.5+26.1.2`）。从 `platforms/26.1.2-fabric` 执行 `./gradlew build` 即可构建。

代码按共用范围分层：`shared/` 全部目标共用，`layers/` 下按 Minecraft 版本或加载器
再分，`platforms/<目标名>/` 是目标专有。各目标的 Gradle、Java 版本可以不同，
由 CI 逐个构建。详见 [wiki → 从源码构建](../../wiki/Development)。

## 从源码构建

在目标自己的工程目录下跑，不是仓库根：

```bash
cd platforms/1.21.1-neoforge
./gradlew build      # 产物在 platforms/1.21.1-neoforge/build/libs/
./gradlew runClient  # 开发环境启动
```

映射使用 Mojang 官方名 + Parchment，其许可见
<https://github.com/NeoForged/NeoForm/blob/main/Mojang.md>。

## 许可

[MIT](LICENSE)。

根目录的 `TEMPLATE_LICENSE.txt` 是另一回事：那是 NeoForged 给 MDK 模板文件的 MIT 声明，
按其署名要求保留，与本模组自身的许可无关。
