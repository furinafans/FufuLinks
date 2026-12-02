package blog.furina.links.modules.distribution;

import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface DistributionMapper {
    // 历史多分类记录保留原有关系，对外只投影编码最小的一项。
    String PUBLIC_CATEGORY = """
            (SELECT MIN(c.slug) FROM link_category lc
             JOIN category c ON c.id = lc.category_id WHERE lc.link_id = l.id)
            """;

    @Select("""
            <script>
            SELECT l.id, l.name, l.url, l.avatar_url, l.description,
            """ + PUBLIC_CATEGORY + """
            AS category
            FROM link l WHERE l.status = 'PUBLISHED'
            <if test="cursor != null"> AND l.id &lt; #{cursor}</if>
            <if test="category != null"> AND
            """ + PUBLIC_CATEGORY + """
            = #{category}
            </if>
            ORDER BY l.id DESC LIMIT #{limit}
            </script>
            """)
    List<Row> list(String category, Long cursor, int limit);

    @Select("""
            SELECT l.id, l.name, l.url, l.avatar_url, l.description,
            """ + PUBLIC_CATEGORY + """
            AS category FROM link l WHERE l.id = #{id} AND l.status = 'PUBLISHED'
            """)
    Row find(long id);

    @Select("SELECT COUNT(*) FROM link WHERE status = 'PUBLISHED'")
    long countPublished();

    record Row(long id, String name, String url, String avatarUrl, String description, String category) {}
}
