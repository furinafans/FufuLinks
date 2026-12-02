package blog.furina.links.modules.admin;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface AdminMapper {
    @Select("SELECT COUNT(*) FROM admin")
    long count();

    @Select("SELECT id, password_hash FROM admin WHERE username = #{username}")
    Credentials findCredentials(String username);

    @Insert("INSERT INTO admin (username, password_hash) VALUES (#{username}, #{passwordHash})")
    void insert(String username, String passwordHash);

    record Credentials(long id, String passwordHash) {}
}
