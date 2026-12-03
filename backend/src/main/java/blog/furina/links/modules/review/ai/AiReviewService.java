package blog.furina.links.modules.review.ai;

import blog.furina.links.common.ApiException;
import blog.furina.links.common.HttpUrls;
import blog.furina.links.modules.application.ApplicationMapper;
import blog.furina.links.modules.application.ApplicationStatus;
import blog.furina.links.modules.review.ReviewService;
import java.net.URI;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

@Service
public class AiReviewService {
    private final AiReviewProperties properties;
    private final ApplicationMapper applications;
    private final AiReviewMapper tasks;
    private final ReviewService reviews;
    private final ObjectMapper json;
    private final AiModelSettingsService settings;

    public AiReviewService(AiReviewProperties properties, ApplicationMapper applications, AiReviewMapper tasks,
                           ReviewService reviews, ObjectMapper json, AiModelSettingsService settings) {
        this.properties = properties;
        this.applications = applications;
        this.tasks = tasks;
        this.reviews = reviews;
        this.json = json;
        this.settings = settings;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Work claim() {
        var policy = settings.policy();
        if (!properties.configured() || !policy.enabled()) return null;
        var applicationId = tasks.lockNextActive(false);
        if (applicationId == null) {
            applicationId = tasks.lockNextPending();
            if (applicationId == null) return null;
            enqueue(applicationId);
        }
        var application = applications.lockForReview(applicationId);
        var task = tasks.lockActive(applicationId);
        if (task.attempts() >= maximumAttempts()) {
            // 进程重启后，已到顶的过期租约直接进入人工复核。
            var report = AiReviewReport.error(applicationId, task.id(), "审核租约超时且重试次数已用尽");
            complete(task.id(), report, ApplicationStatus.AI_SUSPECTED);
            return null;
        }
        String lease = UUID.randomUUID().toString();
        tasks.start(task.id(), lease, properties.taskTimeoutSeconds() + 15);
        return new Work(applicationId, task.id(), lease, application.url(), policy.revision());
    }

    @Transactional
    public void finish(Work work, AiReviewReport report) {
        var application = applications.lockForReview(work.applicationId());
        if (application == null || application.status() != ApplicationStatus.AI_REVIEWING) return;
        var task = tasks.lockActive(work.applicationId());
        // 相同任务的重试也换租约。过期响应与人工处理后的响应都直接丢弃。
        if (task == null || !task.id().equals(work.taskId()) || !work.lease().equals(task.leaseToken())
                || !Boolean.TRUE.equals(task.leaseValid())) return;

        // 旧模型的审核结论不能跨越后台设置保存生效。
        var policy = settings.lockPolicy();
        if (!policy.enabled()) {
            cancelAndReturnToManual(work.applicationId());
            return;
        }
        if (work.settingsRevision() != policy.revision()) {
            tasks.requeueAfterSettingsChange(task.id());
            return;
        }
        if (report.decision() == AiReviewReport.Decision.ERROR && task.attempts() < maximumAttempts()) {
            tasks.retry(task.id(), json.writeValueAsString(report), 5 * task.attempts());
            return;
        }
        if (report.decision() == AiReviewReport.Decision.PASS && !passesChecks(work, report)) {
            report = report.suspected("安全检查或站内抽样证据不足，需要人工复核");
        }
        if (report.decision() == AiReviewReport.Decision.PASS && properties.autoApprove()) {
            reviews.approveFromAi(application, task.id(), report.summary());
            tasks.complete(task.id(), json.writeValueAsString(report));
        } else {
            // 影子模式的 PASS 回到待人工审核，历史报告阻止调度器再次领取。
            complete(task.id(), report, report.decision() == AiReviewReport.Decision.PASS
                    ? ApplicationStatus.PENDING : ApplicationStatus.AI_SUSPECTED);
        }
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public boolean releaseDisabledTask() {
        var applicationId = tasks.lockNextActive(true);
        if (applicationId == null || properties.configured() && settings.lockPolicy().enabled()) return false;
        cancelAndReturnToManual(applicationId);
        return true;
    }

    @Transactional
    public void requeue(long applicationId) {
        if (!settings.enabled()) throw new ApiException(HttpStatus.CONFLICT, "AI 审核已关闭");
        var application = applications.lockForReview(applicationId);
        if (application == null) throw new ApiException(HttpStatus.NOT_FOUND, "友链申请不存在");
        if (application.status() != ApplicationStatus.AI_SUSPECTED) {
            throw new ApiException(HttpStatus.CONFLICT, "只有 AI 初审存疑的申请可以重新发起");
        }
        enqueue(applicationId);
    }

    @Transactional(readOnly = true)
    public History history(long applicationId) {
        if (!tasks.applicationExists(applicationId)) throw new ApiException(HttpStatus.NOT_FOUND, "友链申请不存在");
        return new History(settings.enabled(), tasks.recentTasks(applicationId).stream()
                .map(row -> new Attempt(row.id(), row.state(), row.attempts(), row.createdAt(), row.finishedAt(),
                        row.report() == null ? null : json.readValue(row.report(), AiReviewReport.class))).toList());
    }

    private void enqueue(long applicationId) {
        applications.finishReview(applicationId, ApplicationStatus.AI_REVIEWING, null);
        tasks.enqueue(UUID.randomUUID().toString(), applicationId);
    }

    private void cancelAndReturnToManual(long applicationId) {
        tasks.cancel(applicationId);
        applications.finishReview(applicationId, ApplicationStatus.PENDING, null);
    }

    private void complete(String taskId, AiReviewReport report, ApplicationStatus status) {
        tasks.complete(taskId, json.writeValueAsString(report));
        applications.finishReview(report.applicationId(), status, null);
    }

    private int maximumAttempts() {
        return properties.maxRetries() + 1;
    }

    private boolean passesChecks(Work work, AiReviewReport report) {
        if (!report.safetyChecksPassed() || !report.samplingComplete() || !report.findings().isEmpty()
                || report.durationMs() > properties.taskTimeoutSeconds() * 1000
                || report.model() == null || report.model().isBlank()
                || report.rulesVersion() == null || report.rulesVersion().isBlank()
                || report.visitedPages().size() != properties.maxPages() || properties.maxPages() < 2) return false;

        try {
            var target = URI.create(work.siteUrl());
            var paths = new HashSet<String>();
            for (String page : report.visitedPages()) {
                var uri = URI.create(HttpUrls.validate(page, "page")).normalize();
                if (!siteHost(uri).equals(siteHost(target)) || uri.getFragment() != null
                        || uri.getPort() != -1 && uri.getPort() != ("https".equals(uri.getScheme()) ? 443 : 80)
                        || "https".equalsIgnoreCase(target.getScheme()) && !"https".equals(uri.getScheme())
                        || !paths.add(uri.getRawPath().isEmpty() ? "/" : uri.getRawPath())) return false;
            }
            return true;
        } catch (IllegalArgumentException | ApiException exception) {
            return false;
        }
    }

    private static String siteHost(URI uri) {
        return uri.getHost().toLowerCase(Locale.ROOT).replaceFirst("^www\\.", "");
    }

    public record Work(long applicationId, String taskId, String lease, String siteUrl, long settingsRevision) {}
    public record History(boolean enabled, List<Attempt> tasks) {}
    public record Attempt(String taskId, String state, int attempts, LocalDateTime createdAt,
                          LocalDateTime finishedAt, AiReviewReport report) {}
}
