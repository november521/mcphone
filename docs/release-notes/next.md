# MCphone v1.13.0

## 简体中文

### 新增

- 手机和平板现在都有应用开合动画。点按图标时，应用从原位展开，桌面同步缩小。退出时，窗口收回图标，桌面恢复原大小。
- 文件夹展开时，前四个应用从各自的预览格移出。从文件夹打开应用，中途返回可回到原来的文件夹和页码。完全打开后退出，应用会收回桌面的文件夹图标。
- 安装 FTB Teams 并加入队伍后，可在美西螈中查看队伍消息、发送文字和分享坐标。可在聊天设置或手机「设置 → App 管理器 → 美西螈」中关闭此功能。

### 改进

- 在动画中途返回，窗口会从当前位置平滑收回。改善了从屏幕边缘打开应用时的过渡。
- 优化桌面模糊效果，减少缩放时两侧的暗边。美西螈分帧准备聊天面板，减轻首次打开时的卡顿。

### 联机提示

- 使用 FTB 队聊时，请将客户端和服务端的 MCphone 一同更新至 1.13.0。服务端会核对发送时的队伍和成员权限，换队后不会将旧会话的消息转发到新队。

## English

### Added

- Apps now animate on both phones and tablets. An app expands from its icon as the home screen recedes. When you exit, the window shrinks back into the icon and the home screen returns to full size.
- The first four apps in a folder expand from their preview slots. Go back during launch to return to the same folder page. Once the app has fully opened, exiting returns it to the folder icon on the home screen.
- If you have FTB Teams installed and belong to a party, you can read party chat, send text and share coordinates in Axolotl. You can turn this off in chat settings or under Settings → App Manager → Axolotl.

### Improved

- Going back during launch now reverses the animation from its current position. Apps near the edges of the screen open more smoothly.
- Improved home screen blur to reduce dark edges during transitions. Axolotl prepares chat panels over several frames to reduce stutter on first open.

### Multiplayer

- To use FTB party chat, update MCphone to 1.13.0 on both the client and server. The server checks party membership and permissions before delivery so messages from a previous party chat do not go to your new party.
