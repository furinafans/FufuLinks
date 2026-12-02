package blog.furina.links.modules.category;

import blog.furina.links.common.ApiException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/categories")
public class AdminCategoryController {
    private final CategoryMapper categories;

    public AdminCategoryController(CategoryMapper categories) {
        this.categories = categories;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Category create(@Valid @RequestBody CreateCategory request) {
        categories.insert(request.slug(), request.name().strip());
        return categories.findBySlug(request.slug());
    }

    @PatchMapping("/{slug}")
    public Category rename(@PathVariable @Size(max = 48) @Pattern(regexp = Category.SLUG_PATTERN) String slug,
                                          @Valid @RequestBody RenameCategory request) {
        if (categories.findBySlug(slug) == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "分类不存在");
        }
        categories.rename(slug, request.name().strip());
        return categories.findBySlug(slug);
    }

    public record CreateCategory(@NotBlank @Size(max = 48) @Pattern(regexp = Category.SLUG_PATTERN) String slug,
                                 @NotBlank @Size(max = 80) String name) {}

    public record RenameCategory(@NotBlank @Size(max = 80) String name) {}
}
