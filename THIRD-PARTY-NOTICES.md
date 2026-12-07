# Third-party notices

All libraries below are distributed under the Apache License 2.0.

| Library | Coordinates | Version | License |
| --- | --- | --- | --- |
| Miuix (ui, preference, icons, glass) | `top.yukonga.miuix.kmp:*` | 0.9.5-rc02 | Apache-2.0 |
| AndroidLiquidGlass (backdrop) | `io.github.kyant0:backdrop` | 2.0.2 | Apache-2.0 |
| Kyant Shapes | `io.github.kyant0:shapes` | 1.2.1 | Apache-2.0 |
| Shizuku API / Provider | `dev.rikka.shizuku:api`, `dev.rikka.shizuku:provider` | 13.1.5 | Apache-2.0 |
| AndroidX Activity Compose | `androidx.activity:activity-compose` | 1.13.0 | Apache-2.0 |
| Kotlin Coroutines | `org.jetbrains.kotlinx:kotlinx-coroutines-android` | 1.11.0 | Apache-2.0 |

## Miuix

- Repository: https://github.com/compose-miuix-ui/miuix
- Pinned reference: tag `v0.9.5-rc02`, commit `e636bd6c07f14d588fe084f0c3a5b57eafe20230`

## AndroidLiquidGlass

- Repository: https://github.com/Kyant0/AndroidLiquidGlass
- Provides the `drawBackdrop` liquid-glass pipeline used by `ui/Glass.kt`

## Shizuku

- Repository: https://github.com/RikkaApps/Shizuku-API
- Used as an alternative privileged shell backend

## Bundled Lua scripts

`app/src/main/assets/scripts/*.lua` originate from the local
`miniworld/文件相关/迷你世界脚本环境/pkg文件/escape` research directory on the
author's device. They are packaged as-is and not modified by this build.

## Format references

The `.r` container layout documented inside the app (page size, chunk index table,
record header, flags bit field) follows
`MiniWorld-Reverse-Engineering-main/docs/FORMATS.md` and `common/region.py`.
