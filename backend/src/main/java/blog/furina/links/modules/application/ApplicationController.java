package blog.furina.links.modules.application;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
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
    public Receipt submit(@Valid @RequestBody Submission request) {
        long id = applications.submit(request.name(), request.url(), request.avatarUrl(), request.description());
        return new Receipt(id, ApplicationStatus.PENDING);
    }

    public record Submission(@NotBlank @Size(max = 100) String name,
                             @NotBlank @Size(max = 2048) String url,
                             @NotBlank @Size(max = 2048) String avatarUrl,
                             @NotBlank @Size(max = 300) String description) {}

    public record Receipt(long id, ApplicationStatus status) {}
}
