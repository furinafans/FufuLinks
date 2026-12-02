package blog.furina.links.modules.review.ai;

import jakarta.annotation.PreDestroy;
import jakarta.validation.Validator;
import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

@Component
public class AiReviewClient {
    private final AiReviewProperties properties;
    private final ObjectMapper json;
    private final Validator validator;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    public AiReviewClient(AiReviewProperties properties, ObjectMapper json, Validator validator) {
        this.properties = properties;
        this.json = json;
        this.validator = validator;
    }

    AiReviewReport review(AiReviewService.Work work) throws InterruptedException {
        // 审核服务只接收任务标识、站点地址和预算，申请中的联系信息不会离开 Spring。
        var payload = new Request(work.applicationId(), work.taskId(), work.siteUrl(), properties.maxPages(),
                properties.pageTimeoutSeconds(), properties.taskTimeoutSeconds());
        var request = HttpRequest.newBuilder(properties.serviceUrl().resolve("/internal/reviews"))
                .timeout(Duration.ofSeconds(properties.taskTimeoutSeconds() + 2L))
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + properties.internalToken())
                .POST(HttpRequest.BodyPublishers.ofByteArray(json.writeValueAsBytes(payload)))
                .build();
        try {
            var response = http.send(request, HttpResponse.BodyHandlers.limiting(
                    HttpResponse.BodyHandlers.ofByteArray(), 128 * 1024));
            if (response.statusCode() != 200) {
                return error(work, "审核服务暂不可用（HTTP " + response.statusCode() + "）");
            }
            var report = json.readValue(response.body(), AiReviewReport.class);
            if (report == null || !validator.validate(report).isEmpty()
                    || report.applicationId() != work.applicationId() || !work.taskId().equals(report.taskId())) {
                return error(work, "审核响应格式或任务标识无效");
            }
            return report;
        } catch (IOException | RuntimeException exception) {
            // 内部服务响应和网络异常不写入日志，避免记录 URL 或模型原始内容。
            return error(work, "审核服务连接、响应或超时");
        }
    }

    private static AiReviewReport error(AiReviewService.Work work, String reason) {
        return AiReviewReport.error(work.applicationId(), work.taskId(), reason);
    }

    @PreDestroy
    void close() {
        http.shutdownNow();
    }

    private record Request(long applicationId, String taskId, String siteUrl, int maxPages,
                           int pageTimeoutSeconds, int taskTimeoutSeconds) {}
}
