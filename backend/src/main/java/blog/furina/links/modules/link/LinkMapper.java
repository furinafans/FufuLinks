package blog.furina.links.modules.link;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface LinkMapper extends BaseMapper<Link> {
    @Select("SELECT EXISTS(SELECT 1 FROM link WHERE url_hash = #{urlHash})")
    boolean existsByUrlHash(byte[] urlHash);

    @Insert("""
            INSERT INTO manual_link_creation (link_id, admin_id, email)
            VALUES (#{linkId}, #{adminId}, #{email,jdbcType=VARCHAR})
            """)
    void recordManualCreation(long linkId, long adminId, String email);

    @Select("SELECT id FROM link WHERE id = #{id} AND status = 'PUBLISHED' FOR UPDATE")
    Long lockPublished(long id);

    @Update("""
            UPDATE link SET name = #{link.name}, url = #{link.url}, url_hash = #{link.urlHash},
                            avatar_url = #{link.avatarUrl}, description = #{link.description}, weight = #{link.weight}
            WHERE id = #{id} AND status = 'PUBLISHED'
            """)
    void updatePublished(long id, Link link);

    // 限制在已发布的友链，和下架操作并发时由数据库检查当前状态。
    @Update("UPDATE link SET weight = #{weight} WHERE id = #{id} AND status = 'PUBLISHED'")
    int updateWeight(long id, int weight);

    @Update("""
            UPDATE link SET status = 'WITHDRAWN', withdrawn_at = CURRENT_TIMESTAMP(6)
            WHERE id = #{id} AND status = 'PUBLISHED'
            """)
    int withdraw(long id);
}
