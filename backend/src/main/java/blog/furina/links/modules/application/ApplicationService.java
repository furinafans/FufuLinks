package blog.furina.links.modules.application;

import blog.furina.links.common.ApiException;
import blog.furina.links.common.HttpUrls;
import blog.furina.links.common.Page;
import blog.furina.links.modules.category.CategoryMapper;
import blog.furina.links.modules.category.CategoryService;
import blog.furina.links.modules.link.LinkMapper;
import blog.furina.links.modules.link.LinkSubmission;
import blog.furina.links.modules.review.ai.AiReviewMapper;
import blog.furina.links.modules.review.ai.AiReviewProperties;
import blog.furina.links.modules.review.ai.AiModelSettingsService;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ApplicationService {
    private final ApplicationMapper applications;
    private final LinkMapper links;
    private final CategoryMapper categories;
    private final CategoryService categoryService;
    private final AiReviewProperties ai;
    private final AiReviewMapper aiTasks;
    private final AiModelSettingsService aiSettings;

    public ApplicationService(ApplicationMapper applications, LinkMapper links, CategoryMapper categories,
                              CategoryService categoryService, AiReviewProperties ai, AiReviewMapper aiTasks,
                              AiModelSettingsService aiSettings) {
        this.applications = applications;
        this.links = links;
        this.categories = categories;
        this.categoryService = categoryService;
        this.ai = ai;
        this.aiTasks = aiTasks;
        this.aiSettings = aiSettings;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public long submit(LinkSubmission request) {
        var link = request.link();
        String url = HttpUrls.validate(link.siteurl(), "siteurl");
        byte[] fingerprint = HttpUrls.fingerprint(url);
        var application = new LinkApplication(link.title().strip(), url, fingerprint,
                HttpUrls.validate(link.imgurl(), "imgurl"), link.desc().strip(), request.email());

        // 和成功申请一同提交预算，参数错误、重复申请与回滚都不消耗额度。
        if (aiSettings.enabled() && aiTasks.acceptSubmission(ai.submissionsPerMinute()) == 0) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "当前申请较多，请稍后再提交");
        }
        // 先占用待审唯一键，再检查正式库，覆盖提交与审核同时发生的情况。
        applications.insert(application);
        if (links.existsByUrlHash(fingerprint)) {
            throw new ApiException(HttpStatus.CONFLICT, "该网址已登记在友链库中");
        }
        // 标签关联与申请同事务写入，任一标签无效时整份申请回滚。
        for (long categoryId : categoryService.resolveCodes(link.tags())) {
            categories.request(application.getId(), categoryId);
        }
        return application.getId();
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Page<ApplicationSummary> listForReview(ApplicationStatus status, Long cursor, int limit) {
        var page = Page.from(applications.listByStatus(status, cursor, limit + 1), limit, ApplicationMapper.ApplicationRow::id);
        if (page.items().isEmpty()) {
            return new Page<>(List.of(), null);
        }
        var ids = page.items().stream().map(ApplicationMapper.ApplicationRow::id).toList();
        var tags = categories.listForApplications(ids).stream().collect(Collectors.groupingBy(
                CategoryMapper.ApplicationCategory::applicationId,
                Collectors.mapping(CategoryMapper.ApplicationCategory::slug, Collectors.toList())));
        return new Page<>(page.items().stream().map(row ->
                new ApplicationSummary(row.id(), row.name(), row.url(), row.avatarUrl(), row.description(),
                        row.status(), row.linkId(), row.submittedAt(), row.reviewNote(), row.reviewedAt(), row.reviewSource(),
                        tags.getOrDefault(row.id(), List.of()))).toList(), page.nextCursor());
    }

    public record ApplicationSummary(long id, String name, String url, String avatarUrl, String description,
                                     ApplicationStatus status, Long linkId, LocalDateTime submittedAt,
                                     String reviewNote, LocalDateTime reviewedAt, String reviewSource,
                                     List<String> requestedTags) {}
}
