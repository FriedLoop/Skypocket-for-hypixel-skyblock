package dev.skypocket.i18n;

import dev.skypocket.config.ConfigManager;
import dev.skypocket.config.ModConfig;
import net.minecraft.client.Minecraft;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Minimal runtime i18n. UI strings are written as Chinese literals (which double
 * as the lookup key); {@link #tr(String)} returns the English translation when the
 * current language is English, otherwise the Chinese original.
 */
public final class Localization {

    private static final dev.skypocket.SkyPocketLog LOGGER =
            dev.skypocket.SkyPocketLog.of("i18n");

    private static final Map<String, String> EN = new HashMap<>();

    static {
        // category tabs
        EN.put("快捷访问", "QUICK ACCESS");
        EN.put("玩法", "ACTIVITIES");
        EN.put("通用", "GENERAL");
        EN.put("可见性", "Visibility");
        EN.put("实用工具", "Utilities");
        EN.put("此模块为 SkyBlock 模块", "This is a SkyBlock module.");
        EN.put("此模块正在开发中", "This module is under development.");
        EN.put("此模块属于{category}分类", "This module belongs to the {category} category.");
        EN.put("实体发光或碰撞箱显示", "Entity glow or hitbox display");
        EN.put("移动辅助", "Movement assistance");
        EN.put("事件提醒", "Event notifications");
        EN.put("模块卡片上功能标签的文字和边框", "Text and outlines of functional tags on module cards");
        EN.put("渲染", "Render");
        EN.put("界面", "HUD");
        // skyblock sub-categories
        EN.put("地牢", "Dungeons");
        EN.put("挖矿", "Mining");
        EN.put("农耕", "Farming");
        EN.put("战斗", "Combat");
        EN.put("钓鱼", "Fishing");
        EN.put("事件", "Events");
        EN.put("钓鱼热点覆盖层", "Fishing Hotspot Overlay");
        EN.put("无底圆柱（侧面）", "Bottomless Cylinder (Side)");
        EN.put("实心圆", "Filled Circle");
        EN.put("空心圆", "Hollow Circle");
        EN.put("钓鱼速度", "Fishing Speed");
        EN.put("海洋生物几率", "Sea Creature Chance");
        EN.put("双重上钩几率", "Double Hook Chance");
        EN.put("奖杯几率", "Trophy Chance");
        EN.put("宝藏几率", "Treasure Chance");
        EN.put("未知类型", "Unknown Type");
        EN.put("高度", "Height");
        EN.put("显示距离", "Render Distance");
        // mining ability reminder
        EN.put("挖矿技能提醒", "Mining Ability Reminder");
        EN.put("挖矿破坏预测", "Mining Break Prediction");
        EN.put("冷却显示", "Cooldown Display");
        EN.put("倒计时功能需要 /widgets 中的 Pickaxe Ability widget 为开启状态",
                "The countdown requires the Pickaxe Ability widget to be enabled in /widgets");
        EN.put("打开 /widgets", "Open /widgets");
        // action rows: left label and right button caption
        EN.put("矿物强度识别", "Block Identification");
        EN.put("重置", "Reset");
        EN.put("条位置", "Bar Positions");
        EN.put("颜色设置", "Color Settings");
        EN.put("恢复默认", "Reset to Defaults");
        EN.put("切换至紧凑卡片布局", "Switch to compact cards");
        EN.put("切换至标准卡片布局", "Switch to standard cards");
        EN.put("默认值", "Default");
        EN.put("空文本", "Empty");
        EN.put("Shift + 右键恢复默认值", "Shift + Right-click to reset");
        EN.put("调整面板打开和关闭的动画时长。设置为 0 时，同时关闭页面切换、侧栏移动和平滑滚动动画。",
                "Adjusts the panel opening and closing duration. Set to 0 to also disable page transitions, sidebar movement and smooth scrolling.");
        EN.put("恢复默认值", "Reset to Defaults");
        EN.put("已恢复默认值", "Defaults restored");
        EN.put("保留模块开关和 HUD 位置", "Keeps the module switch and HUD positions");
        EN.put("再次点击确认恢复本页", "Click again to reset this page");
        EN.put("再次点击确认（含共享雷达外观）", "Click again to reset shared radar too");
        EN.put("未能完整恢复，请检查日志", "Reset incomplete. Check logs");
        EN.put("没有找到匹配结果", "No matching results");
        EN.put("点击此处清空搜索", "Click to clear search");
        EN.put("已启用", "Enabled");
        EN.put("暂无已启用模块", "No enabled modules");
        EN.put("启用模块后将在此显示", "Modules you enable will appear here");
        EN.put("暂无使用记录", "No recent modules");
        EN.put("打开模块设置后将在此显示", "Open a module’s settings to add it here");
        EN.put("在 CurseForge 上查看 SkyPocket", "View SkyPocket on CurseForge");
        EN.put("在 Modrinth 上查看 SkyPocket", "View SkyPocket on Modrinth");
        EN.put("在 GitHub 上查看 SkyPocket", "View SkyPocket on GitHub");
        EN.put("搜索模块和设置（Ctrl+F）", "Search modules and settings (Ctrl+F)");
        EN.put("最近使用", "Recent");
        EN.put("没有找到匹配的模块", "No matching modules");
        EN.put("请清空搜索或切换分类", "Clear the search or change category");
        EN.put("打开", "Open");
        EN.put("最佳字体预设", "Best Font Preset");
        EN.put("2x 平滑字体", "2x Smooth Font");
        EN.put("原生字体", "Native Font");
        EN.put("应用", "Apply");
        EN.put("恢复", "Restore");
    EN.put("抗锯齿", "Anti-Aliasing");
    EN.put("画面调色", "Color Grading");
    EN.put("预设", "Preset");
    EN.put("套用预设", "Apply Preset");
    EN.put("曝光", "Exposure");
    EN.put("对比度", "Contrast");
    EN.put("饱和度", "Saturation");
    EN.put("伽马", "Gamma");
    EN.put("黑位", "Lift");
    EN.put("色温", "Temperature");
    EN.put("暗角", "Vignette");
    EN.put("锐化", "Sharpen");
    EN.put("动态模糊", "Motion Blur");
    EN.put("调试：显示速度", "Debug: Show Velocity");
    EN.put("曝光", "Exposure");
    EN.put("最大半径", "Max Radius");
    EN.put("仅相机旋转", "Camera Rotation Only");
    EN.put("泛光", "Bloom");
    EN.put("阈值", "Threshold");
    EN.put("半径", "Radius");
    EN.put("玩家数值显示", "Player Stats");
    EN.put("关闭", "Close");
    EN.put("启用", "Enabled");
    EN.put("找不到设置模块", "Settings module not found");
    EN.put("切换到现代风格", "Switch to Modern Style");
    EN.put("切换到经典风格", "Switch to Classic Style");
    EN.put("法力不足时闪烁", "Blink When Mana Low");
    EN.put("生命数值", "Health Readout");
    EN.put("法力数值", "Mana Readout");
    EN.put("生命数值大小", "Health Readout Size");
    EN.put("法力数值大小", "Mana Readout Size");
    EN.put("原版 HUD", "Vanilla HUD");
    EN.put("隐藏原版元素，避免和本模块重复绘制",
            "Hide vanilla elements so they do not draw twice with this module");
    EN.put("风格", "Style");
    EN.put("经典", "Classic");
    EN.put("现代", "Modern");
    EN.put("经典沿用原版图标，现代改用条；切换后只显示对应风格的设置",
            "Classic keeps the vanilla icons, modern uses bars; only the matching settings show");
    EN.put("经典风格", "Classic Style");
    EN.put("原版图标 + 精确数值；两行文字的位置在「HUD 位置调整」页里拖",
            "Vanilla icons plus exact numbers; drag the two rows in the HUD position editor");
    EN.put("现代风格 · 条", "Modern Style · Bars");
    EN.put("位置在「HUD 位置调整」页里逐条拖拽与缩放，这里只管粗细与开关",
            "Each bar is dragged and sized in the HUD position editor; these rows only switch them");
    EN.put("本模块会自己画血量，留着会两层叠在一起", "The custom health display overlaps the vanilla hearts.");
    EN.put("饥饿那一行被法力占用", "Mana uses the space normally occupied by the hunger bar.");
    EN.put("它会正好落在法力的第二行上", "The vanilla air bubbles overlap the second row of mana.");
    EN.put("它和本模块的布局不冲突，所以默认留着", "The armor bar fits this layout and stays visible by default.");
    EN.put("只隐藏绘制：数值仍然在读取，显示照常更新",
            "Drawing only: the values keep updating");
    EN.put("剩余不足两格时按原版节奏闪烁", "Blinks at the vanilla rate when fewer than two slots remain.");
    EN.put("20 格图标表达不了一个点；这里给出精确值与吸收量",
            "Shows exact health and absorption values alongside the icons.");
    EN.put("精确值与溢出法力", "Shows exact mana and overflow mana values.");
    EN.put("六条共用，保证一组条的粗细一致", "Shared by all six, so they read as a set");
    EN.put("吸收血量作为第二层叠在它上面", "Absorption is drawn as a second layer over it");
    EN.put("高级", "Advanced");
    EN.put("重置条位置与恢复默认颜色", "Reset bar positions and restore the default colors");
    EN.put("重置条位置", "Reset Bar Positions");
    EN.put("恢复默认颜色", "Reset Colors");
    EN.put("颜色", "Colors");
    EN.put("现代风格的条与经典风格的数值文字共用同一套",
            "Shared by the modern bars and the classic readouts");
    EN.put("文字行", "Text Rows");
    EN.put("仅经典风格；现代风格的条已经直接显示这些数值",
            "Classic only; the modern bars already display these values");
    EN.put("防御 / 速度 / 活力：两套风格下都显示，位置同样在「HUD 位置调整」页里拖",
            "Defense / speed / vitality: shown in both styles, positioned in the HUD editor");
    EN.put("隐藏原版生命条", "Hide Vanilla Hearts");
    EN.put("隐藏原版饥饿条", "Hide Vanilla Hunger");
    EN.put("隐藏原版空气泡", "Hide Vanilla Air Bubbles");
    EN.put("隐藏原版盔甲条", "Hide Vanilla Armor");
    EN.put("动作栏",
            "Action Bar");
    EN.put("本模块接管了哪个数值，动作栏里对应的那一段就自动隐去；"
                    + "没接管的（净魂护甲、弓 T1-T3、秘密数）照常显示",
            "A stat this module draws is removed from the action bar; anything it does not "
                    + "replace (Soulflow armour, bow tiers, secrets) still shows");
    EN.put("条宽", "Bar Width");
    EN.put("条高", "Bar Height");
    EN.put("条间距", "Bar Spacing");
    EN.put("距底部", "Bottom Offset");
    EN.put("条上显示数值", "Show Values on Bars");
    EN.put("生命条", "Health Bar");
    EN.put("法力条", "Mana Bar");
    EN.put("防御条", "Defense Bar");
    EN.put("速度条", "Speed Bar");
    EN.put("活力条", "Vitality Bar");
    EN.put("空气条", "Air Bar");
    EN.put("生命条大小", "Health Bar Size");
    EN.put("法力条大小", "Mana Bar Size");
    EN.put("防御条大小", "Defense Bar Size");
    EN.put("速度条大小", "Speed Bar Size");
    EN.put("活力条大小", "Vitality Bar Size");
    EN.put("空气条大小", "Air Bar Size");
    EN.put("重置条位置", "Reset Bar Positions");
    EN.put("生命颜色", "Health Color");
    EN.put("吸收颜色", "Absorption Color");
    EN.put("法力颜色", "Mana Color");
    EN.put("溢出法力颜色", "Overflow Mana Color");
    EN.put("空气颜色", "Air Color");
    EN.put("防御颜色", "Defense Color");
    EN.put("速度颜色", "Speed Color");
    EN.put("活力颜色", "Vitality Color");
    EN.put("防御文字", "Defense Row");
    EN.put("速度文字", "Speed Row");
    EN.put("活力文字", "Vitality Row");
    EN.put("防御文字大小", "Defense Row Size");
    EN.put("速度文字大小", "Speed Row Size");
    EN.put("活力文字大小", "Vitality Row Size");
    EN.put("防御", "Defense");
    EN.put("速度", "Speed");
    EN.put("活力", "Vitality");
    EN.put("（暂无数据）", "(no data)");
    EN.put("强度", "Strength");
    EN.put("光影下也生效", "Also With Shaders");
    EN.put("开界面时跳过", "Skip With GUI Open");
    EN.put("挖矿委托", "Commissions");
    EN.put("隐藏已完成的委托", "Hide Completed");
    EN.put("未完成的置顶", "Pending First");
    EN.put("标题颜色", "Header Color");
    EN.put("未完成颜色", "Pending Color");
    EN.put("完成颜色", "Done Color");
        EN.put("方块轮廓", "Block Outline");
        EN.put("轮廓颜色", "Outline Color");
        EN.put("延后 Tick", "Assert Delay");
        EN.put("提示偏移(Tick)", "Alert Offset (ticks)");
        EN.put("重置破坏时长学习", "Reset Break-Time Learning");
        EN.put("重置矿物强度识别", "Reset Block Identification");
        EN.put("伤害飘字", "Damage Splash");
    EN.put("归属半径", "Attach radius");
    EN.put("合并窗口(毫秒)", "Merge window (ms)");
    EN.put("合并", "Compact");
    EN.put("大写格式化", "Uppercase formatting");
    EN.put("显示次数", "Show hit count");
    EN.put("显示时长(毫秒)", "Display time (ms)");
    EN.put("淡出(毫秒)", "Fade (ms)");
    EN.put("右侧偏移", "Right offset");
    EN.put("行高", "Row height");
    EN.put("聊天消息压缩", "Chat Compacting");
    EN.put("压缩窗口(秒)", "Compact window (s)");
    EN.put("调试信息", "Debug Info");

    EN.put("取整方式", "Rounding");
    EN.put("自动校准速度刻度", "Auto-calibrate speed");
    EN.put("相位对齐", "Tick phase alignment");
    EN.put("对准时刻", "Align to");
    EN.put("最小破坏 tick", "Min break ticks");
        EN.put("冷却倒计时", "Ability Cooldown");
        EN.put("技能提醒", "Ability Alert");
        EN.put("可用!", "available!");
        EN.put("技能名颜色", "Ability Name Color");
        EN.put("可用颜色", "Available Color");
        EN.put("冷却缩放", "Cooldown Scale");
        EN.put("提醒缩放", "Reminder Scale");
        EN.put("提醒音效", "Alert Sound");
        EN.put("声音", "Sounds");
        EN.put("管理本地自定义音效与界面声音", "Manage local sounds and interface audio");
        EN.put("界面交互音效", "Interface Sounds");
        EN.put("为 ClickGUI 操作添加声音反馈", "Play sounds for ClickGUI interactions");
        EN.put("界面音量", "Interface Volume");
        EN.put("打开界面", "Opening Feedback");
        EN.put("滑条反馈", "Slider Feedback");
        EN.put("滑条音效", "Slider Sound");
        EN.put("滑条音高", "Slider Pitch");
        EN.put("调整滑条时播放短促刻度音，最长 150 毫秒。手动试听可播放完整音频。",
                "Plays a short tick when adjusting sliders, up to 150 ms. Manual previews play the full sound.");
        EN.put("点击反馈", "Click Feedback");
        EN.put("点击音效", "Click Sound");
        EN.put("点击音高", "Click Pitch");
        EN.put("按钮、开关和有效导航时播放，最长 350 毫秒。手动试听可播放完整音频。",
                "Plays for buttons, toggles and navigation, up to 350 ms. Manual previews play the full sound.");
        EN.put("打开音效", "Opening Sound");
        EN.put("打开音高", "Opening Pitch");
        EN.put("只影响界面交互音效及其试听，不影响模块提醒。", "Controls interface sounds and their previews. Module alerts keep their own volume.");
        EN.put("打开 ClickGUI 时播放一次，最长 1.5 秒。手动试听可播放完整音频。", "Plays once when ClickGUI opens, for up to 1.5 seconds. Manual previews play the full sound.");
        EN.put("界面或游戏音量已静音", "Interface or game audio is muted");
        EN.put("自定义音效库", "Custom Sound Library");
        EN.put("管理", "Manage");
        EN.put("个音效", "sounds");
        EN.put("暂无自定义音效", "No custom sounds yet");
        EN.put("点击导入或打开目录添加 MP3", "Import an MP3 or open the sound folder");
        EN.put("仅支持 MP3 · 最大 16 MiB · 最长 30 秒", "MP3 only · Up to 16 MiB · Up to 30 seconds");
        EN.put("试听音效 · 音量 50% · 音高 1.00", "Preview · Volume 50% · Pitch 1.00");
        EN.put("游戏音量已静音", "Game audio is muted");
        EN.put("读取失败", "Read failed");
        EN.put("1 个音效", "1 sound");
        EN.put("搜索音效…", "Search sounds…");
        EN.put("试听音效", "Preview sound");
        EN.put("停止试听", "Stop preview");
        EN.put("加载中，点击取消", "Loading, click to cancel");
        EN.put("模块或游戏音量已静音", "Module or game audio is muted");
        EN.put("音频通道繁忙", "Audio channels busy");
        EN.put("音效不可用", "Sound unavailable");
        EN.put("声音引擎未启动播放", "Sound engine did not start playback");
        EN.put("试听准备超时", "Preview timed out");
        EN.put("试听失败，请检查音频文件", "Preview failed, check the file");
        EN.put("SkyPocket 内置音效", "SkyPocket Built-in Sounds");
        EN.put("星屑 · 打开界面", "Stardust · Menu Open");
        EN.put("轻叩 · 点击", "Soft Tap · Button Click");
        EN.put("星芒 · 滑条", "Star Glint · Slider Tick");
        EN.put("双星 · 聊天提及", "Twin Stars · Chat Mention");
        EN.put("三响 · 技能就绪", "Triple Chime · Mining Ready");
        EN.put("碎光 · 破坏预测", "Shattered Light · Block Break");
        EN.put("浮泡 · 传奇海怪", "Bubble · Sea Creature");
        EN.put("拔刃 · 匕首切换", "Blade · Dagger Switch");
        EN.put("急令 · 火柱", "Urgent Signal · Pillar Alert");
        EN.put("焰涌 · 火坑", "Ember · Fire Pit");
        EN.put("自定义音效", "Custom Sounds");
        EN.put("Minecraft 原生音效", "Minecraft Sounds");
        EN.put("模组音效", "Mod Sounds");
        EN.put("未找到匹配的音效", "No matching sounds");
        EN.put("音效缺失", "Missing sound");
        EN.put("读取中…", "Loading…");
        EN.put("无法读取音效目录", "Sound folder unavailable");
        EN.put("音量", "Volume");
        EN.put("音高", "Pitch");
        EN.put("搜索", "Search");
        EN.put("动画时长", "Animation Duration");
        EN.put("缓动曲线", "Easing");
        EN.put("面板渲染缓存", "Panel Render Cache");
    EN.put("面板缓存统计", "Panel Cache Stats");
    EN.put("调试日志", "Debug Logging");
    EN.put("字体实验", "Font Experiments");
    EN.put("实验：整数 advance", "Exp: Integer Advance");
    EN.put("实验：原点定位", "Exp: Origin Placement");
    EN.put("实验：Hinting", "Exp: Hinting");
    EN.put("实验：字重", "Exp: Weight");
    EN.put("实验：光栅倍率", "Exp: Raster Scale");
    EN.put("实验：线性字体采样", "Exp: Linear Font Sampling");
    EN.put("实验：自研字形图集", "Exp: Custom Glyph Atlas");
    EN.put("实验：覆盖率 Gamma", "Exp: Coverage Gamma");
    EN.put("实验：应用最佳预设", "Exp: Apply Best Preset");
    EN.put("实验：应用 2x 平滑", "Exp: Apply 2x Smooth");
    EN.put("实验：恢复原生字体", "Exp: Restore Native Font");
    EN.put("主题", "Theme");
    EN.put("删除主题 ", "Delete theme ");
    EN.put("删除", "Delete");
    EN.put("取消", "Cancel");
    EN.put("已删除 ", "Deleted ");
    EN.put("删除失败，内置主题不可删除", "Delete failed - built-in themes cannot be removed");
    EN.put("内置主题不能删除", "Built-in themes cannot be deleted");
    EN.put("已切换到 ", "Switched to ");
    EN.put("，未保存的改动已丢弃", " - unsaved changes discarded");
    EN.put("请输入名字", "Enter a name");
    EN.put("名字已存在", "That name already exists");
    EN.put("已还原未保存的改动", "Discarded unsaved changes");

    // Theme studio token help.
    EN.put("面板主体背景，透明度由“背景透明度”统一控制",
            "Panel body background; opacity is controlled by Background Opacity");
    EN.put("顶栏、底栏和标签页底色", "Top bar, footer and tab background");
    EN.put("侧栏背景，透明度由“背景透明度”统一控制", "Sidebar background, controlled by Background Opacity");
    EN.put("卡片和页面主体表面", "Card and page surfaces");
    EN.put("二级浮窗背景", "Popup background");
    EN.put("按钮、普通控件和列表行的底色", "Buttons, normal controls and list rows");
    EN.put("输入框、下拉框和搜索框", "Text fields, dropdowns and search boxes");
    EN.put("滑杆数值框与拾色器 HEX/RGBA 输入框", "Slider values and color picker HEX/RGBA fields");
    EN.put("主色填充：选中、开启、滑块和重点元素",
            "Primary fill: selection, enabled states, sliders and emphasis");
    EN.put("主色填充的 hover 状态", "Primary fill hover state");
    EN.put("主色背景上的文字和开关滑块", "Text and switch knobs on primary backgrounds");
    EN.put("主要文字", "Primary text");
    EN.put("说明文字和次级信息", "Descriptions and secondary text");
    EN.put("弱化文字、禁用文字和占位符", "Muted text, disabled text and placeholders");
    EN.put("开关开启时的轨道颜色", "Switch track when on");
    EN.put("开关关闭时的轨道颜色", "Switch track when off");
    EN.put("每一行设置项的高度", "Height of each settings row");
    EN.put("行内控件的高度", "Height of controls inside a row");
    EN.put("标签距离行左侧的距离", "Label inset from the row's left edge");
    EN.put("滑条和下拉框的控件列宽度", "Width of the slider/dropdown control column");
    EN.put("设置卡片标题上方的间距", "Gap above a card title");
    EN.put("设置卡片标题行的高度", "Height of the card title row");
    EN.put("卡片和控件圆角半径", "Card and control corner radius");
    EN.put("卡片、面板与浮层外框的圆角半径",
            "Corner radius for cards, panels and popups");
    EN.put("按钮、输入框、下拉框和行高亮的圆角半径",
            "Corner radius for buttons, fields, dropdowns and row highlights");
    EN.put("开关轨道宽度", "Switch track width");
    EN.put("开关轨道高度", "Switch track height");
    EN.put("滑条轨道厚度", "Slider track thickness");
    EN.put("滑条圆点直径", "Slider knob diameter");

    // Module settings card headers and descriptions.
    EN.put("布局与动画", "Layout & Animation");
    EN.put("调整 ClickGUI 缩放和打开/关闭动画",
            "Adjust ClickGUI scale and open/close animation");
    EN.put("控制模块生效范围和界面语言",
            "Control module availability and interface language");
    EN.put("性能", "Performance");
    EN.put("控制面板渲染缓存", "Control panel render caching");
        EN.put("调整主题、毛玻璃、透明度与字体",
            "Adjust theme, blur, opacity and text shadows");
    EN.put("选择 HUD 文本使用的字体；切换后立即重新测量",
            "Choose the HUD text font; switching re-measures immediately");
    EN.put("HUD 使用 SkyPocket 字体", "HUD use SkyPocket font");
    EN.put("预览", "Preview");
    EN.put("实时预览准星形状与像素网格", "Live preview of the crosshair shape and pixel grid");
    EN.put("外观", "Appearance");
    EN.put("目标变色", "Target Tint");
    EN.put("行为", "Behavior");
    EN.put("显示", "Display");
    EN.put("提醒", "Alerts");
    EN.put("过滤", "Filter");
    EN.put("动作", "Actions");
    EN.put("位置与旋转", "Position & Rotation");
    EN.put("位置与大小", "Position & Size");
    EN.put("校准与调试", "Calibration & Debug");
    EN.put("显示风格", "Display Style");
    EN.put("原版元素", "Vanilla Elements");
    EN.put("经典文字行", "Classic Text Rows");
    EN.put("经典布局", "Classic Layout");
    EN.put("现代条", "Modern Bars");
    EN.put("重置与恢复", "Reset & Restore");
    EN.put("控制伤害飘字的合并、归属与显示次数",
            "Control damage splash merging, attribution and count display");
    EN.put("调整方块轮廓、提示偏移与提醒音效",
            "Adjust the block outline, cue offset and alert sound");
    EN.put("调整描边颜色、厚度与方块面填充",
            "Adjust outline color, thickness and block-face fill");
    EN.put("设置提及音效、文本与 ID 匹配长度",
            "Set the mention sound, text and ID match length");
    EN.put("设置重复聊天消息的合并窗口", "Set the merge window for repeated chat messages");
    EN.put("调整技能名与可用颜色、缩放和提醒音效",
            "Adjust ability name/available colors, scale and alert sound");
    EN.put("调整委托列表的排序、缩放与颜色",
            "Adjust commission ordering, scale and colors");
    EN.put("调整玩家发光的颜色", "Adjust the player glow color");
    EN.put("调整末影龙发光的颜色", "Adjust the ender dragon glow color");
    EN.put("设置隐藏附近玩家的范围", "Set the range for hiding nearby players");
    EN.put("调整碰撞箱颜色、线宽和视线",
            "Adjust hitbox color, line width and line of sight");
    EN.put("选择要显示碰撞箱的实体类型",
            "Choose which entity types show hitboxes");
    EN.put("控制碰撞箱的显示距离", "Control the hitbox display distance");
    EN.put("样式", "Style");
    EN.put("调整热点样式、颜色、高度、线宽与显示距离",
            "Adjust hotspot style, colors, height, line width and range");
    EN.put("调整热点类型颜色、高度、线宽与显示距离",
            "Adjust hotspot colors, height, line width and range");
    EN.put("设置提示框的滚动方式与灵敏度",
            "Set tooltip scrolling behaviour and sensitivity");
    EN.put("调整手持物品的大小", "Adjust the held item size");
    EN.put("控制挥动、切换和挥砍速度",
            "Control swing, re-equip and swing speed");
    EN.put("调整第一人称手部的偏移与旋转",
            "Adjust first-person hand offset and rotation");
    EN.put("设置时间制式与时钟大小", "Set the time format and clock size");
    EN.put("调整世界天数文字大小", "Adjust the world day text size");
    EN.put("选择显示项目、大小与排版", "Choose displayed values, size and layout");
    EN.put("调整手持物品名的缩放与屏幕偏移",
            "Adjust held item name scale and screen offset");

    // Theme studio.
    EN.put("时间调整", "Time Changer");
    EN.put("天气调整", "Weather Changer");
    EN.put("固定时间", "Fixed Time");
    EN.put("固定客户端时钟，关闭后跟随世界时间", "Fix the client clock. Disable to follow world time.");
    EN.put("时段", "Time of Day");
    EN.put("日出", "Sunrise");
    EN.put("白天", "Day");
    EN.put("正午", "Noon");
    EN.put("日落", "Sunset");
    EN.put("夜晚", "Night");
    EN.put("午夜", "Midnight");
    EN.put("自定义", "Custom");
    EN.put("自定义时间（刻）", "Custom Time (Ticks)");
    EN.put("固定天气", "Fixed Weather");
    EN.put("本地雨声和水花同步变化，雨雪由群系决定", "Local rain sounds and splashes follow this setting. The biome determines rain or snow.");
    EN.put("天气", "Weather");
    EN.put("晴天", "Clear");
    EN.put("降雨", "Rain");
    EN.put("雷暴", "Thunderstorm");
    EN.put("主题工作室", "Theme Studio");
    EN.put("内置主题", "Built-in");
    EN.put("自定义主题", "Custom");
    EN.put("内置主题只读，点 + 创建可编辑副本", "Read-only. Use + to create an editable copy.");
    EN.put("主题名称已存在", "Theme name already exists");
    EN.put("玩家数值", "Player stats");
    EN.put("重载", "Reload");
    EN.put("保存", "Save");
    EN.put("还原", "Restore");
    EN.put("导出", "Export");
    EN.put("颜色", "Colors");
    EN.put("度量", "Metrics");
    EN.put("按钮", "Buttons");
    EN.put("开关", "Switches");
    EN.put("滑块 / 输入", "Sliders / Fields");
    EN.put("列表 / 卡片", "Lists / Cards");
    EN.put("文字层级", "Text");
    EN.put("常态", "Normal");
    EN.put("悬停", "Hover");
    EN.put("强调", "Accent");
    EN.put("禁用", "Disabled");
    EN.put("悬停行", "Hovered row");
    EN.put("当前行", "Current row");
    EN.put("模块卡片", "Module card");
    EN.put("主要文字", "Primary");
    EN.put("次要文字", "Secondary");
    EN.put("弱化文字", "Muted");
    EN.put("拖拽取色 / 输入 HEX", "Drag, or type HEX");
    EN.put("新建", "New");
    EN.put("已加载 ", "Loaded ");
    EN.put("已重载 ", "Reloaded ");
    EN.put("已保存到 ", "Saved to ");
    EN.put("保存失败，见日志", "Save failed - see log");
    EN.put("新建失败，见日志", "Create failed - see log");
    EN.put("已新建 ", "Created ");
    EN.put("新主题名字", "New theme name");
    EN.put("名字", "Name");
    EN.put("回车确认 / ESC 取消", "Enter to confirm / ESC to cancel");
    EN.put("点击左列颜色项打开拾色器", "Pick a color on the left to open the picker");
    EN.put("调试", "Debug");
    // Floating card in the HUD position editor.
    EN.put("当前: ", "Selected: ");
    EN.put("位置 X=%d Y=%d", "Position X=%d Y=%d");
    EN.put("尺寸 %d×%d  缩放 %.2f", "Size %d×%d  Scale %.2f");
    EN.put("缩放 %.2f", "Scale %.2f");
    // Two rows, not one: the card's width is measured from its widest row, so a single long hint line
    // made it wider than necessary. Keep these keys and the strings in HudPositionEditorScreen#panelRows
    // in step - changing one without the other is what left these two rows in Chinese.
    EN.put("拖动移动 · 把手改尺寸", "Drag to move · handles to resize");
    EN.put("方向键微调 · 滚轮缩放", "Arrows to nudge · Scroll to scale");
        // modules
        EN.put("自定义准星", "Crosshair");
        EN.put("方块描边", "Block Outline");
        EN.put("第三人称穿墙", "Third-Person No-Clip");
        EN.put("受伤镜头不抖动", "No Hurt Cam");
        EN.put("聊天提及提醒", "Chat Mention Alert");
        EN.put("内置提示音", "Ding");
        EN.put("自定义检索文本", "Custom Search Text");
    EN.put("自定义提醒文本", "Custom Alert Text");
    EN.put("在此输入文本", "Type your text here");
        EN.put("ID 检索长度", "ID Match Length");
        EN.put("选择音频文件", "Select Audio File");
        EN.put("删除自定义音效", "Delete custom sound");
        EN.put("永久删除此音效？", "Permanently delete this sound?");
        EN.put("所有引用此文件的模块将显示音效缺失。", "All modules using this file will show it as missing.");
        EN.put("删除失败，请检查文件和权限", "Cannot delete sound. Check file permissions.");
        EN.put("文件已变化，请刷新后再删除", "File changed. Refresh before deleting.");
        EN.put("正在处理删除…", "Processing deletion…");
        EN.put("清空音效搜索", "Clear search");
        EN.put("导入 MP3 音效", "Import MP3 sound");
        EN.put("刷新自定义音效", "Refresh custom sounds");
        EN.put("正在导入音效…", "Importing sound…");
        EN.put("正在刷新音效…", "Refreshing sounds…");
        EN.put("已刷新，自定义音效数量", "Custom sounds after refresh");
        EN.put("已导入音效", "Imported");
        EN.put("已替换音效", "Replaced");
        EN.put("该音效已在音效库中", "Sound already in library");
        EN.put("已有音效正在导入", "Another import is in progress");
        EN.put("已存在同名音效", "Sound already exists");
        EN.put("替换会影响所有使用此音效的模块。", "Replacing affects every module using this sound.");
        EN.put("保留两份", "Keep both");
        EN.put("替换", "Replace");
        EN.put("目标文件已变化，请重新导入", "Destination changed. Import again.");
        EN.put("无法打开音效目录", "Could not open sound folder");
        EN.put("导入完成，但无法定位音效，请刷新", "Imported. Refresh to locate the sound.");
        EN.put("无法打开文件选择器，可手动将 MP3 放入音效目录", "Could not open the file picker. You can copy MP3 files into the sound folder.");
        EN.put("找不到所选文件", "Selected file not found.");
        EN.put("请选择 MP3 文件", "Please select an MP3 file.");
        EN.put("文件名不可用，请重命名后重试", "Unsupported file name. Rename the file and try again.");
        EN.put("无法读取所选文件，请检查文件权限或链接", "Cannot read the selected file. Check its permissions or links.");
        EN.put("音频文件不能超过 16 MiB", "Audio file exceeds 16 MiB.");
        EN.put("音效时长不能超过 30 秒", "Sound exceeds 30 seconds.");
        EN.put("无法解码此音频，请检查 MP3 文件是否损坏", "Could not decode the MP3. Check the file for damage.");
        EN.put("无法写入音效目录，请检查权限和可用空间", "Could not write to the sound folder. Check permissions and free space.");
        EN.put("音效导入失败，请查看日志", "Sound import failed. Check the log.");
        EN.put("打开音效目录", "Open sound folder");
        EN.put("cache 查询缓存 · warm 预热已选文件 · flush 清空缓存",
                "cache Show cache stats · warm Preload selected files · flush Clear cache");
        EN.put("声音缓存统计", "Sound cache statistics");
        EN.put("没有需要预热的自定义音效", "No custom sounds to preload");
        EN.put("已安排预热 %d 个自定义音效", "Custom sounds queued for preloading: %d");
        EN.put("预热完成 · 成功 %d · 失败 %d · 跳过 %d", "Preload complete · Ready %d · Failed %d · Skipped %d");
        EN.put("已清理声音缓存 · 移除 %d 项（%d B）· 取消 %d 个在途任务",
                "Sound cache cleared · Removed %d entries (%d B) · Cancelled %d pending jobs");
        EN.put("音频测试已停止", "Audio probe stopped");
        EN.put("音量为零，已跳过", "Zero volume, skipped");
        EN.put("未运行", "Idle");
        EN.put("(留空则用游戏ID)", "(empty = game ID)");
        EN.put("人物发光", "Player Glow");
        EN.put("掉落物发光", "Dropped Item Glow");
        EN.put("末影龙发光", "Ender Dragon Glow");
        EN.put("发光颜色", "Glow Color");
        EN.put("隐藏附近玩家", "Hide Nearby Players");
        EN.put("隐藏出生点玩家", "Hide Spawn Point Players");
        EN.put("隐藏 NPC 附近玩家", "Hide Players Near NPCs");
        EN.put("隐藏其他玩家礼物", "Hide Other Players' Presents");
        EN.put("出生点范围", "Spawn Point Radius");
        EN.put("NPC 附近范围", "NPC Radius");
        EN.put("隐藏站在 Hub 出生点的真实玩家", "Hide real players standing at the Hub spawn point");
        EN.put("隐藏站在 SkyBlock NPC 附近的真实玩家",
                "Hide real players standing near a SkyBlock NPC");
        EN.put("声音提醒", "Sound Alert");
        EN.put("关闭声音后仍显示中央警告", "The center warning remains visible when sound is off.");
        EN.put("传奇海怪警告", "Legendary Sea Creature Warning");
        EN.put("警告", "Warning");
        EN.put("警告颜色", "Warning Color");
        EN.put("显示时长", "Display Duration");
        EN.put("检测传奇/神话海怪刷新并显示中央警告",
                "Detect Legendary/Mythic sea creature spawns and show a centre warning");
        EN.put("传奇海怪出现!", "Legendary Sea Creature!");
        EN.put("钻头燃料条", "Drill Fuel Bar");
        EN.put("显示数字", "Show Number");
        // Slayer nametag
        EN.put("猎手名牌", "Slayer Nametag");
        EN.put("重绘 boss 头顶的名牌", "Redraw the boss's floating name");
        EN.put("隐藏原版名牌与倒计时", "Hide Vanilla Nametags");
        EN.put("关掉会和重绘后的文字叠在一起",
                "Leaving this on draws both the original text and the redrawn card");
        EN.put("同时隐藏原版的名字行和倒计时行；只隐藏已经成功重绘的那些，解析失败时保留原版，免得什么都看不到",
                "Hides both the vanilla name and countdown lines; only for bosses that were "
                        + "successfully redrawn, so a failed parse keeps the original visible");
        EN.put("显示血量", "Show Health");
        EN.put("其他玩家的 boss", "Other Players' Bosses");
        EN.put("默认也重绘别人的 boss", "Bosses belonging to others are redrawn by default");
        EN.put("解析其他玩家的 boss", "Redraw Other Players' Bosses");
        EN.put("重绘 boss 头顶的名牌；倒计时在最上面一行",
                "Redraw the boss's floating name; the countdown takes the top line");
        EN.put("显示计时", "Show Timer");
        EN.put("直接取服务器名牌上的倒计时，服务器卡顿时不会跑偏",
                "Read straight from the server's own countdown, so it does not drift when the server lags");
        EN.put("显示护盾层数", "Show Shield Hits");
        EN.put("只有 Voidgloom 会有，护盾开启时顶替倒计时那一行",
                "Voidgloom only; while the shield is up it takes the countdown's line");
        EN.put("行间距跟随缩放，不单独设置",
                "Line spacing follows the scale and is not set separately");
        EN.put("缩放", "Scale");
        EN.put("名字颜色", "Name Color");
        EN.put("血量颜色", "Health Color");
        EN.put("护盾层数颜色", "Shield Hits Color");
        EN.put("计时颜色", "Timer Color");
        EN.put("易伤颜色", "Vulnerable Color");
        EN.put("减伤颜色", "Protection Color");
        EN.put("阶段标记颜色", "Phase Marker Color");
        // Wolf slayer helper
        EN.put("关闭后只重绘已确认属于你的 Boss，归属未知时保留原版名牌",
                "When off, redraw only your confirmed bosses. Unknown owners keep vanilla labels.");
        EN.put("蜘蛛猎手帮手", "Spider Slayer Helper");
        EN.put("蜘蛛卵高亮", "Highlight Egg Sacs");
        EN.put("蜘蛛卵颜色", "Egg sac color");
        EN.put("半透明填充", "Translucent fill");
        EN.put("追踪蜘蛛本体", "Track spider boss");
        EN.put("追踪蜘蛛卵", "Track egg sacs");
        EN.put("归属不明时先用主色标出，配对后用互补色区分另一组", "Uncertain eggs use your color initially. After pairing, the other group uses its complement.");
        EN.put("追踪自己的蜘蛛猎手 Boss 和卵，外观与位置由所有猎手雷达共享", "Track your own spider boss and eggs. All Slayer radars share appearance and position.");
        EN.put("狼猎手帮手", "Wolf Slayer Helper");
        EN.put("召唤物", "Summons");
        EN.put("只对 Packmaster T5 生效；T1-T4 的召唤物结构不同",
                "Packmaster T5 only; the T1-T4 summons are built differently");
        EN.put("隐藏未被附身的召唤物", "Hide Unridden Summons");
        EN.put("本体附身的那只保留，另外三只隐藏；本体不再附身时四只全隐藏",
                "Keeps the summon the boss is riding and hides the other three; "
                        + "hides all four once it stops riding");
        EN.put("本体标记", "Boss Marker");
        EN.put("在 boss 碰撞箱上方画一个箭头", "Draws a chevron above the boss's hitbox");
        EN.put("显示标记", "Show Marker");
        EN.put("穿透方块显示，本体被附身隐藏时也能看到位置",
                "Drawn through blocks, so its position is still visible while the boss is hidden");
        EN.put("高度偏移", "Height Offset");
        EN.put("相对碰撞箱顶部，默认 +0.25 格",
                "From the top of the hitbox; 0.25 by default");
        EN.put("浮动幅度", "Bob Amount");
        EN.put("上下浮动的高度，0 关闭", "How far it drifts up and down; 0 disables the motion");
        EN.put("标记颜色", "Marker Color");
        EN.put("仅在 Sven 的倒计时行显示易伤状态",
                "Vulnerability appears only on Sven's countdown line.");
        // Enderman slayer helper
        EN.put("Quazii 零延迟激光预测", "Quazii zero-ping laser prediction");
        EN.put("隐藏 Quazii 原版激光", "Hide vanilla Quazii laser");
        EN.put("仅在预测面可见时隐藏已匹配的光束与粒子", "Hide only matched beams and particles while the prediction is visible");
        EN.put("按当前延迟预测自己 Quazii 的单向激光，免疫期间继续显示", "Predict your Quazii's single rotating beam, even while immune");
        EN.put("烈焰人猎手帮手", "Blaze Slayer Helper");
        EN.put("烈焰人战斗提示", "Blaze combat prompts");
        EN.put("缺少匕首", "Missing dagger");
        EN.put("切刀", "Switch");
        EN.put("切换模式", "Attune");
        EN.put("战斗提示自动居中", "Center combat prompts");
        EN.put("关闭后可在 HUD 编辑器中移动战斗提示", "Disable to move combat prompts in the HUD editor");
        EN.put("匕首提示", "Dagger helper");
        EN.put("切换武器提示", "Switch weapon");
        EN.put("切换模式提示", "Switch attunement");
        EN.put("匕首图标", "Dagger icon");
        EN.put("显示绑定按键", "Show bound keys");
        EN.put("剩余攻击次数", "Remaining hits");
        EN.put("八格次数条", "Eight hit segments");
        EN.put("正确时隐藏操作提示", "Hide controls when ready");
        EN.put("切换提示音", "Switch Alert");
        EN.put("切换音效", "Switch Sound");
        EN.put("切换音量", "Switch Volume");
        EN.put("切换音高", "Switch Pitch");
        EN.put("所需模式变化且需要切换武器或模式时播放。",
                "Plays when the required mode changes and you need to switch weapons or modes.");
        EN.put("攻击目标", "Attack target");
        EN.put("头顶指示标记", "Overhead marker");
        EN.put("标记显示武器模式", "Show attunement above target");
        EN.put("标记穿墙显示", "Show markers through walls");
        EN.put("目标标记颜色", "Target marker color");
        EN.put("误击免疫分身提醒", "Warn on attacking immune demon");
        EN.put("追踪本体及可攻击分身", "Track boss and vulnerable demon");
        EN.put("追踪免疫分身", "Track immune demon");
        EN.put("追踪火柱", "Track fire pillars");
        EN.put("火柱", "Fire Pillars");
        EN.put("火柱范围高亮", "Highlight pillar bounds");
        EN.put("火柱倒计时", "Pillar countdown");
        EN.put("火柱剩余次数", "Pillar hits remaining");
        EN.put("最后三秒提醒", "Last three seconds alert");
        EN.put("火柱提示音", "Pillar Alert");
        EN.put("火柱音效", "Pillar Sound");
        EN.put("火柱音量", "Pillar Volume");
        EN.put("火柱音高", "Pillar Pitch");
        EN.put("火柱进入最后三秒时播放一次，需要开启「最后三秒提醒」。",
                "Plays once in the last three seconds. Requires the final three-second warning.");
        EN.put("火柱颜色", "Pillar color");
        EN.put("火坑", "Fire Pits");
        EN.put("预测后续火坑", "Predict upcoming pits");
        EN.put("点燃倒计时", "Ignition countdown");
        EN.put("脚下危险提醒", "Warn when standing in a pit");
        EN.put("火坑提示音", "Fire Pit Alert");
        EN.put("火坑音效", "Fire Pit Sound");
        EN.put("火坑音量", "Fire Pit Volume");
        EN.put("火坑音高", "Fire Pit Pitch");
        EN.put("进入危险区域时播放一次，独立于脚下危险文字提醒。",
                "Plays once when entering danger, even if the on-screen fire pit warning is off.");
        EN.put("火坑预警颜色", "Pit warning color");
        EN.put("火坑危险颜色", "Pit danger color");
        EN.put("末影猎手帮手", "Enderman Slayer Helper");
        EN.put("Voidgloom 激光", "Voidgloom Laser");
        EN.put("隐藏其他玩家的 Boss 激光", "Hide other players' boss lasers");
        EN.put("隐藏其他玩家的激光", "Hide Other Players' Lasers");
        EN.put("通过 Boss 名牌上的玩家名判断归属；自己的激光保持可见",
                "Uses the player name on the boss nametag to decide ownership; "
                        + "your own lasers stay visible");
        EN.put("零延迟激光预测", "Zero-Ping Laser Prediction");
        EN.put("对其他玩家的 Voidgloom 生效", "Affect Other Players' Voidgloom");
        EN.put("被隐藏的其他玩家激光不会绘制预测面",
                "Prediction planes are not drawn for other players' lasers hidden by the module");
        EN.put("隐藏原版激光粒子", "Hide Vanilla Laser Particles");
        EN.put("隐藏已绘制预测面的 Guardian 原版光束与气泡粒子",
                "Hide the vanilla Guardian beam and bubble particles for lasers that have prediction planes");
        EN.put("预测面颜色", "Prediction Plane Color");
        EN.put("按当前延迟预测 Voidgloom 激光的真实旋转位置",
                "Predict the true rotation of Voidgloom lasers using current latency");
        EN.put("追踪 Nukekubi 头颅", "Track Nukekubi Heads");
        EN.put("仅追踪可唯一匹配到自己 Voidgloom 的头颅",
                "Track heads only when your Voidgloom is the only matching boss");
        EN.put("追踪 Yang Glyph", "Track Yang Glyph");
        EN.put("Yang Glyph 投掷提示", "Yang Glyph Alert");
        EN.put("自己的 Voidgloom 扔出信标时显示 HUD 提示，无需开启雷达",
                "Show a HUD alert when your Voidgloom throws a beacon, even with the radar off");
        EN.put("Boss 雷达", "Boss Radar");
        EN.put("自动居中", "Auto Center");
        EN.put("将雷达固定在屏幕中央；关闭后可手动摆放位置",
                "Keeps the radar at the center of the screen; turn off to position it manually");
        EN.put("显示自己的 Voidgloom 方位，外观与位置由所有猎手雷达共享",
                "Shows your Voidgloom. All Slayer radars share appearance and position.");
        EN.put("仅追踪自己的 T1–T5 狼猎手 Boss 本体，外观与位置由所有猎手雷达共享",
                "Tracks only your T1–T5 wolf boss. All Slayer radars share appearance and position.");
        EN.put("轨道半径", "Track Radius");
        EN.put("圆弧线宽", "Arc Width");
        EN.put("三角形与圆弧间距", "Triangle Gap");
        EN.put("三角形大小", "Triangle Size");
        EN.put("头像大小", "Head Size");
        EN.put("头像与三角形间距", "Head Gap");
        EN.put("绿色距离上限", "Green Distance");
        EN.put("黄色距离", "Yellow Distance");
        EN.put("红色距离下限", "Red Distance");
        EN.put("近距颜色", "Near Color");
        EN.put("中距颜色", "Mid Color");
        EN.put("远距颜色", "Far Color");
        EN.put("手持钻头时显示燃料条，使用现有条形纹理",
                "Show the fuel bar while holding a drill using the shared bar artwork");
        EN.put("手持钻头时显示当前/最大燃料",
                "Show current/max fuel while holding a drill");
        EN.put("燃料条颜色", "Fuel Bar Color");
        EN.put("宽度", "Width");
        EN.put("雷瓶显示", "Thunder Bottle Display");
        EN.put("物品拾取记录", "Item Pickup Log");
        EN.put("显示最近拾取或失去的物品及数量",
                "Show recently picked up or lost items and their amounts");
        EN.put("显示背包中的雷瓶、风暴瓶或飓风瓶充能",
                "Show the charge of a Thunder, Storm or Hurricane bottle in the inventory");
        EN.put("技能进度显示", "Skill Progress Display");
        EN.put("显示最近获得经验的技能、当前 XP 和下一级需求，图标使用原版物品",
                "Show the most recently gained skill, current XP and next-level requirement");
        EN.put("仅显示百分比", "Percentage Only");
        EN.put("文字颜色", "Text Color");
        EN.put("隐藏落地箭矢", "Hide Landed Arrows");
        EN.put("隐藏插体箭矢", "Hide Stuck Arrows");
        EN.put("隐藏草", "Hide Grass");
        EN.put("隐藏范围", "What to Hide");
        EN.put("选择要跳过绘制的植物，只影响本地画面",
                "Choose which plants are skipped; local rendering only");
        EN.put("草", "Grass");
        EN.put("蕨", "Ferns");
        EN.put("干草", "Dry Grass");
        EN.put("灌木", "Bushes");
        EN.put("范围", "Range");
        EN.put("物品模型", "Item Model");
        EN.put("滚动提示框", "Scrollable Tooltips");
        EN.put("始终可滚动", "Always Scrollable");
        EN.put("滚动灵敏度", "Scroll Sensitivity");
        EN.put("时钟", "Clock");
        EN.put("切换疾跑", "Toggle Sprint");
        // common
        EN.put("开", "ON");
        EN.put("关", "OFF");
        EN.put("完成", "Done");
        EN.put("设置", "Settings");
        EN.put("无设置", "No Settings");
        EN.put("HUD 位置调整", "HUD Positions");
        EN.put("选择 HUD 元素", "Choose HUD element");
        EN.put("HUD 调整", "Edit HUD");
        EN.put("HUD 未显示", "HUD not visible");
        EN.put("此处的雷达外观由所有猎手模块共享", "All Slayer helpers share these radar appearance settings.");
        EN.put("位置已锁定（自动居中）", "Position locked (Auto Center)");
        EN.put("滚轮或把手调整缩放", "Scroll or drag the handle to scale");
        EN.put("右键打开设置 · ESC 退出", "Right-click for settings · ESC to exit");
        EN.put("已开启自动居中，请先关闭自动居中再调整 HUD 位置。",
                "Auto Center is enabled. Disable it before moving this HUD element.");
        EN.put("返回", "Back");
        EN.put("全部", "All");
        EN.put("搜索...", "Search...");
        EN.put("语言", "Language");
    EN.put("跟随系统", "System");
    EN.put("中文", "Chinese");
        // crosshair
        EN.put("描边", "Stroke");
        EN.put("描边宽度", "Stroke Width");
        EN.put("像素大小", "Pixel Size");
        EN.put("缩放", "Scale");
    EN.put("手持物品名", "Held Item Name");
    EN.put("物品名", "Item Name");
    EN.put("水平偏移", "Horizontal Offset");
    EN.put("垂直偏移", "Vertical Offset");
        EN.put("准星颜色", "Crosshair Color");
        EN.put("目标变色设置", "Target Colors");
        // block outline
        EN.put("描边-红", "Edge-R");
        EN.put("描边-绿", "Edge-G");
        EN.put("描边-蓝", "Edge-B");
        EN.put("描边-透明度", "Edge-A");
        EN.put("描边厚度", "Thickness");
        EN.put("方块面调色", "Face Tint");
        EN.put("面-红", "Face-R");
        EN.put("面-绿", "Face-G");
        EN.put("面-蓝", "Face-B");
        EN.put("面-透明度", "Face-A");
        EN.put("描边颜色", "Edge Color");
        EN.put("面颜色", "Face Color");
        // hand item
        EN.put("物品大小", "Item Scale");
        EN.put("禁用挥动动画", "Disable Swing");
        EN.put("挥砍速度", "Swing Speed");
        EN.put("忽略急迫等效果", "Ignore Haste");
        EN.put("位置 X", "Offset X");
        EN.put("位置 Y", "Offset Y");
        EN.put("位置 Z", "Offset Z");
        EN.put("禁用切换动画", "Disable Reequip");
        EN.put("旋转 X", "Rotate X");
        EN.put("旋转 Y", "Rotate Y");
        EN.put("旋转 Z", "Rotate Z");
        // clock
        EN.put("24 小时制", "24-Hour Clock");
        EN.put("时钟大小", "Clock Scale");
        EN.put("位置: X=%d, Y=%d", "Position: X=%d, Y=%d");
        // color picker
        EN.put("红", "Red");
        EN.put("绿", "Green");
        EN.put("蓝", "Blue");
        EN.put("透明度", "Alpha");
        // panel settings
        EN.put("快捷面板设置", "Panel Settings");
        EN.put("面板设置", "Panel Settings");
        EN.put("功能", "Modules");
        EN.put("ClickGUI 缩放", "ClickGUI Scale");
        EN.put("背景透明度", "Background Opacity");

        EN.put("SkyBlock 模块仅在 SkyBlock 生效", "SkyBlock Modules Only in SkyBlock");
        EN.put("毛玻璃效果", "Blur");
        EN.put("毛玻璃强度", "Blur Strength");
        EN.put("拖动面板标题栏可自定义位置", "Drag the title bar to move");
        // entity colors
        EN.put("准星目标变色", "Crosshair Target Colors");
        EN.put("准星外观", "Crosshair Appearance");
    EN.put("瞄准目标变色", "Tint On Target");
    EN.put("后处理", "Post-Processing");
        EN.put("友好", "Friendly");
        EN.put("中立", "Neutral");
        EN.put("敌对", "Hostile");
        EN.put("箱子", "Container");
        EN.put("友好颜色", "Friendly Color");
        EN.put("中立颜色", "Neutral Color");
        EN.put("敌对颜色", "Hostile Color");
        EN.put("箱子颜色", "Container Color");
        // fps/tps/ping + hitbox
        EN.put("拖动调整位置，方向键微调（每次 1px），滚轮/滑块调整大小",
                "Drag to move, arrow keys nudge (1px), scroll/slider to resize");
        EN.put("大小", "Scale");
        EN.put("颜色", "Color");
        EN.put("世界天数", "World Day");
        EN.put("第 %d 天", "Day %d");
        EN.put("碰撞箱", "Hitbox");
        EN.put("碰撞箱设置", "Hitbox Settings");
        EN.put("玩家", "Players");
        EN.put("箭矢", "Projectiles");
        EN.put("敌对生物", "Hostile Mobs");
        EN.put("中立生物", "Neutral Mobs");
        EN.put("其他", "Others");
        EN.put("实体视线", "Look Ray");
        EN.put("视线颜色", "Look Ray Color");
        EN.put("视线长度", "Look Ray Length");
        EN.put("线宽", "Line Width");
        EN.put("竖向排版", "Vertical Layout");
    EN.put("横向排版", "Horizontal Layout");
    EN.put("排版", "Layout");
        EN.put("切换到横向排版", "Switch to Horizontal");
        EN.put("切换到竖向排版", "Switch to Vertical");
        EN.put("不限距离", "Unlimited Range");
        EN.put("调整此卡片的选项", "Adjust the options on this card");
        EN.put("调整本模块的主要选项", "Adjust the module's main options");
        EN.put("调整准星线条、颜色、像素大小与缩放", "Tune crosshair lines, colors, pixel size and scale");
        EN.put("按目标类型切换准星颜色", "Tint the crosshair by target type");
        EN.put("平滑边缘，并按强度调整锐化", "Smooth edges and sharpen by strength");
        EN.put("移动视角时加入方向性模糊", "Add directional blur when moving the camera");
        EN.put("调整画面亮度、对比度、饱和度与色调", "Adjust brightness, contrast, saturation and tint");
        EN.put("让高亮区域产生柔和光晕", "Add a soft glow around bright areas");
        EN.put("调试信息与高级显示选项", "Debug information and advanced display options");
        EN.put("字体与渲染调试选项", "Font and rendering experiments");
        EN.put("主题、日志与面板缓存调试选项", "Theme, log and panel cache debug options");
        EN.put("选择 HUD 文本使用的字体；切换后立即重新测量",
                "Choose the font HUD text is drawn in; switching re-measures immediately");
        EN.put("字体栅格、字重与渲染实验", "Font raster, weight and rendering experiments");
        EN.put("控制伤害飘字的显示时长、淡出与排版", "Control damage popup lifetime, fade and layout");

        // ---- crosshair presets ----
        EN.put("中心点", "Dot");
        EN.put("空心圆环", "Ring");
        EN.put("断开十字", "Split cross");
        EN.put("菱形", "Diamond");
        EN.put("T 形", "T shape");
        EN.put("四角框", "Corners");
        EN.put("撤销", "Undo");
        EN.put("重做", "Redo");
        EN.put("清空", "Clear");
        EN.put("深色", "Dark");
        EN.put("浅色", "Light");
        EN.put("棋盘", "Grid");
        EN.put("我的", "Mine");
        EN.put("内置", "Built-in");
        EN.put("保存更改", "Save changes");
        EN.put("另存为", "Save as");
        EN.put("未保存", "Unsaved");
        EN.put("已修改", "Modified");
        EN.put("另存为即可创建预设", "Use Save as to create a preset");
        EN.put("右键管理预设", "Right-click to manage");
        EN.put("应用预设", "Apply preset");
        EN.put("另存为副本", "Duplicate");
        EN.put("创建副本", "Create copy");
        EN.put("已复制", "Copied");
        EN.put("预设无法读取", "Cannot read this preset");
        EN.put("重命名", "Rename");
        EN.put("已重命名", "Renamed");
        EN.put("确认删除", "Delete");
        EN.put("确认覆盖", "Overwrite");
        EN.put("名称无效，请检查字符和长度", "Invalid name or length");
        EN.put("已有同名预设，请换一个名称", "Name taken. Choose another.");
        EN.put("操作失败，请检查文件和权限", "Check files and permissions");
        EN.put("预设名", "Preset name");
        EN.put("保存预设", "Save preset");
        EN.put("载入预设", "Load preset");
        EN.put("删除预设", "Delete preset");
        EN.put("内置预设不可删除", "Built-in presets cannot be deleted");
        EN.put("请输入预设名", "Enter a preset name");
        EN.put("内置预设不可覆盖", "Built-in presets cannot be overwritten");
        EN.put("已保存", "Saved");
        EN.put("保存失败，见日志", "Save failed, see the log");
        EN.put("读取失败，见日志", "Load failed, see the log");
        EN.put("删除失败，见日志", "Delete failed, see the log");
        EN.put("预设与当前网格不兼容", "Preset grid does not match the current grid");
        EN.put("已载入", "Loaded");
        EN.put("请先选择预设", "Select a preset first");
        EN.put("已删除", "Deleted");
        EN.put("经典十字", "Classic cross");
        EN.put("空心方块", "Hollow square");
    EN.put("名称不能为空", "Name cannot be empty");
    EN.put("名称包含非法字符", "Name contains invalid characters");
    EN.put("另存为主题", "Save as theme");
    EN.put("名称", "Name");
    EN.put("确认", "Confirm");
    EN.put("已另存为 ", "Saved as ");
    EN.put("另存失败，见日志", "Save failed, see log");
    EN.put("内置主题不可删除", "Built-in themes cannot be deleted");
}

    private Localization() {
    }

    /** Keys already reported as untranslated, so a missing entry logs once instead of every frame. */
    private static final Set<String> MISSING = new HashSet<>();

    /** English search text is independent of the active UI language. */
    public static String english(String key) {
        return EN.getOrDefault(key, "");
    }

    public static boolean matches(String key, String lowerQuery) {
        if (key == null || key.isEmpty()) return false;
        return key.toLowerCase(java.util.Locale.ROOT).contains(lowerQuery)
                || EN.getOrDefault(key, "").toLowerCase(java.util.Locale.ROOT).contains(lowerQuery);
    }

    public static String tr(String zh) {
        if (zh == null || zh.isEmpty() || !hasCjk(zh)) {
            // Already-localized English (or a non-translatable token) must not be looked up again.
            return zh;
        }
        if (!isEnglish()) {
            return zh;
        }
        String en = EN.get(zh);
        if (en == null) {
            // Falling back to the key keeps the UI readable, but it also hides the omission - which is
            // exactly how two hint rows stayed Chinese while everything else followed the language.
            if (MISSING.add(zh)) {
                LOGGER.warn("missing English translation: {}", zh);
            }
            return zh;
        }
        return en;
    }

    /**
     * Drawing-boundary translation: UI text is localized even when a constructor forgot to call
     * {@link #tr}. Already-English text contains no CJK and returns immediately; explicit tr() calls
     * are therefore safe to double-pass.
     */
    public static String auto(String text) {
        if (text == null || text.isEmpty() || !hasCjk(text)) {
            return text;
        }
        if (!isEnglish()) {
            return text;
        }
        String en = EN.get(text);
        if (en == null) {
            if (MISSING.add(text)) {
                LOGGER.warn("missing English translation: {}", text);
            }
            return text;
        }
        return en;
    }

    private static boolean hasCjk(String text) {
        for (int i = 0; i < text.length(); ) {
            int cp = text.codePointAt(i);
            if ((cp >= 0x3400 && cp <= 0x9FFF) || (cp >= 0xF900 && cp <= 0xFAFF)) {
                return true;
            }
            i += Character.charCount(cp);
        }
        return false;
    }

    public static boolean isEnglish() {
        ModConfig cfg = ConfigManager.get();
        String lang = cfg.language;
        if (lang == null || "system".equals(lang)) {
            Minecraft mc = Minecraft.getInstance();
            // `Minecraft.options` is still null while `Minecraft.<init>` runs, and the client
            // initialiser is invoked from inside that constructor (`Hooks.startClient`). Anything the
            // initialiser translates eagerly - registering features does, because a HudSpec's label is
            // resolved when the spec is built - would therefore dereference a null `options` and take
            // the whole entrypoint down with it. The same window is already guarded for in
            // ClickGuiBlur, ThirdPersonCamera and EntityMixin.
            //
            // Falling back to "not English" is the answer that stays correct later: tr() then returns
            // the Chinese key untouched, which is exactly the form the panel expects to re-translate at
            // draw time (see HudPositionEditorScreen.label). Answering "English" here would bake
            // English labels into the specs on a Chinese client, and no later call could undo it
            // because tr() skips strings without CJK.
            if (mc == null || mc.options == null) {
                return false;
            }
            String code = mc.options.languageCode;
            return code == null || !code.startsWith("zh");
        }
        return "en_us".equals(lang);
    }

    /** Human-readable name of the currently selected language (shown in its own language). */
    public static String displayName() {
        return displayName(ConfigManager.get().language);
    }

    public static String displayName(String lang) {
        return switch (lang == null ? "system" : lang) {
            case "zh_cn" -> "中文";
            case "en_us" -> "English";
            default -> "跟随系统";
        };
    }

}
