# 下一版本

## 简体中文

### 升级前请留意

- 便携末影箱已从 MCphone 主模组移出。要保留旧存档里的图标位置和快捷键，请在首次打开存档前装好支持末影箱的「MCphone：模块工坊」。目前仅在 1.21.1 NeoForge 和 Fabric 上验证过这项接管。
- 只装主模组时，便携入口会消失，原版末影箱中的物品和购买记录都会保留。已购买的玩家后续装好兼容的模块工坊后，可免费重装末影箱应用并重新摆放图标。
- [Forge 1.20.1] 联机协议已从 13 升至 14，请同时更新客户端和服务端。

### 新增

- 支持 Minecraft 1.21.11 的 NeoForge 和 Fabric。两者均需 Java 21。NeoForge 需要 21.11.48 或更新的 21.11 版本，Fabric 需要 Fabric Loader 0.19.5 或更高版本和对应的 Fabric API。
- 书城会自动收录基于 Modonomicon 的手册，包括新血魔法的《命血手札》和神秘学的《魔灵全典》。搜索“命血宝典”也能找到《命血手札》。
- 书城可直接打开黑暗工艺的《黑暗起源》，无需手持原书。
- 附属开发接口升级至 API 8。新增 PortableAppAccess，供附属核对便携应用归属、购买记录和设备携带状态。

### 修复

- [1.21.11、26.1.2 NeoForge] 修复壁纸目录中已有 PNG 图片时，游戏可能启动失败的问题。
- 从手机或平板的书城打开 Modonomicon 手册后，点击多方块投影按钮会直接回到游戏世界。正常按 Esc 退出手册仍会回到原来的书架。
- [1.21.11 NeoForge / Fabric、26.1.2 NeoForge] 修复手机和平板配方无法加载的问题，合成材料和摆放方式不变。

## English

### Before updating

- The portable Ender Chest has moved out of the base mod. To keep its home screen position and shortcut, install a version of MCphone: Modular Workshop with Ender Chest support before opening an existing world. This handoff has been verified only on NeoForge and Fabric for Minecraft 1.21.1.
- With only the base mod installed, the portable app disappears. Your vanilla Ender Chest contents and purchase record are preserved. If you already purchased the app, you can reinstall it for free and place its icon again after adding a compatible version of Modular Workshop.
- [Forge 1.20.1] The network protocol has changed from 13 to 14. Update the client and server together.

### Added

- Added NeoForge and Fabric support for Minecraft 1.21.11. Both require Java 21. Use NeoForge 21.11.48 or later in the 21.11 series, or Fabric Loader 0.19.5 or later with the matching Fabric API.
- The bookstore now discovers Modonomicon guides automatically, including Neo Vitae’s Scriptura Vitae and Occultism’s Dictionary of Spirits. Searching for “命血宝典” also finds Scriptura Vitae.
- You can open EvilCraft’s Origins of Darkness directly from the bookstore without holding the book.
- API 8 adds PortableAppAccess for add-ons to check the app provider, purchase history and whether a player is carrying a device.

### Fixed

- [NeoForge 1.21.11 and 26.1.2] Fixed a startup failure when the wallpapers folder already contained PNG images.
- Using a multiblock preview button in a Modonomicon guide opened from a phone or tablet now takes you directly back to the world. Closing the guide normally with Esc still returns you to the same bookshelf.
- [1.21.11 NeoForge / Fabric, 26.1.2 NeoForge] Fixed phone and tablet recipes failing to load. Ingredients and crafting patterns are unchanged.
