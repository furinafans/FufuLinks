package blog.furina.links.modules.admin;

import blog.furina.links.common.ApiException;
import cn.dev33.satoken.stp.StpUtil;
import java.nio.charset.StandardCharsets;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class AdminAuth implements ApplicationRunner {
    private final AdminMapper admins;
    private final String bootstrapUsername;
    private final String bootstrapPassword;
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
    private final String dummyHash = encoder.encode("invalid-account");

    public AdminAuth(AdminMapper admins,
                     @Value("${fufulinks.admin.username}") String bootstrapUsername,
                     @Value("${fufulinks.admin.password}") String bootstrapPassword) {
        this.admins = admins;
        this.bootstrapUsername = bootstrapUsername;
        this.bootstrapPassword = bootstrapPassword;
    }

    @Override
    public void run(ApplicationArguments args) {
        // 初始化只作用于空管理员表，重启时沿用数据库中的账户。
        if (admins.count() == 0) {
            if (!bootstrapUsername.matches("[a-zA-Z0-9_.-]{1,64}") || bootstrapPassword.length() < 12
                    || bootstrapPassword.getBytes(StandardCharsets.UTF_8).length > 72) {
                throw new IllegalStateException(
                        "Set FUFULINKS_ADMIN_USERNAME and FUFULINKS_ADMIN_PASSWORD to initialize the first admin");
            }
            admins.insert(bootstrapUsername, encoder.encode(bootstrapPassword));
        }
    }

    public LoginResponse login(String username, String password) {
        var credentials = admins.findCredentials(username);
        if (password.getBytes(StandardCharsets.UTF_8).length > 72
                || !encoder.matches(password, credentials == null ? dummyHash : credentials.passwordHash())
                || credentials == null) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "管理员账号或密码有误");
        }
        StpUtil.login(credentials.id());
        return new LoginResponse(StpUtil.getTokenValue(), StpUtil.getTokenTimeout());
    }

    public record LoginResponse(String token, long expiresIn) {}
}
