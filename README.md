# MiniPlay Toolkit

迷你世界存档工具：用 Root 或 Shizuku 读写
`/storage/emulated/0/Android/data/com.minitech.miniworld.<后缀>/files/miniplay/data/`，
扫描 `w<地图id>` 目录、解析 `.r` 区块存档、投放内置 Lua 脚本。

界面用 Miuix 0.9.5-rc02，顶部栏和底部导航是真实的液体玻璃（AndroidLiquidGlass 2.0.2 的
`drawBackdrop` 管线：vibrancy + blur + lens 折射），不是半透明色块模拟。

## 功能

| 页 | 内容 |
| --- | --- |
| 状态 | Root / Shizuku 授权状态卡，一键检测、请求 Shizuku 授权 |
| 文件 | 浏览 `miniplay/data`，进入子目录、导出到 Download、删除 |
| 地图 | 扫描 `data/w<地图id>`，显示大小、`.r` 数量、插件目录、描述文件 |
| 地图详情 | 主 `.r` 的页数 / 区块数 / 记录数 / 压缩分布，32×32 区块热图，文件构成 |
| 脚本 | 把 assets 里的 Lua 脚本投放到目标目录 |
| 设置 | 通道偏好（自动 / 仅 Root / 仅 Shizuku）、数据目录、版本信息 |

地图详情里的「参数语义」卡片把 `.r` 的格式参数写进了界面：页大小 4096、第 0 页
32×32 区块索引、记录头 `payload_size + flags`、flags 高 4 位压缩类型（2 引擎 / 3 zstd）、
低 28 位解压后大小、记录长度 300..200000。

## 权限

两种通道，行为一致：

- **Root**：`su -c <cmd>`
- **Shizuku**：`Shizuku.newProcess(["sh","-c",cmd])`，以 shell 身份读写 `Android/data`

`Android/data` 在 Android 11+ 对普通应用不可见，必须有其中一个通道。

## 构建

需要 JDK 21 和 Android SDK Platform 37.2。

```bash
./gradlew :app:assembleDebug     # 调试包
./gradlew :app:assembleRelease   # R8 压缩 + 资源收缩
```

CI 在 GitHub Actions 的 `ubuntu-latest` 上同时跑 debug 和 release，产物在 run 页面的
Artifacts 里。

体积优化：release 开启 `isMinifyEnabled` + `isShrinkResources`，ProGuard 只保留 Shizuku
的 AIDL 表面。

## 结构

```
app/src/main/kotlin/dev/miniplay/toolkit/
├── MainActivity.kt          根主题 + Shizuku 授权入口
├── ToolkitApp.kt            录制层 / 玻璃层 / 五页签导航
├── ToolkitState.kt          通道、实例、当前目录、文件列表
├── core/
│   ├── Shell.kt             root / Shizuku 统一执行与文件读写
│   ├── MiniWorld.kt         com.minitech.miniworld.* 实例与目录操作
│   └── MapScanner.kt        w<id> 目录扫描 + .r 结构解析
└── ui/
    ├── Glass.kt             液体玻璃 Modifier
    ├── HomeScreen.kt
    ├── FilesScreen.kt
    ├── MapScreen.kt
    ├── ScriptsScreen.kt
    └── SettingsScreen.kt
```

## 许可证

Apache License 2.0，见 [LICENSE](LICENSE)。第三方组件见 [THIRD-PARTY-NOTICES.md](THIRD-PARTY-NOTICES.md)。
