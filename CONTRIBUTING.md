# 参与 SkyPocket 开发

报告问题或提出建议时，请从 [Issues](https://github.com/FriedLoop/Skypocket-for-hypixel-skyblock/issues/new/choose) 选择模板。提交日志或截图前请隐去个人信息。

## 本地构建

准备 JDK 25，使用仓库自带的 Gradle Wrapper。Windows 使用系统自带的 Windows PowerShell，Linux 和 macOS 需要安装 PowerShell 7，并确保可以运行 `pwsh`。

在仓库根目录执行与 CI 相同的两个构建任务。首次运行需要联网下载依赖。

| 平台 | 命令 |
| --- | --- |
| Windows PowerShell | `.\gradlew.bat :26.2-fabric:build :26.3-fabric:build --console=plain` |
| Linux / macOS | `./gradlew :26.2-fabric:build :26.3-fabric:build --console=plain` |

成品位于各版本的 `build/libs/`，带 `-sources.jar` 后缀的是源码包。

## 修改与验证

- [versions/mainProject](versions/mainProject) 指定主版本。只在 [主版本源码](versions/26.2-fabric/src) 修改代码和资源。保留 `versions/26.3-fabric/.gitkeep`，以便全新检出后 Gradle 能找到子项目。
- 跨版本差异参考 [共享构建脚本](build.gradle.kts) 和已有的 `//#if` 分支。依赖版本集中在 [gradle.properties](gradle.properties)。
- `dev.skypocket.mixin` 只放带 `@Mixin` 的类。解析动作栏时监听 `ALLOW_GAME`，避免读取其他模块改写后的内容。
- 在主版本的 `src/test/java` 添加回归测试。运行 `./gradlew :26.2-fabric:test --rerun :26.3-fabric:test --rerun --console=plain` 并确认目标用例出现 `PASSED`。Windows 请将命令开头换成 `.\gradlew.bat`。
- 提交前运行双版本构建。涉及渲染、输入或 Mixin 的改动，请说明在游戏中验证过的版本和场景，标明尚未覆盖的部分。

每个 PR 尽量聚焦一个问题。提交标题沿用仓库的 `fix:`、`feat:`、`docs:` 等前缀，简述改动目的。
