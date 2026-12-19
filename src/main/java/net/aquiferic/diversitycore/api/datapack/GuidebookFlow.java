package net.aquiferic.diversitycore.api.datapack;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.aquiferic.diversitycore.api.datapack.GuidebookChapter.Page;

/** Physical page boundaries are independent of the source indices used to authorize actions. */
public final class GuidebookFlow {
    public record Part(int sourceIndex, Page page) {}

    private GuidebookFlow() {}

    public static List<List<Part>> paginate(GuidebookChapter.Entry entry) {
        var sheets = new ArrayList<List<Part>>();
        var current = new ArrayList<Part>();
        for (int i = 0; i < entry.pages().size(); ++i) {
            var page = entry.pages().get(i);
            if (page.type().equals("page_break")) {
                finish(sheets, current);
                continue;
            }
            int from = 0;
            for (int end = 0; end <= page.elements().size(); end++) {
                boolean last = end == page.elements().size();
                if (!last && !page.elements().get(end).type().equals("page_break")) continue;
                var portion = page.elements().subList(from, end);
                if (from == 0 && last) {
                    current.add(new Part(i, page));
                } else if (from == 0 && (!portion.isEmpty() || !page.type().equals("text") || !page.text().isEmpty()
                    || page.link().isPresent() || page.url().isPresent())) {
                    current.add(new Part(i, new Page(page.type(), page.text(), page.reference(), page.link(), page.url(),
                        page.ingredients(), page.result(), page.preview(), page.images(), page.resultCount(), page.data(), portion, page.station(), page.duration())));
                } else if (!portion.isEmpty()) {
                    current.add(new Part(i, new Page("text", "", Optional.empty(), Optional.empty(), Optional.empty(),
                        List.of(), Optional.empty(), Optional.empty(), List.of(), 1, Optional.empty(), portion)));
                }
                if (!last) finish(sheets, current);
                from = end + 1;
            }
        }
        finish(sheets, current);
        return sheets.isEmpty() ? List.of(List.of()) : List.copyOf(sheets);
    }

    private static void finish(List<List<Part>> sheets, List<Part> current) {
        if (!current.isEmpty()) {
            sheets.add(List.copyOf(current));
            current.clear();
        }
    }
}
