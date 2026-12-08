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
import blog.furina.links.protocol.FFLink;
import cn.dev33.satoken.stp.StpUtil;
import com.fasterxml.jackson.annotation.JsonCreator;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin")
@RequiredArgsConstructor
public class AdminReviewController {
    private final ApplicationService applications;
    private final LinkMapper links;
    private final ReviewService reviews;
    private final DistributionService distribution;
    private final LinkPublicationService publication;
    private final AiReviewService aiReviews;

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
            @RequestParam(required = false) @Size(max = 2048) String query,
            @RequestParam(required = false) @Positive Long cursor,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int limit) {
        return distribution.listForAdmin(query, cursor, limit);
    }

    @GetMapping("/links/{id}")
    public DistributionService.AdminLink publishedLink(@PathVariable @Positive long id) {
        return distribution.findForAdmin(id);
    }

    @PostMapping("/links")
    @ResponseStatus(HttpStatus.CREATED)
    public CreatedLink create(@Valid @RequestBody ManualLinkRequest request) {
        int weight = requireWeight(request.weight());
        return new CreatedLink(publication.createManually(request.submission(), weight, StpUtil.getLoginIdAsLong()));
    }

    @PutMapping("/links/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void update(@PathVariable @Positive long id, @Valid @RequestBody UpdateLinkRequest request) {
        publication.updatePublished(id, request.link(), requireWeight(request.weight()));
    }

    @PatchMapping("/links/{id}/weight")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void updateWeight(@PathVariable @Positive long id, @Valid @RequestBody LinkWeightRequest request) {
        if (links.updateWeight(id, requireWeight(request.weight())) == 0) {
            throw new ApiException(HttpStatus.NOT_FOUND, "已发布友链不存在");
        }
    }

    @DeleteMapping("/links/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable @Positive long id) {
        // 保留原友链 ID 及关联的申请和录入记录，删除操作只变更发布状态。
        withdraw(id);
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

    private static int requireWeight(Object value) {
        // 直接检查 JSON 整数类型，避免小数或字符串被隐式转换。
        if (value instanceof Integer weight) return weight;
        throw new ApiException(HttpStatus.BAD_REQUEST, "权重必须是 32 位整数");
    }

    public record ManualLinkRequest(@Valid LinkSubmission submission, Object weight) {
        @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
        public static ManualLinkRequest fromJson(Map<String, Object> fields) {
            // 管理员录入单独接收权重，其余字段沿用原有申请格式。
            var linkFields = new HashMap<>(fields);
            var weight = linkFields.getOrDefault("weight", 0);
            linkFields.remove("weight");
            return new ManualLinkRequest(LinkSubmission.fromJson(linkFields), weight);
        }
    }

    public record LinkWeightRequest(@NotNull Object weight) {}

    public record UpdateLinkRequest(@Valid FFLink link, Object weight) {
        @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
        public static UpdateLinkRequest fromJson(Map<String, Object> fields) {
            var linkFields = new HashMap<>(fields);
            var weight = linkFields.remove("weight");
            return new UpdateLinkRequest(FFLink.fromJson(linkFields), weight);
        }
    }
}
