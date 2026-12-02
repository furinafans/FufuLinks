package blog.furina.links.modules.application;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface ApplicationMapper extends BaseMapper<LinkApplication> {
    @Select("""
            <script>
            SELECT a.id, a.name, a.url, a.avatar_url, a.description, a.status, a.link_id, a.submitted_at,
                   r.note AS review_note, r.reviewed_at, c.slug AS requested_category
            FROM link_application a
            LEFT JOIN review_record r ON r.application_id = a.id
            LEFT JOIN category c ON c.id = a.requested_category_id
            WHERE a.status = #{status}
            <if test="cursor != null"> AND a.id &lt; #{cursor}</if>
            ORDER BY a.id DESC LIMIT #{limit}
            </script>
            """)
    List<ApplicationSummary> listByStatus(ApplicationStatus status, Long cursor, int limit);

    @Select("""
            SELECT id, name, url, url_hash, avatar_url, description, status, requested_category_id
            FROM link_application WHERE id = #{id} FOR UPDATE
            """)
    ReviewCandidate lockForReview(long id);

    @Update("""
            UPDATE link_application SET status = #{status}, link_id = #{linkId,jdbcType=BIGINT}
            WHERE id = #{id}
            """)
    void finishReview(long id, ApplicationStatus status, Long linkId);

    record ApplicationSummary(long id, String name, String url, String avatarUrl, String description,
                              ApplicationStatus status, Long linkId, LocalDateTime submittedAt,
                              String reviewNote, LocalDateTime reviewedAt, String requestedCategory) {}

    record ReviewCandidate(long id, String name, String url, byte[] urlHash, String avatarUrl,
                           String description, ApplicationStatus status, Long requestedCategoryId) {}
}
