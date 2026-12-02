package blog.furina.links.modules.distribution;

import blog.furina.links.common.ApiException;
import blog.furina.links.common.HttpUrls;
import blog.furina.links.common.Page;
import blog.furina.links.modules.category.CategoryMapper;
import blog.furina.links.protocol.FFLink;
import java.util.List;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class DistributionService {
    private final DistributionMapper links;
    private final CategoryMapper categories;

    public DistributionService(DistributionMapper links, CategoryMapper categories) {
        this.links = links;
        this.categories = categories;
    }

    public Page<FFLink> list(String category, Long cursor, int limit) {
        var page = Page.from(links.list(category, cursor, limit + 1), limit, DistributionMapper.Row::id);
        return new Page<>(page.items().stream().map(DistributionService::toFFLink).toList(), page.nextCursor());
    }

    public Page<AdminLink> listForAdmin(Long cursor, int limit) {
        var page = Page.from(links.list(null, cursor, limit + 1), limit, DistributionMapper.Row::id);
        if (page.items().isEmpty()) {
            return new Page<>(List.of(), null);
        }
        var ids = page.items().stream().map(DistributionMapper.Row::id).toList();
        // 每一页批量读取分类，查询次数不随条目数增长。
        var categoryGroups = categories.listForLinks(ids).stream().collect(Collectors.groupingBy(
                CategoryMapper.LinkCategory::linkId, Collectors.mapping(DistributionService::toCategory,
                        Collectors.toList())));
        return new Page<>(page.items().stream()
                .map(row -> new AdminLink(row.id(), row.name(), row.url(), row.avatarUrl(), row.description(),
                        categoryGroups.getOrDefault(row.id(), List.of())))
                .toList(), page.nextCursor());
    }

    public FFLink find(long id) {
        var row = links.find(id);
        if (row == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "已发布友链不存在");
        }
        return toFFLink(row);
    }

    public List<PublicCategory> listCategories() {
        return categories.listAll().stream().map(category -> new PublicCategory(category.slug(), category.name()))
                .toList();
    }

    public long countPublished() {
        return links.countPublished();
    }

    private static PublicCategory toCategory(CategoryMapper.LinkCategory row) {
        return new PublicCategory(row.slug(), row.name());
    }

    private static FFLink toFFLink(DistributionMapper.Row row) {
        return new FFLink(row.name(), HttpUrls.withLowercaseScheme(row.url()),
                HttpUrls.withLowercaseScheme(row.avatarUrl()), row.description(), row.category());
    }

    public record AdminLink(long id, String name, String url, String avatarUrl, String description,
                            List<PublicCategory> categories) {}

    public record PublicCategory(String code, String name) {}
}
