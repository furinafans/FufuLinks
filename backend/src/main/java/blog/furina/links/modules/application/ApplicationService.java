package blog.furina.links.modules.application;

import blog.furina.links.common.ApiException;
import blog.furina.links.common.HttpUrls;
import blog.furina.links.modules.category.Category;
import blog.furina.links.modules.category.CategoryMapper;
import blog.furina.links.modules.link.LinkMapper;
import blog.furina.links.protocol.FFLink;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ApplicationService {
    private final ApplicationMapper applications;
    private final LinkMapper links;
    private final CategoryMapper categories;

    public ApplicationService(ApplicationMapper applications, LinkMapper links, CategoryMapper categories) {
        this.applications = applications;
        this.links = links;
        this.categories = categories;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public long submit(FFLink request) {
        String url = HttpUrls.validate(request.url(), "url");
        byte[] fingerprint = HttpUrls.fingerprint(url);
        var application = new LinkApplication(request.name().strip(), url, fingerprint,
                HttpUrls.validate(request.avatar(), "avatar"), request.description().strip(),
                resolveCategory(request.category()));

        // 先占用待审唯一键，再检查正式库，覆盖提交与审核同时发生的情况。
        applications.insert(application);
        if (links.existsByUrlHash(fingerprint)) {
            throw new ApiException(HttpStatus.CONFLICT, "该网址已登记在友链库中");
        }
        return application.getId();
    }

    private Long resolveCategory(String code) {
        if (code == null) {
            return null;
        }
        if (code.length() > 48 || !code.matches(Category.SLUG_PATTERN)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "分类编码无效");
        }
        var category = categories.findBySlug(code);
        if (category == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "分类不存在：" + code);
        }
        return category.id();
    }
}
