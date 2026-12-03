package blog.furina.links.modules.review.ai;

import java.util.List;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface AiModelSettingsMapper {
    @Select("SELECT enabled FROM ai_model_settings WHERE id = 1")
    boolean enabled();

    @Select("SELECT enabled, revision FROM ai_model_settings WHERE id = 1")
    Policy policy();

    @Select("SELECT enabled, revision FROM ai_model_settings WHERE id = 1 FOR SHARE")
    Policy lockPolicy();

    @Select("SELECT enabled, active_model_id, revision FROM ai_model_settings WHERE id = 1")
    Settings read();

    @Select("SELECT enabled, active_model_id, revision FROM ai_model_settings WHERE id = 1 FOR UPDATE")
    Settings lock();

    @Update("""
            UPDATE ai_model_settings
            SET enabled = #{enabled}, active_model_id = #{activeModelId,jdbcType=BIGINT}, revision = revision + 1
            WHERE id = 1
            """)
    void update(boolean enabled, Long activeModelId);

    @Select("""
            SELECT id, name, provider, base_url, model_name, api_key_ciphertext IS NOT NULL AS api_key_configured, revision
            FROM ai_model_profile ORDER BY id
            """)
    List<ProfileView> profiles();

    @Select("""
            SELECT id, provider, base_url, model_name, api_key_ciphertext, revision
            FROM ai_model_profile WHERE id = #{id}
            """)
    Profile profile(long id);

    // 通过同一条查询匹配审核任务所用的配置版本和当前模型。
    @Select("""
            SELECT model.id, model.provider, model.base_url, model.model_name, model.api_key_ciphertext, model.revision
            FROM ai_model_settings s JOIN ai_model_profile model ON model.id = s.active_model_id
            WHERE s.id = 1 AND s.enabled AND s.revision = #{revision}
            """)
    Profile activeProfileForRevision(long revision);

    @Insert("""
            INSERT INTO ai_model_profile (name, provider, base_url, model_name, api_key_ciphertext)
            VALUES (#{name}, #{provider}, #{baseUrl}, #{modelName}, #{apiKeyCiphertext,jdbcType=VARBINARY})
            """)
    void insertProfile(String name, String provider, String baseUrl, String modelName, byte[] apiKeyCiphertext);

    @Update("""
            UPDATE ai_model_profile
            SET name = #{name}, provider = #{provider}, base_url = #{baseUrl}, model_name = #{modelName},
                api_key_ciphertext = #{apiKeyCiphertext,jdbcType=VARBINARY}, revision = revision + 1
            WHERE id = #{id}
            """)
    void updateProfile(long id, String name, String provider, String baseUrl, String modelName, byte[] apiKeyCiphertext);

    @Delete("DELETE FROM ai_model_profile WHERE id = #{id}")
    void deleteProfile(long id);

    record Policy(boolean enabled, long revision) {}
    record Settings(boolean enabled, Long activeModelId, long revision) {}
    record Profile(long id, String provider, String baseUrl, String modelName, byte[] apiKeyCiphertext, long revision) {}
    record ProfileView(long id, String name, String provider, String baseUrl, String modelName,
                       boolean apiKeyConfigured, long revision) {}
}
