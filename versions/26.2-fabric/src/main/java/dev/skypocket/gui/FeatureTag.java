package dev.skypocket.gui;

/** Optional capabilities, in card display order. The enum name is the stable search code. */
public enum FeatureTag {
    ESP("实体发光或碰撞箱显示"),
    MOV("移动辅助"),
    NTF("事件提醒");

    private final String label;

    FeatureTag(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    static boolean isCode(String word) {
        for (var tag : values()) if (tag.name().equalsIgnoreCase(word)) return true;
        return false;
    }
}
