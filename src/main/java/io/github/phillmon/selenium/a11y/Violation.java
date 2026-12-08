package io.github.phillmon.selenium.a11y;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * One accessibility rule that failed, with the elements that failed it.
 *
 * @param ruleId      the axe rule id, such as color-contrast
 * @param impact      how badly it affects users
 * @param description what the rule checks
 * @param helpUrl     where to read how to fix it
 * @param targets     CSS selectors of the failing elements
 * @param tags        the rule's tags, such as wcag2aa
 */
public record Violation(String ruleId, Impact impact, String description, String helpUrl,
                        List<String> targets, List<String> tags) {

    @SuppressWarnings("unchecked")
    static List<Violation> listFrom(List<Object> raw) {
        List<Violation> result = new ArrayList<>();
        if (raw == null) {
            return result;
        }
        for (Object item : raw) {
            if (!(item instanceof Map<?, ?> map)) {
                continue;
            }
            List<String> targets = new ArrayList<>();
            Object nodes = map.get("nodes");
            if (nodes instanceof List<?> nodeList) {
                for (Object node : nodeList) {
                    if (node instanceof Map<?, ?> n && n.get("target") instanceof List<?> target) {
                        targets.add(String.join(" >>> ", target.stream().map(String::valueOf).toList()));
                    }
                }
            }
            List<String> tags = map.get("tags") instanceof List<?> t ? t.stream().map(String::valueOf).toList() : List.of();
            result.add(new Violation(String.valueOf(map.get("id")), Impact.from(map.get("impact")),
                    String.valueOf(map.get("help")), String.valueOf(map.get("helpUrl")),
                    List.copyOf(targets), List.copyOf(tags)));
        }
        return result;
    }

    @Override
    public String toString() {
        return "[" + impact + "] " + ruleId + ": " + description + " (" + targets.size() + " element(s): "
                + String.join(", ", targets.subList(0, Math.min(5, targets.size())))
                + (targets.size() > 5 ? ", ..." : "") + ") " + helpUrl;
    }
}
