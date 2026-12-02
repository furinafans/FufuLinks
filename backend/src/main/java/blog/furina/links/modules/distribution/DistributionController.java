package blog.furina.links.modules.distribution;

import blog.furina.links.modules.category.Category;
import blog.furina.links.protocol.FFLink;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class DistributionController {
    public static final String NEXT_CURSOR_HEADER = "X-Next-Cursor";

    private final DistributionService distribution;

    public DistributionController(DistributionService distribution) {
        this.distribution = distribution;
    }

    @GetMapping("/links")
    public ResponseEntity<List<FFLink>> list(
            @RequestParam(required = false) @Size(max = 48) @Pattern(regexp = Category.SLUG_PATTERN) String category,
            @RequestParam(required = false) @Positive Long cursor,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int limit) {
        var page = distribution.list(category, cursor, limit);
        var response = ResponseEntity.ok();
        if (page.nextCursor() != null) {
            response.header(NEXT_CURSOR_HEADER, page.nextCursor().toString());
        }
        return response.body(page.items());
    }

    @GetMapping("/links/{id}")
    public FFLink find(@PathVariable @Positive long id) {
        return distribution.find(id);
    }

    @GetMapping("/categories")
    public List<DistributionService.PublicCategory> categories() {
        return distribution.listCategories();
    }

    @GetMapping("/stats")
    public Stats stats() {
        return new Stats(distribution.countPublished());
    }

    public record Stats(long publishedLinks) {}
}
