package blog.furina.links.modules.category;

import blog.furina.links.common.ApiException;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class CategoryService {
    private final CategoryMapper categories;

    public CategoryService(CategoryMapper categories) {
        this.categories = categories;
    }

    /** 将申请及发布入口使用的标签编码去重，并解析为已有标签的 ID。 */
    public List<Long> resolveCodes(List<String> codes) {
        return codes.stream().distinct().map(code -> {
            if (code.length() > 48 || !code.matches(Category.SLUG_PATTERN)) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "标签编码无效");
            }
            var category = categories.findBySlug(code);
            if (category == null) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "标签不存在：" + code);
            }
            return category.id();
        }).toList();
    }
}
