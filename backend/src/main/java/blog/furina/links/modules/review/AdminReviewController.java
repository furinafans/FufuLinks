package blog.furina.links.modules.review;

import blog.furina.links.common.ApiException;
import blog.furina.links.common.Page;
import blog.furina.links.modules.application.ApplicationService;
import blog.furina.links.modules.application.ApplicationStatus;
import blog.furina.links.modules.category.Category;
import blog.furina.links.modules.distribution.DistributionService;
import blog.furina.links.modules.link.LinkMapper;
import blog.furina.links.modules.link.LinkPublicationService;
import blog.furina.links.modules.link.LinkSubmission;
import blog.furina.links.modules.review.ai.AiReviewService;
import cn.dev33.satoken.stp.StpUtil;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin")
public class AdminReviewController {
    private final ApplicationService applications;
    private final LinkMapper links;
    private final ReviewService reviews;
    private final DistributionService distribution;
    private final LinkPublicationService publication;
    private final AiReviewService aiReviews;

    public AdminReviewController(ApplicationService applications, LinkMapper links, ReviewService reviews,
                                 DistributionService distribution, LinkPublicationService publication,
                                 AiReviewService aiReviews) {
        this.applications = applications;
        this.links = links;
        this.reviews = reviews;
        this.distribution = distribution;
        this.publication = publication;
        this.aiReviews = aiReviews;
    }

    @GetMapping("/applications")
    public Page<ApplicationService.ApplicationSummary> list(
            @RequestParam(defaultValue = "PENDING") ApplicationStatus status,
            @RequestParam(required = false) @Positive Long cursor,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int limit) {
        return applications.listForReview(status, cursor, limit);
    }

    @PostMapping("/applications/{id}/decision")
    public ReviewService.Result decide(@PathVariable @Positive long id, @Valid @RequestBody ReviewRequest request) {
        var categorySlugs = request.categories();
        if (request.decision() == ReviewService.Decision.REJECT && categorySlugs != null && !categorySlugs.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "仅通过审核时可为友链分配分类");
        }
        return reviews.review(id, StpUtil.getLoginIdAsLong(), request.decision(), request.note(), categorySlugs);
    }

    @GetMapping("/applications/{id}/ai-review")
    public AiReviewService.History aiHistory(@PathVariable @Positive long id) {
        return aiReviews.history(id);
    }

    @PostMapping("/applications/{id}/ai-review")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void retryAi(@PathVariable @Positive long id) {
        aiReviews.requeue(id);
    }

    @GetMapping("/links")
    public Page<DistributionService.AdminLink> published(
            @RequestParam(required = false) @Positive Long cursor,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int limit) {
        return distribution.listForAdmin(cursor, limit);
    }

    @PostMapping("/links")
    @ResponseStatus(HttpStatus.CREATED)
    public CreatedLink create(@Valid @RequestBody LinkSubmission request) {
        return new CreatedLink(publication.createManually(request, StpUtil.getLoginIdAsLong()));
    }

    @PostMapping("/links/{id}/withdraw")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void withdraw(@PathVariable @Positive long id) {
        if (links.withdraw(id) == 0) {
            throw new ApiException(HttpStatus.NOT_FOUND, "已发布友链不存在");
        }
    }

    public record ReviewRequest(
            @NotNull ReviewService.Decision decision,
            @Size(max = 500) String note,
            @Size(max = 10) List<@NotNull @Size(max = 48) @Pattern(regexp = Category.SLUG_PATTERN) String> categories) {}

    public record CreatedLink(long id) {}
}
