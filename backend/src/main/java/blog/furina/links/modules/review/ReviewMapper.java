package blog.furina.links.modules.review;

import blog.furina.links.modules.application.ApplicationStatus;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface ReviewMapper {
    @Insert("""
            INSERT INTO review_record (application_id, admin_id, decision, note)
            VALUES (#{applicationId}, #{adminId}, #{decision}, #{note,jdbcType=VARCHAR})
            """)
    void insert(long applicationId, long adminId, ApplicationStatus decision, String note);

    @Insert("""
            INSERT INTO review_record (application_id, source, ai_task_id, decision, note, reviewed_at)
            VALUES (#{applicationId}, 'AI', #{taskId}, 'APPROVED', #{summary}, UTC_TIMESTAMP(6))
            """)
    void insertAiApproval(long applicationId, String taskId, String summary);
}
