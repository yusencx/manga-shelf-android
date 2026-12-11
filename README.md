# MangaShelf Android

桌面版 `manga-shelf` 的原生 Android 版本，使用 Kotlin + Jetpack Compose 重写。

## 功能

- 多书架 + 单本漫画，书架和单本都支持多层文件夹递归扫描；父文件夹含图片时也会继续扫描子文件夹
- 书架添加：SAF 选择根目录后自动展开；沿单目录链继续向下，2 个以上子文件夹的分支目录作为书架，链上的图片目录作为单本漫画
- 全部、每个书架和单本漫画列表都支持分页，每页本数可在设置中调整
- 分页条支持点击页码按钮跳转，点击“第 X / Y 页”可手动输入页码
- 分页条固定显示 7 个页码按钮，当前页高亮；窗口不含首页或尾页时自动补上
- 设置中可一键重置所有漫画的阅读进度
- 阅读器顶栏右侧有“下一本漫画”按钮，按当前列表顺序切换
- 启动时先读取本地扫描缓存，后台按文件夹修改时间增量检测新增、删除和改动
- 漫画文件夹内有 `metadata.json` 时，优先使用其中的 `漫画名` 作为显示标题
- 封面缩略图由 Coil 磁盘缓存持久化，重启后不重新生成
- SAF 文件夹导入，授予一次持久读取权限，不申请全盘存储权限
- 封面缩略图、搜索、按名称/更新时间/最近阅读排序、继续阅读
- 左右翻页 / 上下滚动，支持从左到右和从右到左；阅读器顶部切换的模式、方向、页面适应会写回设置并持久化
- 左右翻页在未放大时可滑动翻页，放大后单指拖动画面；支持双指缩放
- 单击画面顶部/底部附近显示工具栏，单击中心区域切换工具栏；左右翻页的点击区只占两侧 20%，边缘 10% 保留给系统返回手势
- 适应页面 / 适应宽度 / 适应高度，黑边 / 相邻页两种翻页样式
- 滚动模式缩放后保持画面水平居中
- 滚动模式放大后图片按宽度撑满，可左右拖动查看边缘，不会露出黑边
- 双指缩放 25%–200%，按翻页/滚动模式全局记忆
- 底部横向滚动条，点击或拖动跳转
- 上下渐变遮罩透明度可调，0% 完全透明
- 阅读进度按漫画保存，重新打开和重启应用后恢复；通过右上角“下一本”进入时从第 1 页开始
- 修复滚动模式打开长漫画时页码短暂乱跳，未记录进度时直接从第 1 页开始
- 附近页面预加载，高分辨率图片由 Coil 降采样到 2048px 宽；跳页时优先加载当前页，旧预载会自动取消

## 构建

> 发布仓库不包含 `.toolchain` 目录（JDK、Android SDK、Gradle，体积很大）。本地构建需要自备 JDK 17+、Android SDK Platform 37 / Build Tools、Gradle 9.6，并调整 `scripts/build-apk.ps1` 里的路径，或按脚本约定创建 `.toolchain` 目录。签名 release 还需要自己的 `keystore.properties` 和 keystore 文件。

项目内自带 JDK、Android SDK 和 Gradle，不修改系统和全局环境：

```text
.toolchain/
  jdk/
  android-sdk/
  gradle/
```

构建 debug：

```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\build-apk.ps1
```

构建签名 release：

```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\build-apk.ps1 -Mode release
```

APK 输出：

```text
app/build/outputs/apk/debug/app-debug.apk
app/build/outputs/apk/release/app-release.apk
```

安装到已连接设备：

```powershell
adb install -r app\build\outputs\apk\release\app-release.apk
```

## 签名

- 证书：`keystore/mangashelf-release.jks`，别名 `mangashelf`，RSA 4096 位，有效期 10000 天。
- 密码和路径：`keystore.properties`，已被 `.gitignore` 排除。
- 这两个文件必须一起备份。丢失后无法给同一个应用签名升级，只能换包名重新发布。
- debug 包和 release 包签名不同，安装 release 前需要先卸载 debug 版本，应用数据会清空。

## 已验证

在 API 36 x86_64 模拟器上实际走通：

1. 添加书架后递归扫描出 4 本；含图片的父文件夹不会被拆成多本。
2. 单本漫画选择父文件夹后递归导入 5 本，包含嵌套的 Bonus。
3. 一次勾选 ShelfA / ShelfB 两个子文件夹，侧栏同时出现两个书架。
4. 不同宽高比页面（800×1200、1600×900、800×2400、1200×600）在滚动模式下连续排列，无额外黑带。
5. 左右翻页、上下滚动、110% 缩放、相邻页样式、右侧翻页条、进度保存和应用重启恢复。
6. 渐变遮罩 0% 与 100% 设置持久化。
7. 每页 7 本时分页为 2 页，第一页 7 本、第二页 1 本；切换分类后回到第 1 页。
8. 设置中重置阅读进度后，继续阅读入口消失，`progress` 存储被清空。
9. 扫描缓存写入 `files/scan-cache.json`；新增 Comic09、删除 Comic08、给 Comic01 加页后重启，列表和缓存自动更新，未变化的漫画复用缓存。
10. 封面缩略图在重启后仍由磁盘缓存提供。
11. 漫画文件夹内有 `metadata.json` 时，卡片标题使用其中的 `漫画名`；没有该文件时继续使用文件夹名。

## 说明

- Android 没有右键和文件夹拖拽：书架菜单改为长按/更多按钮，批量导入改为选择父文件夹后递归导入。
- Android 的 SAF 一次只能选一个根目录；选中后在应用内勾选一个或多个子文件夹作为书架，可逐层进入。
- 单次选择只能选一个文件夹，但会递归扫描它下面所有层级。
- 目前提供签名 release APK；debug APK 仅用于调试。
- 图片通过 SAF 读取，卸载应用或清除数据后需要重新选择文件夹。
