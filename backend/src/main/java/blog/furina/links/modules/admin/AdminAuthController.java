package blog.furina.links.modules.admin;

import cn.dev33.satoken.stp.StpUtil;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin")
public class AdminAuthController {
    private final AdminAuth auth;

    public AdminAuthController(AdminAuth auth) {
        this.auth = auth;
    }

    @PostMapping("/login")
    public ResponseEntity<AdminAuth.LoginResponse> login(@Valid @RequestBody LoginRequest request) {
        return ResponseEntity.ok().header("Cache-Control", "no-store")
                .body(auth.login(request.username(), request.password()));
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout() {
        StpUtil.logoutByTokenValue(StpUtil.getTokenValue());
        return ResponseEntity.noContent().build();
    }

    public record LoginRequest(@NotBlank @Size(max = 64) String username,
                               @NotBlank @Size(max = 72) String password) {}
}
