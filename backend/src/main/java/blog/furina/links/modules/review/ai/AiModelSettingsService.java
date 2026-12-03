package blog.furina.links.modules.review.ai;

import blog.furina.links.common.ApiException;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AiModelSettingsService {
    private final AiModelSettingsMapper settings;
    private final AiKeyCipher cipher;
    private final AiReviewProperties infrastructure;

    public AiModelSettingsService(AiModelSettingsMapper settings, AiKeyCipher cipher,
                                  AiReviewProperties infrastructure) {
        this.settings = settings;
        this.cipher = cipher;
        this.infrastructure = infrastructure;
    }

    public boolean enabled() {
        return infrastructure.configured() && settings.enabled();
    }

    @Transactional(readOnly = true)
    public View view() {
        var policy = settings.read();
        return new View(policy.enabled(), policy.activeModelId(), policy.revision(), settings.profiles(),
                infrastructure.configured(), infrastructure.autoApprove());
    }

    @Transactional
    public View update(SettingsChange request) {
        var current = settings.lock();
        requireRevision(request.revision(), current.revision());
        var active = request.activeModelId() == null ? null : profile(request.activeModelId());
        if (request.enabled()) {
            if (active == null) throw badRequest("启用 AI 审核前请选择当前模型");
            requireUsableKey(active.apiKeyCiphertext(), active.provider(), active.baseUrl());
        }
        if (request.enabled() != current.enabled() || !Objects.equals(request.activeModelId(), current.activeModelId())) {
            settings.update(request.enabled(), request.activeModelId());
        }
        return view();
    }

    @Transactional
    public View addProfile(Draft request) {
        settings.lock();
        String baseUrl = validateBaseUrl(request.baseUrl());
        byte[] encrypted = updatedKey(request, null, baseUrl);
        settings.insertProfile(request.name().strip(), request.provider(), baseUrl, request.modelName().strip(), encrypted);
        return view();
    }

    @Transactional
    public View updateProfile(long id, Draft request) {
        // 管理操作先锁定总设置，确保切换、修改和删除按同一顺序提交。
        var policy = settings.lock();
        var current = profile(id);
        requireRevision(request.revision(), current.revision());
        String baseUrl = validateBaseUrl(request.baseUrl());
        String modelName = request.modelName().strip();
        byte[] encrypted = updatedKey(request, current, baseUrl);
        boolean active = Objects.equals(id, policy.activeModelId());
        if (active && policy.enabled()) {
            requireUsableKey(encrypted, request.provider(), baseUrl);
        }
        settings.updateProfile(id, request.name().strip(), request.provider(), baseUrl, modelName, encrypted);
        if (active && (!sameEndpoint(current, request.provider(), baseUrl) || !current.modelName().equals(modelName)
                || !Arrays.equals(current.apiKeyCiphertext(), encrypted))) {
            settings.update(policy.enabled(), id);
        }
        return view();
    }

    @Transactional
    public View deleteProfile(long id, long revision, long settingsRevision) {
        var policy = settings.lock();
        requireRevision(settingsRevision, policy.revision());
        requireRevision(revision, profile(id).revision());
        // 删除当前模型时回到人工审核，由管理员显式选择下一模型。
        if (Objects.equals(id, policy.activeModelId())) {
            settings.update(false, null);
        }
        settings.deleteProfile(id);
        return view();
    }

    private byte[] updatedKey(Draft request, AiModelSettingsMapper.Profile current, String baseUrl) {
        String newKey = request.apiKey();
        byte[] encrypted = current == null ? null : current.apiKeyCiphertext();
        if (Boolean.TRUE.equals(request.clearApiKey())) {
            if (newKey != null) throw badRequest("请在更换密钥和清除密钥中选择一项");
            return null;
        }
        if (newKey != null) return cipher.encrypt(newKey, request.provider(), baseUrl);
        if (encrypted != null && !sameEndpoint(current, request.provider(), baseUrl)) {
            throw badRequest("更换供应商或 API 地址时，请重新输入对应的 API Key，或清除旧密钥");
        }
        return encrypted;
    }

    private void requireUsableKey(byte[] encrypted, String provider, String baseUrl) {
        requireInfrastructure();
        if (encrypted == null) throw badRequest("请先为当前模型设置 API Key");
        cipher.decrypt(encrypted, provider, baseUrl);
    }

    AiModelSettingsMapper.Policy policy() {
        return settings.policy();
    }

    AiModelSettingsMapper.Policy lockPolicy() {
        return settings.lockPolicy();
    }

    Model forRevision(long revision) {
        var model = settings.activeProfileForRevision(revision);
        if (model == null) return null;
        return new Model(model.provider(), model.baseUrl(), model.modelName(),
                cipher.decrypt(Objects.requireNonNull(model.apiKeyCiphertext()), model.provider(), model.baseUrl()));
    }

    Model modelForTest(Draft draft) {
        requireInfrastructure();
        String baseUrl = validateBaseUrl(draft.baseUrl());
        String key = draft.apiKey();
        if (Boolean.TRUE.equals(draft.clearApiKey())) {
            throw badRequest("请填写当前供应商和 API 基址对应的 API Key");
        }
        if (key == null) {
            if (draft.modelId() == null) throw badRequest("请填写当前模型的 API Key");
            var current = profile(draft.modelId());
            requireRevision(draft.revision(), current.revision());
            // 仅复用正在编辑的模型的密钥，并校验密钥绑定的端点。
            if (current.apiKeyCiphertext() == null || !sameEndpoint(current, draft.provider(), baseUrl)) {
                throw badRequest("请填写当前供应商和 API 基址对应的 API Key");
            }
            key = cipher.decrypt(current.apiKeyCiphertext(), current.provider(), current.baseUrl());
        }
        return new Model(draft.provider(), baseUrl, draft.modelName().strip(), key);
    }

    private AiModelSettingsMapper.Profile profile(long id) {
        var model = settings.profile(id);
        if (model == null) throw new ApiException(HttpStatus.NOT_FOUND, "该模型配置已不存在，请重新加载");
        return model;
    }

    private static boolean sameEndpoint(AiModelSettingsMapper.Profile profile, String provider, String baseUrl) {
        return profile.provider().equals(provider) && profile.baseUrl().equals(baseUrl);
    }

    private static void requireRevision(Long requested, long current) {
        if (requested == null) throw badRequest("缺少配置版本，请重新加载");
        if (requested != current) throw new ApiException(HttpStatus.CONFLICT, "设置已更新，请重新加载后重试");
    }

    private void requireInfrastructure() {
        if (!infrastructure.configured()) {
            throw new ApiException(HttpStatus.CONFLICT, "审核服务的内部连接尚未配置");
        }
    }

    private static String validateBaseUrl(String value) {
        if (value == null) throw badRequest("请填写 API 基址");
        try {
            var url = URI.create(value.strip());
            if ("https".equalsIgnoreCase(url.getScheme()) && url.getHost() != null
                    && url.getRawUserInfo() == null && url.getRawQuery() == null && url.getRawFragment() == null
                    && (url.getPort() == -1 || url.getPort() == 443)
                    && !url.getRawPath().replaceFirst("/+$", "").endsWith("/chat/completions")) {
                String normalized = url.toASCIIString().replaceFirst("/+$", "");
                if (normalized.length() <= 2048) return normalized;
            }
        } catch (IllegalArgumentException ignored) {
            // 所有格式错误返回统一提示，避免回显未经校验的地址。
        }
        throw badRequest("API 基址须为 HTTPS 地址，可包含版本路径，例如 /v1");
    }

    private static ApiException badRequest(String detail) {
        return new ApiException(HttpStatus.BAD_REQUEST, detail);
    }

    public record SettingsChange(@NotNull Boolean enabled, @Positive Long activeModelId,
                                 @NotNull @PositiveOrZero Long revision) {}

    public record Draft(@NotBlank @Size(max = 120) String name,
                        @NotBlank @Pattern(regexp = "deepseek|openai-compatible") String provider,
                        @NotBlank @Size(max = 2048) String baseUrl,
                        @NotBlank @Size(max = 120) String modelName,
                        @Pattern(regexp = "[\\x21-\\x7E]{1,512}", message = "请输入有效的 API Key") String apiKey,
                        Boolean clearApiKey, @Positive Long modelId, @PositiveOrZero Long revision) {
        @Override
        public String toString() {
            return "Draft[provider=" + provider + ", modelId=" + modelId + ", revision=" + revision + "]";
        }
    }
    public record View(boolean enabled, Long activeModelId, long revision, List<AiModelSettingsMapper.ProfileView> models,
                       boolean serviceConfigured, boolean autoApprove) {}
    record Model(String provider, String baseUrl, String modelName, String apiKey) {
        // 该对象只用于内部请求，避免调试信息意外打印明文。
        @Override
        public String toString() {
            return "Model[provider=" + provider + ", modelName=" + modelName + "]";
        }
    }
}
