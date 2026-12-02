package blog.furina.links.modules.review;

import blog.furina.links.common.ApiException;
import blog.furina.links.modules.application.ApplicationMapper;
import blog.furina.links.modules.application.ApplicationStatus;
import blog.furina.links.modules.category.CategoryMapper;
import blog.furina.links.modules.category.CategoryService;
import blog.furina.links.modules.link.Link;
import blog.furina.links.modules.link.LinkPublicationService;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReviewService {
    private final ApplicationMapper applications;
    private final LinkPublicationService publication;
    private final CategoryMapper categories;
    private final CategoryService categoryService;
    private final ReviewMapper records;

    public ReviewService(ApplicationMapper applications, LinkPublicationService publication, CategoryMapper categories,
                         CategoryService categoryService, ReviewMapper records) {
        this.applications = applications;
        this.publication = publication;
        this.categories = categories;
        this.categoryService = categoryService;
        this.records = records;
    }

    @Transactional
    public Result review(long id, long adminId, Decision decision, String note, List<String> categorySlugs) {
        // 行锁让重复或同时到达的审核看到已提交的结果。
        var application = applications.lockForReview(id);
        if (application == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "友链申请不存在");
        }
        if (application.status() != ApplicationStatus.PENDING) {
            throw new ApiException(HttpStatus.CONFLICT, "友链申请已审核");
        }

        Long linkId = null;
        ApplicationStatus status = ApplicationStatus.REJECTED;
        if (decision == Decision.APPROVE) {
            status = ApplicationStatus.APPROVED;
            linkId = publish(application, categorySlugs);
        }
        applications.finishReview(id, status, linkId);
        records.insert(id, adminId, status, note == null ? null : note.strip());
        return new Result(id, status, linkId);
    }

    private long publish(ApplicationMapper.ReviewCandidate application, List<String> categorySlugs) {
        var link = new Link(application.name(), application.url(), application.urlHash(),
                application.avatarUrl(), application.description());
        // 审核未指定标签时沿用投稿选项。审核者可以传入空列表来清除标签。
        var categoryIds = categorySlugs == null
                ? categories.listForApplications(List.of(application.id())).stream()
                        .map(CategoryMapper.ApplicationCategory::categoryId).toList()
                : categoryService.resolveCodes(categorySlugs);
        return publication.publish(link, categoryIds);
    }

    public enum Decision {
        APPROVE, REJECT
    }

    public record Result(long applicationId, ApplicationStatus status, Long linkId) {}
}
