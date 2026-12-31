<p align="center">
  <img src="versions/26.2-fabric/src/main/resources/assets/skypocket/icon.png" width="96" alt="SkyPocket">
</p>

# SkyPocket

**简体中文** · [English](README_EN.md)

[![CurseForge](https://img.shields.io/badge/CurseForge-F16436?logo=curseforge&logoColor=white)](https://www.curseforge.com/minecraft/mc-mods/skypocket-for-hypixel-skyblock)
[![Downloads](https://img.shields.io/github/downloads/FriedLoop/Skypocket-for-hypixel-skyblock/total)](https://github.com/FriedLoop/Skypocket-for-hypixel-skyblock/releases)
[![Minecraft](https://img.shields.io/badge/Minecraft-26.2%20%7C%2026.3-507B39)](https://github.com/FriedLoop/Skypocket-for-hypixel-skyblock/releases)
[![Fabric](https://img.shields.io/badge/Loader-Fabric-6C5949)](https://fabricmc.net/use/installer/)

SkyPocket 是为 **Hypixel SkyBlock** 玩家开发的 Fabric 客户端模组。挖矿时，你可以在屏幕上查看委托进度和钻头燃料。钓鱼时，可以直接在水面上看到热点范围。打 Slayer 时，Boss 头顶会显示血量和倒计时。

你可以在同一个设置面板里搜索并开关各项功能，用 HUD 编辑器调整信息在屏幕上的位置。界面支持中文和英文，可自定义主题与配色。

在「设置 → 外观 → 主题」中选择内置或自定义主题。默认使用内置 Dark。内置 Dark 和 Light 只读，想改配色时，在「设置 → 调试 → 主题工作室」点 ＋ 创建副本。已有的同名 JSON 仍列在自定义主题中。

界面交互音效默认开启，音量为 50%。在「设置 → 声音」中可关闭或调整打开界面、点击和滑条音效。已有的界面音效设置会保留。

[CurseForge 下载](https://www.curseforge.com/minecraft/mc-mods/skypocket-for-hypixel-skyblock) · [GitHub Releases](https://github.com/FriedLoop/Skypocket-for-hypixel-skyblock/releases) · [功能一览](#功能一览) · [反馈问题](https://github.com/FriedLoop/Skypocket-for-hypixel-skyblock/issues)

## 安装与首次使用

1. 使用 **Java 25** 启动 Minecraft **26.2** 或 **26.3**，并为该版本安装 [Fabric Loader](https://fabricmc.net/use/installer/)。
2. 下载对应游戏版本的 [Fabric API](https://modrinth.com/mod/fabric-api)，再从 [CurseForge](https://www.curseforge.com/minecraft/mc-mods/skypocket-for-hypixel-skyblock) 或 [GitHub Releases](https://github.com/FriedLoop/Skypocket-for-hypixel-skyblock/releases) 下载 SkyPocket。把两个 JAR 放进当前游戏实例的 `mods` 文件夹。以 26.3 为例，选择文件名以 `skypocket-26.3-fabric-` 开头的文件，跳过 `-sources.jar` 源码包。
3. 进入游戏后，按 **右 Shift**（默认快捷键）或输入 `/skypocket` 打开设置面板。装有 [Mod Menu](https://modrinth.com/mod/modmenu) 时，也可以从模组列表进入设置。

### 调整 HUD

在模块页点 **HUD 调整** 直接定位已显示的元素。有多个元素时，先从列表中选一个。也可以从面板底栏打开 **HUD 位置调整**，拖动元素调整位置，用滚轮缩放选中的元素。

模块页按功能把开关、大小和颜色放在同一页。右键编辑器中的元素，只显示与它相关的设置。页底的 **恢复默认值** 在模块页恢复该模块的可重置选项，在右键弹窗中只恢复当前元素的相关选项。两处都会保留模块总开关和 HUD 位置。多个猎手模块共用雷达外观，修改或恢复这些选项会同时影响它们。

## 功能一览

### 挖矿

- **挖矿委托**可按需排序，手持钻头时可查看剩余燃料。
- **挖矿技能提醒**显示技能冷却倒计时。使用倒计时前，请在 SkyBlock 的 `/widgets` 菜单中开启 **Pickaxe Ability**。
- **挖矿破坏预测**通过方块轮廓和提示音提醒你何时切换目标，可调整提示时机。

### 钓鱼

- 在水面上标出钓鱼热点，自定义标记样式、颜色与显示距离。
- 传奇或神话海怪出现时，在屏幕中央显示警告。
- 在 HUD 上查看背包中 Thunder in a Bottle、Storm in a Bottle 或 Hurricane in a Bottle 的充能进度。

### Slayer 与战斗

- 在 Boss 名牌上查看血量和倒计时。Voidgloom Seraph 开启护盾时，名牌还会显示剩余护盾层数。
- 在狼猎手帮手中开启 Boss 雷达，查看自己 T1–T5 Boss 本体的方向和距离。狼、蜘蛛、末影和烈焰人猎手帮手共享雷达位置和外观。挑战 T5 时还可以用箭头标记本体、隐藏未被附身的召唤物。
- 蜘蛛猎手帮手用线框标出自己的 T5 蜘蛛卵。Boss 雷达可分别追踪蜘蛛本体和卵，两只 Boss 靠近时，可能属于你的歧义四卵组先用主色标出。两组相隔不超过 15 tick 时，即使实体 ID 不连续也能尝试配对。如果能确定自己参与但两组仍有歧义，主色标出推测属于你的组，互补色标出另一组。完全重合时只区分两组，颜色可能猜反。雷达只显示已确认的本地目标。
- 在末影猎手帮手中用雷达追踪 Yang Glyph 和 Nukekubi 头颅。还可单独开启 HUD 提醒，在自己的 Voidgloom 投掷信标时收到提示。
- 开启烈焰人猎手帮手后，准星下方会提示切刀和切换模式所需的按键，头顶箭头与雷达指向可攻击目标。还可追踪火柱倒计时、查看火坑范围和脚下预警。关闭战斗提示自动居中后，可在 HUD 编辑器中移动提示。
- 在烈焰人猎手帮手中开启 **Quazii 零延迟激光预测**，可按当前网络延迟显示单向旋转的预测面。Quazii 免疫时仍会追踪。默认保留原版激光，可单独关闭已匹配的原版光束和粒子。
- 合并伤害飘字，给 Ender Dragon 和玩家添加发光轮廓，或关闭受伤时的镜头抖动。

### 角色与物品

- 用经典图标或现代状态条显示生命、法力等数值，追踪技能进度。
- 查看最近获得和失去的物品及数量，按稀有度高亮地上的掉落物。
- 调整手持物品模型大小和物品名位置，滚动阅读超出屏幕的物品提示框。

### 视野、聊天与通用工具

- **减少遮挡**：可单独隐藏 Hub 出生点或 NPC 周围的玩家，也可隐藏草、箭矢和与自己无关的 Jerry 礼物。
- **画面**：自定义准星、方块描边、实体碰撞箱和后处理效果。
  - 在 16×16 网格中绘制准星，或从 8 款内置预设和自己的设计中选择。悬停卡片预览，左键应用，右键复制、重命名或删除。切换预设、绘制和清空都可以撤销。
  - 「另存为」创建新预设，「保存更改」确认后更新当前用户预设。目标变色对所有预设生效。
- **时间与天气**可在「渲染」中分别固定客户端时钟和天气。天空、月相、雨声与水花随设置变化，服务器时间和天气不变。
- **聊天**：合并重复消息，设置有人提及你时的提醒文字和提示音。
- **日常工具**：切换疾跑，显示 FPS、TPS、延迟、时钟和世界天数。

## 许可

Copyright (C) 2026 bitveil

SkyPocket 采用 GNU LGPL v3 或更高版本许可，详见 [LICENSE](LICENSE) 和 [LICENSE.GPL-3.0](LICENSE.GPL-3.0)。第三方组件的许可见 [THIRD-PARTY-NOTICES.md](THIRD-PARTY-NOTICES.md)。
