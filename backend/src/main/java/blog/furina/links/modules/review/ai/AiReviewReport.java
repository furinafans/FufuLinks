package blog.furina.links.modules.review.ai;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

public record AiReviewReport(
        long applicationId, @NotBlank @Size(max = 36) String taskId, @NotNull Decision decision,
        @NotBlank @Size(max = 500) String summary,
        @NotNull @Size(max = 3) List<@NotBlank @Size(max = 2048) String> visitedPages,
        @NotNull @Size(max = 8) List<@NotNull @Valid Finding> findings,
        @Size(max = 120) String model, @Size(max = 32) String rulesVersion,
        @Min(0) @Max(180000) int durationMs, boolean safetyChecksPassed, boolean samplingComplete) {

    public enum Decision { PASS, SUSPECTED, ERROR }

    public record Finding(
            @NotBlank @Size(max = 48) String type,
            @NotBlank @Size(max = 2048) String page,
            @NotBlank @Size(max = 350) String detail) {}

    public static AiReviewReport error(long applicationId, String taskId, String summary) {
        return new AiReviewReport(applicationId, taskId, Decision.ERROR, summary, List.of(), List.of(),
                null, null, 0, false, false);
    }

    public AiReviewReport suspected(String reason) {
        return new AiReviewReport(applicationId, taskId, Decision.SUSPECTED, reason, visitedPages,
                findings, model, rulesVersion, durationMs, safetyChecksPassed, samplingComplete);
    }
}
