package blog.furina.links.common;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;
import org.springframework.http.HttpStatus;

public final class HttpUrls {
    private HttpUrls() {}

    public static String validate(String input, String field) {
        try {
            URI uri = URI.create(input.strip());
            String scheme = uri.getScheme();
            if (uri.getHost() != null && uri.getRawUserInfo() == null
                    && ("https".equalsIgnoreCase(scheme) || "http".equalsIgnoreCase(scheme))
                    && uri.getPort() != 0 && uri.getPort() <= 65535) {
                String asciiUrl = uri.toASCIIString();
                if (asciiUrl.length() <= 2048) {
                    return asciiUrl;
                }
            }
        } catch (IllegalArgumentException ignored) {
            // 统一返回字段错误，保留输入文本在服务端日志之外。
        }
        throw new ApiException(HttpStatus.BAD_REQUEST, field + " 必须是有效的 HTTP 或 HTTPS 地址");
    }

    public static String withLowercaseScheme(String url) {
        // V1 接收过大写协议名，分发时规范为 FFLink Schema 使用的小写形式。
        int separator = url.indexOf(':');
        return url.substring(0, separator).toLowerCase(Locale.ROOT) + url.substring(separator);
    }

    public static byte[] fingerprint(String validatedUrl) {
        URI uri = URI.create(validatedUrl).normalize();
        String scheme = uri.getScheme().toLowerCase(Locale.ROOT);
        int port = uri.getPort();
        boolean defaultPort = port == -1 || (port == 443 && scheme.equals("https"))
                || (port == 80 && scheme.equals("http"));
        String path = uri.getRawPath().isEmpty() ? "/" : uri.getRawPath();
        // 查询参数参与去重，页面片段和默认端口属于同一网址。
        String key = scheme + "://" + uri.getHost().toLowerCase(Locale.ROOT)
                + (defaultPort ? "" : ":" + port) + path
                + (uri.getRawQuery() == null ? "" : "?" + uri.getRawQuery());
        try {
            return MessageDigest.getInstance("SHA-256").digest(key.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 unavailable", exception);
        }
    }
}
