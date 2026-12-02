package blog.furina.links.modules.review.ai;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.net.URI;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("fufulinks.ai")
public record AiReviewProperties(
        boolean enabled, boolean autoApprove, URI serviceUrl, String internalToken,
        @Min(1) @Max(3) int maxPages, @Min(1) @Max(30) int pageTimeoutSeconds,
        @Min(2) @Max(180) int taskTimeoutSeconds, @Min(1) @Max(8) int concurrency,
        @Min(0) @Max(3) int maxRetries, @Min(1) @Max(300) int submissionsPerMinute) {

    public AiReviewProperties {
        if (enabled && (internalToken == null || !internalToken.matches("[A-Za-z0-9._~-]{32,256}")
                || serviceUrl == null || serviceUrl.getHost() == null || serviceUrl.getRawUserInfo() != null
                || serviceUrl.getRawQuery() != null || serviceUrl.getRawFragment() != null
                || !"http".equals(serviceUrl.getScheme()) && !"https".equals(serviceUrl.getScheme())
                || serviceUrl.getRawPath() != null && !serviceUrl.getRawPath().isEmpty()
                        && !serviceUrl.getRawPath().equals("/"))) {
            throw new IllegalArgumentException("AI 审核需要服务根地址及至少 32 字符的内部令牌");
        }
    }
}
