package blog.furina.links.modules.link;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

@TableName("link")
public class Link {
    @TableId(type = IdType.AUTO)
    private Long id;
    private final String name;
    private final String url;
    private final byte[] urlHash;
    private final String avatarUrl;
    private final String description;

    public Link(String name, String url, byte[] urlHash, String avatarUrl, String description) {
        this.name = name;
        this.url = url;
        this.urlHash = urlHash;
        this.avatarUrl = avatarUrl;
        this.description = description;
    }

    public Long getId() {
        return id;
    }
}
