package dev.skypocket.gui.setting;

import java.util.ArrayList;
import java.util.List;

/** Filter the original settings by HUD ownership, independently of labels or current visibility. */
public final class HudSettingsFilter {
    private HudSettingsFilter() {}

    public static List<Setting> forTarget(List<Setting> rows, String target) {
        if (target == null) return rows;
        List<Setting> out = new ArrayList<>();
        Header header = null;
        boolean headerHasRows = false;
        for (Setting row : rows) {
            if (row instanceof Header next) {
                // Keep standalone explanations, but prune empty sections.
                if (header != null && !headerHasRows) out.add(header);
                header = next.appliesTo(target) ? next : null;
                headerHasRows = false;
                continue;
            }
            headerHasRows = true;
            if (!row.appliesTo(target)) continue;
            Setting item = row;
            if (row instanceof GroupSetting group) {
                List<Setting> children = forTarget(group.children(), target);
                if (children.isEmpty() && !group.hasSwitch()) continue;
                if (!children.equals(group.children())) item = group.project(children);
            }
            if (header != null) {
                if (!(item instanceof GroupSetting)) out.add(header);
                header = null;
            }
            out.add(item);
        }
        if (header != null && !headerHasRows) out.add(header);
        return List.copyOf(out);
    }
}
