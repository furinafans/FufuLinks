package blog.furina.links.modules.application;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

@TableName("link_application")
public class LinkApplication {
    @TableId(type = IdType.AUTO)
    private Long id;
    private final String name;
    private final String url;
    private final byte[] urlHash;
    private final String avatarUrl;
    private final String description;
    private final String email;

    public LinkApplication(String name, String url, byte[] urlHash, String avatarUrl, String description, String email) {
        this.name = name;
        this.url = url;
        this.urlHash = urlHash;
        this.avatarUrl = avatarUrl;
        this.description = description;
        this.email = email;
    }

    public Long getId() {
        return id;
    }
}
