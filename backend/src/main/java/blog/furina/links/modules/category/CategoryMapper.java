package blog.furina.links.modules.category;

import java.util.List;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface CategoryMapper {
    @Select("SELECT id, slug, name FROM category ORDER BY slug")
    List<Category> listAll();

    @Select("SELECT id, slug, name FROM category WHERE slug = #{slug}")
    Category findBySlug(String slug);

    @Insert("INSERT INTO category (slug, name) VALUES (#{slug}, #{name})")
    void insert(String slug, String name);

    @Update("UPDATE category SET name = #{name} WHERE slug = #{slug}")
    void rename(String slug, String name);

    @Insert("INSERT INTO link_category (link_id, category_id) VALUES (#{linkId}, #{categoryId})")
    void assign(long linkId, long categoryId);

    @Delete("DELETE FROM link_category WHERE link_id = #{linkId}")
    void clearLinkCategories(long linkId);

    @Insert("INSERT INTO link_application_category (application_id, category_id) VALUES (#{applicationId}, #{categoryId})")
    void request(long applicationId, long categoryId);

    @Select("""
            <script>
            SELECT ac.application_id, ac.category_id, c.slug
            FROM link_application_category ac JOIN category c ON c.id = ac.category_id
            WHERE ac.application_id IN
            <foreach collection="applicationIds" item="id" open="(" separator="," close=")">#{id}</foreach>
            ORDER BY c.slug
            </script>
            """)
    List<ApplicationCategory> listForApplications(List<Long> applicationIds);

    @Select("""
            <script>
            SELECT lc.link_id, c.slug, c.name
            FROM link_category lc JOIN category c ON c.id = lc.category_id
            WHERE lc.link_id IN
            <foreach collection="linkIds" item="id" open="(" separator="," close=")">#{id}</foreach>
            ORDER BY c.slug
            </script>
            """)
    List<LinkCategory> listForLinks(List<Long> linkIds);

    record LinkCategory(long linkId, String slug, String name) {}

    record ApplicationCategory(long applicationId, long categoryId, String slug) {}
}
