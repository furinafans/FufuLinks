package blog.furina.links.modules.distribution;

import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface DistributionMapper {
    @Select("""
            <script>
            SELECT l.id, l.name, l.url, l.avatar_url, l.description, l.weight
            FROM link l WHERE l.status = 'PUBLISHED'
            <if test="cursor != null">
                AND (l.weight &lt; #{cursorWeight} OR (l.weight = #{cursorWeight} AND l.id &lt; #{cursor}))
            </if>
            <if test="category != null">
                AND EXISTS (
                    SELECT 1 FROM link_category lc JOIN category c ON c.id = lc.category_id
                    WHERE lc.link_id = l.id AND c.slug = #{category}
                )
            </if>
            ORDER BY l.weight DESC, l.id DESC LIMIT #{limit}
            </script>
            """)
    List<Row> list(String category, Long cursor, int cursorWeight, int limit);

    // 已下架的条目仍可作为游标，避免下架后无法继续翻页。
    @Select("SELECT weight FROM link WHERE id = #{id}")
    Integer findWeight(long id);

    @Select("""
            <script>
            SELECT l.id, l.name, l.url, l.avatar_url, l.description, l.weight
            FROM link l WHERE l.status = 'PUBLISHED'
            <if test="cursor != null"> AND l.id &lt; #{cursor}</if>
            ORDER BY l.id DESC LIMIT #{limit}
            </script>
            """)
    List<Row> listForAdmin(Long cursor, int limit);

    @Select("""
            SELECT id, name, url, avatar_url, description, weight
            FROM link WHERE id = #{id} AND status = 'PUBLISHED'
            """)
    Row find(long id);

    @Select("SELECT COUNT(*) FROM link WHERE status = 'PUBLISHED'")
    long countPublished();

    record Row(long id, String name, String url, String avatarUrl, String description, int weight) {}
}
