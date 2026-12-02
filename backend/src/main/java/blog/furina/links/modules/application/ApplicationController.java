package blog.furina.links.modules.application;

import blog.furina.links.modules.link.LinkSubmission;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/applications")
public class ApplicationController {
    private final ApplicationService applications;

    public ApplicationController(ApplicationService applications) {
        this.applications = applications;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Receipt submit(@Valid @RequestBody LinkSubmission request) {
        return new Receipt(applications.submit(request), ApplicationStatus.PENDING);
    }

    public record Receipt(long id, ApplicationStatus status) {}
}
