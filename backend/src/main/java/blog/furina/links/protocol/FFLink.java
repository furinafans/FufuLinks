package blog.furina.links.protocol;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 与数据库记录独立的公共友链数据。 */
public record FFLink(
        @NotBlank @Size(max = 100) @Pattern(regexp = "(?sU).*\\S.*", message = "不能仅包含空白字符") String title,
        @NotBlank @Size(max = 2048) @Pattern(regexp = "https?://\\S+") String imgurl,
        @NotBlank @Size(max = 300) @Pattern(regexp = "(?sU).*\\S.*", message = "不能仅包含空白字符") String desc,
        @NotBlank @Size(max = 2048) @Pattern(regexp = "https?://\\S+") String siteurl,
        @JsonInclude(JsonInclude.Include.NON_EMPTY) @Size(max = 10) List<@NotBlank @Size(max = 48) String> tags) {

    private static final Set<String> FIELDS = Set.of("title", "imgurl", "desc", "siteurl", "tags");

    public FFLink {
        tags = tags == null ? List.of() : List.copyOf(tags);
    }

    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    public static FFLink fromJson(Map<String, Object> fields) {
        // 直接检查 JSON 字段类型，避免数字或显式 null 被隐式转换。
        if (!FIELDS.containsAll(fields.keySet()) || fields.entrySet().stream()
                .anyMatch(field -> !field.getKey().equals("tags") && !(field.getValue() instanceof String))) {
            throw new IllegalArgumentException("FFLink contains an unknown field or a non-string value");
        }
        return new FFLink((String) fields.get("title"), (String) fields.get("imgurl"),
                (String) fields.get("desc"), (String) fields.get("siteurl"), readTags(fields));
    }

    private static List<String> readTags(Map<String, Object> fields) {
        if (!fields.containsKey("tags")) {
            return List.of();
        }
        if (!(fields.get("tags") instanceof List<?> values)
                || values.stream().anyMatch(value -> !(value instanceof String))) {
            throw new IllegalArgumentException("FFLink tags must be an array of strings");
        }
        return values.stream().map(String.class::cast).toList();
    }
}
