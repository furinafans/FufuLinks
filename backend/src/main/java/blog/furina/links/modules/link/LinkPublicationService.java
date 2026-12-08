package blog.furina.links.modules.link;

import blog.furina.links.common.ApiException;
import blog.furina.links.common.HttpUrls;
import blog.furina.links.modules.category.CategoryMapper;
import blog.furina.links.modules.category.CategoryService;
import blog.furina.links.protocol.FFLink;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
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
        long linkId = publish(toLink(input, weight), categoryService.resolveCodes(input.tags()));
        // 录入的邮箱只随管理员操作记录入库。
        links.recordManualCreation(linkId, adminId, request.email());
        return linkId;
    }

    @Transactional
    public void updatePublished(long id, FFLink input, int weight) {
        var link = toLink(input, weight);
        var categoryIds = categoryService.resolveCodes(input.tags());
        // 锁定正式记录，确保资料与标签一次提交，并与下架、单独调权重的操作串行执行。
        if (links.lockPublished(id) == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "已发布友链不存在");
        }
        try {
            links.updatePublished(id, link);
        } catch (DuplicateKeyException exception) {
            throw new ApiException(HttpStatus.CONFLICT, "该站点地址已被其他友链使用");
        }
        // 空标签列表表示清除现有标签。
        categories.clearLinkCategories(id);
        assignCategories(id, categoryIds);
    }

    /** 正式友链和标签与调用方的操作记录一起提交，URL 唯一键负责并发去重。 */
    @Transactional(propagation = Propagation.MANDATORY)
    public long publish(Link link, List<Long> categoryIds) {
        links.insert(link);
        assignCategories(link.getId(), categoryIds);
        return link.getId();
    }

    private void assignCategories(long linkId, List<Long> categoryIds) {
        for (long categoryId : categoryIds) {
            categories.assign(linkId, categoryId);
        }
    }

    private static Link toLink(FFLink input, int weight) {
        String url = HttpUrls.validate(input.siteurl(), "siteurl");
        return new Link(input.title().strip(), url, HttpUrls.fingerprint(url),
                HttpUrls.validate(input.imgurl(), "imgurl"), input.desc().strip(), weight);
    }
}
