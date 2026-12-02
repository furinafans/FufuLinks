package blog.furina.links.modules.application;

import blog.furina.links.common.ApiException;
import blog.furina.links.common.HttpUrls;
import blog.furina.links.modules.link.LinkMapper;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ApplicationService {
    private final ApplicationMapper applications;
    private final LinkMapper links;

    public ApplicationService(ApplicationMapper applications, LinkMapper links) {
        this.applications = applications;
        this.links = links;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public long submit(String name, String inputUrl, String avatarUrl, String description) {
        String url = HttpUrls.validate(inputUrl, "url");
        byte[] fingerprint = HttpUrls.fingerprint(url);
        var application = new LinkApplication(name.strip(), url, fingerprint,
                HttpUrls.validate(avatarUrl, "avatarUrl"), description.strip());

        // 先占用待审唯一键，再检查正式库，覆盖提交与审核同时发生的情况。
        applications.insert(application);
        if (links.existsByUrlHash(fingerprint)) {
            throw new ApiException(HttpStatus.CONFLICT, "该网址已登记在友链库中");
        }
        return application.getId();
    }
}
