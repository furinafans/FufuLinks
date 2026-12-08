package blog.furina.links.modules.distribution;

import blog.furina.links.common.ApiException;
import blog.furina.links.common.HttpUrls;
import blog.furina.links.common.Page;
import blog.furina.links.modules.category.CategoryMapper;
import blog.furina.links.protocol.FFLink;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class DistributionService {
    private final DistributionMapper links;
    private final CategoryMapper categories;

    public Page<FFLink> list(String category, Long cursor, int limit) {
        var page = publishedPage(category, null, cursor, limit);
        var groups = categoriesByLink(page.items());
        return new Page<>(page.items().stream().map(row -> toFFLink(row, groups.getOrDefault(row.id(), List.of())))
                .toList(), page.nextCursor());
    }

    public Page<AdminLink> listForAdmin(String query, Long cursor, int limit) {
        var page = publishedPage(null, query == null || query.isBlank() ? null : query.strip(), cursor, limit);
        var categoryGroups = categoriesByLink(page.items());
        return new Page<>(page.items().stream()
                .map(row -> toAdminLink(row, categoryGroups.getOrDefault(row.id(), List.of())))
                .toList(), page.nextCursor());
    }

    public AdminLink findForAdmin(long id) {
        var row = requirePublished(id);
        return toAdminLink(row, categoriesByLink(List.of(row)).getOrDefault(id, List.of()));
    }

    public FFLink find(long id) {
        var row = requirePublished(id);
        return toFFLink(row, categoriesByLink(List.of(row)).getOrDefault(id, List.of()));
    }

    public List<PublicCategory> listCategories() {
        return categories.listAll().stream().map(category -> new PublicCategory(category.slug(), category.name()))
                .toList();
    }

    public long countPublished() {
        return links.countPublished();
    }

    private DistributionMapper.Row requirePublished(long id) {
        var row = links.find(id);
        if (row == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "已发布友链不存在");
        }
        return row;
    }

    private Page<DistributionMapper.Row> publishedPage(String category, String query, Long cursor, int limit) {
        // 管理列表与公开接口使用相同的排序，在同一个读事务中按游标 ID 获取排序权重。
        int cursorWeight = cursor == null ? 0 : Objects.requireNonNullElse(links.findWeight(cursor), 0);
        return Page.from(links.list(category, query, cursor, cursorWeight, limit + 1), limit, DistributionMapper.Row::id);
    }

    private static PublicCategory toCategory(CategoryMapper.LinkCategory row) {
        return new PublicCategory(row.slug(), row.name());
    }

    private Map<Long, List<PublicCategory>> categoriesByLink(List<DistributionMapper.Row> rows) {
        if (rows.isEmpty()) {
            return Map.of();
        }
        // 每一页批量读取标签，查询次数不随条目数增长。
        var ids = rows.stream().map(DistributionMapper.Row::id).toList();
        return categories.listForLinks(ids).stream().collect(Collectors.groupingBy(
                CategoryMapper.LinkCategory::linkId, Collectors.mapping(DistributionService::toCategory,
                        Collectors.toList())));
    }

    private static FFLink toFFLink(DistributionMapper.Row row, List<PublicCategory> tags) {
        return new FFLink(row.name(), HttpUrls.withLowercaseScheme(row.avatarUrl()), row.description(),
                HttpUrls.withLowercaseScheme(row.url()), tags.stream().map(PublicCategory::code).toList());
    }

    private static AdminLink toAdminLink(DistributionMapper.Row row, List<PublicCategory> tags) {
        // 编辑表单沿用 FFLink 的地址校验，旧记录也使用小写协议名回填。
        return new AdminLink(row.id(), row.name(), HttpUrls.withLowercaseScheme(row.url()),
                HttpUrls.withLowercaseScheme(row.avatarUrl()), row.description(), row.weight(), tags);
    }

    public record AdminLink(long id, String name, String url, String avatarUrl, String description, int weight,
                            List<PublicCategory> categories) {}

    public record PublicCategory(String code, String name) {}
}
