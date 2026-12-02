package blog.furina.links.modules.application;

import blog.furina.links.common.ApiException;
import blog.furina.links.common.HttpUrls;
import blog.furina.links.common.Page;
import blog.furina.links.modules.category.Category;
import blog.furina.links.modules.category.CategoryMapper;
import blog.furina.links.modules.link.LinkMapper;
import blog.furina.links.protocol.FFLink;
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

    public ApplicationService(ApplicationMapper applications, LinkMapper links, CategoryMapper categories) {
        this.applications = applications;
        this.links = links;
        this.categories = categories;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public long submit(FFLink request) {
        String url = HttpUrls.validate(request.siteurl(), "siteurl");
        byte[] fingerprint = HttpUrls.fingerprint(url);
        var application = new LinkApplication(request.title().strip(), url, fingerprint,
                HttpUrls.validate(request.imgurl(), "imgurl"), request.desc().strip());

        // 先占用待审唯一键，再检查正式库，覆盖提交与审核同时发生的情况。
        applications.insert(application);
        if (links.existsByUrlHash(fingerprint)) {
            throw new ApiException(HttpStatus.CONFLICT, "该网址已登记在友链库中");
        }
        // 标签关联与申请同事务写入，任一标签无效时整份申请回滚。
        for (String code : request.tags().stream().distinct().toList()) {
            categories.request(application.getId(), resolveCategory(code));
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
                        row.status(), row.linkId(), row.submittedAt(), row.reviewNote(), row.reviewedAt(),
                        tags.getOrDefault(row.id(), List.of()))).toList(), page.nextCursor());
    }

    private long resolveCategory(String code) {
        if (code.length() > 48 || !code.matches(Category.SLUG_PATTERN)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "标签编码无效");
        }
        var category = categories.findBySlug(code);
        if (category == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "标签不存在：" + code);
        }
        return category.id();
    }

    public record ApplicationSummary(long id, String name, String url, String avatarUrl, String description,
                                     ApplicationStatus status, Long linkId, LocalDateTime submittedAt,
                                     String reviewNote, LocalDateTime reviewedAt, List<String> requestedTags) {}
}
