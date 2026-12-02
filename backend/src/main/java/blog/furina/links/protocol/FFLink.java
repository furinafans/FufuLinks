package blog.furina.links.protocol;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Map;
import java.util.Set;

/** 与数据库记录独立的公共友链数据。 */
public record FFLink(
        @NotBlank @Size(max = 100) @Pattern(regexp = "(?sU).*\\S.*", message = "不能仅包含空白字符") String name,
        @NotBlank @Size(max = 2048) @Pattern(regexp = "https?://\\S+") String url,
        @NotBlank @Size(max = 2048) @Pattern(regexp = "https?://\\S+") String avatar,
        @NotBlank @Size(max = 300) @Pattern(regexp = "(?sU).*\\S.*", message = "不能仅包含空白字符") String description,
        @JsonInclude(JsonInclude.Include.NON_NULL) String category) {

    private static final Set<String> FIELDS = Set.of("name", "url", "avatar", "description", "category");

    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    public static FFLink fromJson(Map<String, Object> fields) {
        // 使用原始 JSON 值区分字段缺省、显式 null 和可被转换成字符串的数字。
        if (!FIELDS.containsAll(fields.keySet()) || fields.values().stream().anyMatch(value -> !(value instanceof String))) {
            throw new IllegalArgumentException("FFLink only accepts its declared string fields");
        }
        return new FFLink((String) fields.get("name"), (String) fields.get("url"),
                (String) fields.get("avatar"), (String) fields.get("description"), (String) fields.get("category"));
    }
}
