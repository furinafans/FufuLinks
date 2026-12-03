package blog.furina.links.modules.review.ai;

import blog.furina.links.common.ApiException;
import jakarta.annotation.PreDestroy;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.Validator;
import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

@Component
public class AiReviewClient {
    private final AiReviewProperties properties;
    private final ObjectMapper json;
    private final Validator validator;
    private final AiModelSettingsService settings;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    public AiReviewClient(AiReviewProperties properties, ObjectMapper json, Validator validator,
                          AiModelSettingsService settings) {
        this.properties = properties;
        this.json = json;
        this.validator = validator;
        this.settings = settings;
    }

    AiReviewReport review(AiReviewService.Work work) throws InterruptedException {
        try {
            var model = settings.forRevision(work.settingsRevision());
            if (model == null) return error(work, "AI 审核配置已更新");
            // 模型密钥只通过带鉴权的内部请求使用，申请表中的联系信息仍留在 Spring。
            var payload = new Request(work.applicationId(), work.taskId(), work.siteUrl(), properties.maxPages(),
                    properties.pageTimeoutSeconds(), properties.taskTimeoutSeconds(), model);
            var response = send("/internal/reviews", payload, properties.taskTimeoutSeconds() + 2L);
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

    ModelTest testModel(AiModelSettingsService.Model model) throws InterruptedException {
        HttpResponse<byte[]> response;
        ModelTest result;
        try {
            response = send("/internal/model-test", model, 15);
            result = response.statusCode() == 200 ? json.readValue(response.body(), ModelTest.class) : null;
        } catch (HttpTimeoutException exception) {
            throw new ApiException(HttpStatus.GATEWAY_TIMEOUT, "审核服务连接超时，请稍后再试");
        } catch (IOException | RuntimeException exception) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "审核服务无法连接或响应异常");
        }
        if (response.statusCode() == 429) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "审核服务当前繁忙，请稍后再试");
        }
        if (result == null || !validator.validate(result).isEmpty()) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "审核服务未返回有效的连通性测试结果");
        }
        return result;
    }

    private HttpResponse<byte[]> send(String path, Object payload, long timeoutSeconds)
            throws IOException, InterruptedException {
        var request = HttpRequest.newBuilder(properties.serviceUrl().resolve(path))
                .timeout(Duration.ofSeconds(timeoutSeconds))
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + properties.internalToken())
                .POST(HttpRequest.BodyPublishers.ofByteArray(json.writeValueAsBytes(payload)))
                .build();
        return http.send(request, HttpResponse.BodyHandlers.limiting(
                HttpResponse.BodyHandlers.ofByteArray(), 128 * 1024));
    }

    private static AiReviewReport error(AiReviewService.Work work, String reason) {
        return AiReviewReport.error(work.applicationId(), work.taskId(), reason);
    }

    @PreDestroy
    void close() {
        http.shutdownNow();
    }

    private record Request(long applicationId, String taskId, String siteUrl, int maxPages,
                           int pageTimeoutSeconds, int taskTimeoutSeconds, AiModelSettingsService.Model modelConfig) {}

    public record ModelTest(@NotNull Status status, @Min(0) @Max(15000) long durationMs) {
        public enum Status {
            OK, AUTH_FAILED, RATE_LIMITED, QUOTA_EXCEEDED, NOT_FOUND, INVALID_REQUEST,
            UNREACHABLE, INVALID_OUTPUT, TIMEOUT, UPSTREAM_ERROR
        }
    }
}
