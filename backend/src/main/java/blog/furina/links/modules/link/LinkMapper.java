package blog.furina.links.modules.link;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface LinkMapper extends BaseMapper<Link> {
    @Select("SELECT EXISTS(SELECT 1 FROM link WHERE url_hash = #{urlHash})")
    boolean existsByUrlHash(byte[] urlHash);

    @Update("""
            UPDATE link SET status = 'WITHDRAWN', withdrawn_at = CURRENT_TIMESTAMP(6)
            WHERE id = #{id} AND status = 'PUBLISHED'
            """)
    int withdraw(long id);
}
