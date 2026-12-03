package blog.furina.links.modules.review.ai;

import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface AiReviewMapper {
    @Select("""
            SELECT a.id FROM link_application a
            WHERE a.status = 'PENDING'
                AND NOT EXISTS (SELECT 1 FROM ai_review_task t
                    WHERE t.application_id = a.id AND t.state <> 'CANCELLED')
            ORDER BY a.id LIMIT 1 FOR UPDATE OF a SKIP LOCKED
            """)
    Long lockNextPending();

    @Select("""
            <script>
            SELECT a.id FROM link_application a JOIN ai_review_task t ON t.active_application_id = a.id
            WHERE a.status = 'AI_REVIEWING'
            <if test="!includeUnexpired">
                AND ((t.state = 'QUEUED' AND t.available_at &lt;= UTC_TIMESTAMP(6))
                    OR (t.state = 'RUNNING' AND t.lease_until &lt;= UTC_TIMESTAMP(6)))
            </if>
            ORDER BY a.id LIMIT 1 FOR UPDATE OF a SKIP LOCKED
            </script>
            """)
    Long lockNextActive(boolean includeUnexpired);

    @Select("""
            SELECT id, attempts, lease_token, (lease_until > UTC_TIMESTAMP(6)) AS lease_valid, report
            FROM ai_review_task WHERE active_application_id = #{applicationId} FOR UPDATE
            """)
    ActiveTask lockActive(long applicationId);

    @Insert("""
            INSERT INTO ai_review_task (id, application_id, state, available_at, created_at)
            VALUES (#{id}, #{applicationId}, 'QUEUED', UTC_TIMESTAMP(6), UTC_TIMESTAMP(6))
            """)
    void enqueue(String id, long applicationId);

    @Update("""
            UPDATE ai_review_task SET state = 'RUNNING', attempts = attempts + 1,
                lease_token = #{leaseToken}, lease_until = TIMESTAMPADD(SECOND, #{leaseSeconds}, UTC_TIMESTAMP(6))
            WHERE id = #{id}
            """)
    void start(String id, String leaseToken, int leaseSeconds);

    @Update("""
            UPDATE ai_review_task SET state = 'QUEUED', report = #{report},
                lease_token = NULL, lease_until = NULL, available_at = TIMESTAMPADD(SECOND, #{delay}, UTC_TIMESTAMP(6))
            WHERE id = #{id}
            """)
    void retry(String id, String report, int delay);

    @Update("""
            UPDATE ai_review_task SET state = 'QUEUED', attempts = GREATEST(attempts - 1, 0), report = NULL,
                lease_token = NULL, lease_until = NULL, available_at = UTC_TIMESTAMP(6)
            WHERE id = #{id}
            """)
    void requeueAfterSettingsChange(String id);

    @Update("""
            UPDATE ai_review_task SET state = 'COMPLETED', report = #{report},
                lease_token = NULL, lease_until = NULL, finished_at = UTC_TIMESTAMP(6)
            WHERE id = #{id}
            """)
    void complete(String id, String report);

    @Update("""
            UPDATE ai_review_task SET state = 'CANCELLED', lease_token = NULL,
                lease_until = NULL, finished_at = UTC_TIMESTAMP(6)
            WHERE active_application_id = #{applicationId}
            """)
    void cancel(long applicationId);

    @Select("SELECT EXISTS (SELECT 1 FROM link_application WHERE id = #{applicationId})")
    boolean applicationExists(long applicationId);

    @Select("""
            SELECT id, state, attempts, report, created_at, finished_at
            FROM ai_review_task WHERE application_id = #{applicationId}
            ORDER BY created_at DESC, id DESC LIMIT 10
            """)
    List<TaskRow> recentTasks(long applicationId);

    @Update("""
            UPDATE ai_review_submission_budget
            SET accepted = IF(window_started_at <= UTC_TIMESTAMP(6) - INTERVAL 60 SECOND, 1, accepted + 1),
                window_started_at = IF(window_started_at <= UTC_TIMESTAMP(6) - INTERVAL 60 SECOND,
                                       UTC_TIMESTAMP(6), window_started_at)
            WHERE id = 1 AND (accepted < #{limit} OR window_started_at <= UTC_TIMESTAMP(6) - INTERVAL 60 SECOND)
            """)
    int acceptSubmission(int limit);

    record ActiveTask(String id, int attempts, String leaseToken, Boolean leaseValid, String report) {}
    record TaskRow(String id, String state, int attempts, String report, LocalDateTime createdAt,
                   LocalDateTime finishedAt) {}
}
