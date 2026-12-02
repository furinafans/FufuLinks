package blog.furina.links.common;

import java.util.List;
import java.util.function.ToLongFunction;

public record Page<T>(List<T> items, Long nextCursor) {
    public static <T> Page<T> from(List<T> rows, int limit, ToLongFunction<T> id) {
        if (rows.size() <= limit) {
            return new Page<>(List.copyOf(rows), null);
        }
        // 多取一行可以判断还有下一页，无需总数查询。
        return new Page<>(List.copyOf(rows.subList(0, limit)), id.applyAsLong(rows.get(limit - 1)));
    }
}
