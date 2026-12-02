package blog.furina.links.modules.link;

import blog.furina.links.protocol.FFLink;
import com.fasterxml.jackson.annotation.JsonCreator;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;
import java.util.HashMap;
import java.util.Map;

public record LinkSubmission(
        @Valid FFLink link,
        @Email(message = "邮箱格式无效") @Size(max = 254, message = "邮箱最多 254 个字符") String email) {

    public LinkSubmission {
        email = email == null || email.isBlank() ? null : email.strip();
    }

    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    public static LinkSubmission fromJson(Map<String, Object> fields) {
        // 申请和手动新增都接收扁平请求体，协议字段交由 FFLink 严格解析。
        var linkFields = new HashMap<>(fields);
        Object email = linkFields.remove("email");
        if (email != null && !(email instanceof String)) {
            throw new IllegalArgumentException("联系邮箱必须是字符串");
        }
        return new LinkSubmission(FFLink.fromJson(linkFields), (String) email);
    }
}
