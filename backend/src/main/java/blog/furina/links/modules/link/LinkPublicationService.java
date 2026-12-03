package blog.furina.links.modules.link;

import blog.furina.links.common.HttpUrls;
import blog.furina.links.modules.category.CategoryMapper;
import blog.furina.links.modules.category.CategoryService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class LinkPublicationService {
    private final LinkMapper links;
    private final CategoryMapper categories;
    private final CategoryService categoryService;

    @Transactional
    public long createManually(LinkSubmission request, int weight, long adminId) {
        var input = request.link();
        String url = HttpUrls.validate(input.siteurl(), "siteurl");
        var link = new Link(input.title().strip(), url, HttpUrls.fingerprint(url),
                HttpUrls.validate(input.imgurl(), "imgurl"), input.desc().strip(), weight);
        long linkId = publish(link, categoryService.resolveCodes(input.tags()));
        // 录入的邮箱只随管理员操作记录入库。
        links.recordManualCreation(linkId, adminId, request.email());
        return linkId;
    }

    /** 正式友链和标签与调用方的操作记录一起提交，URL 唯一键负责并发去重。 */
    @Transactional(propagation = Propagation.MANDATORY)
    public long publish(Link link, List<Long> categoryIds) {
        links.insert(link);
        for (long categoryId : categoryIds) {
            categories.assign(link.getId(), categoryId);
        }
        return link.getId();
    }
}
