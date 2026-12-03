package blog.furina.links.modules.review.ai;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.net.URI;
import java.nio.file.Path;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("fufulinks.ai")
public record AiReviewProperties(
        boolean autoApprove, URI serviceUrl, String internalToken, Path settingsKeyFile,
        @Min(1) @Max(3) int maxPages, @Min(1) @Max(30) int pageTimeoutSeconds,
        @Min(2) @Max(180) int taskTimeoutSeconds, @Min(1) @Max(8) int concurrency,
        @Min(0) @Max(3) int maxRetries, @Min(1) @Max(300) int submissionsPerMinute) {

    public boolean configured() {
        return internalToken != null && internalToken.matches("[A-Za-z0-9._~-]{32,256}")
                && serviceUrl != null && serviceUrl.getHost() != null && serviceUrl.getRawUserInfo() == null
                && serviceUrl.getRawQuery() == null && serviceUrl.getRawFragment() == null
                && ("http".equals(serviceUrl.getScheme()) || "https".equals(serviceUrl.getScheme()))
                && (serviceUrl.getRawPath().isEmpty() || serviceUrl.getRawPath().equals("/"));
    }
}
