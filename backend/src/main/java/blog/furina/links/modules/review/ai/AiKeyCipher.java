package blog.furina.links.modules.review.ai;

import blog.furina.links.common.ApiException;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Set;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
public class AiKeyCipher {
    private static final int KEY_BYTES = 32;
    private static final int NONCE_BYTES = 12;
    private static final String PURPOSE = "fufulinks:ai-api-key:v1";
    private final SecureRandom random = new SecureRandom();
    private final Path keyFile;
    private SecretKeySpec loadedKey;

    public AiKeyCipher(AiReviewProperties properties) {
        keyFile = properties.settingsKeyFile().toAbsolutePath().normalize();
    }

    byte[] encrypt(String value, String provider, String baseUrl) {
        try {
            byte[] nonce = new byte[NONCE_BYTES];
            random.nextBytes(nonce);
            byte[] encrypted = cipher(Cipher.ENCRYPT_MODE, nonce, provider, baseUrl)
                    .doFinal(value.getBytes(StandardCharsets.US_ASCII));
            return ByteBuffer.allocate(nonce.length + encrypted.length).put(nonce).put(encrypted).array();
        } catch (IOException | GeneralSecurityException exception) {
            throw unavailable();
        }
    }

    String decrypt(byte[] ciphertext, String provider, String baseUrl) {
        try {
            var encrypted = ByteBuffer.wrap(ciphertext);
            byte[] nonce = new byte[NONCE_BYTES];
            encrypted.get(nonce);
            int length = encrypted.remaining();
            byte[] clear = cipher(Cipher.DECRYPT_MODE, nonce, provider, baseUrl)
                    .doFinal(ciphertext, NONCE_BYTES, length);
            return new String(clear, StandardCharsets.US_ASCII);
        } catch (IOException | GeneralSecurityException | java.nio.BufferUnderflowException exception) {
            throw unavailable();
        }
    }

    private Cipher cipher(int mode, byte[] nonce, String provider, String baseUrl)
            throws IOException, GeneralSecurityException {
        var cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(mode, loadKey(mode == Cipher.ENCRYPT_MODE), new GCMParameterSpec(128, nonce));
        // 密文仅与录入时的供应商及地址配对，避免误把现有密钥发给另一端点。
        cipher.updateAAD(String.join("\0", PURPOSE, provider, baseUrl).getBytes(StandardCharsets.UTF_8));
        return cipher;
    }

    private synchronized SecretKeySpec loadKey(boolean create) throws IOException {
        if (loadedKey != null) return loadedKey;
        var parent = keyFile.getParent();
        if (create) Files.createDirectories(parent);
        // 同一部署共享持久化密钥文件，锁住首次生成，避免各进程生成不同密钥。
        var options = create ? Set.of(StandardOpenOption.CREATE, StandardOpenOption.READ, StandardOpenOption.WRITE)
                : Set.of(StandardOpenOption.READ, StandardOpenOption.WRITE);
        try (var channel = Files.getFileStore(parent).supportsFileAttributeView("posix")
                     ? FileChannel.open(keyFile, options, PosixFilePermissions.asFileAttribute(
                             PosixFilePermissions.fromString("rw-------")))
                     : FileChannel.open(keyFile, options);
             var lock = channel.lock()) {
            var buffer = ByteBuffer.allocate(KEY_BYTES);
            if (create && channel.size() == 0) {
                random.nextBytes(buffer.array());
                while (buffer.hasRemaining()) channel.write(buffer);
                channel.force(true);
            } else {
                if (channel.size() != KEY_BYTES) throw new IOException("Invalid encryption key length");
                while (buffer.hasRemaining() && channel.read(buffer) != -1) {
                    // FileChannel 允许分次读完密钥。
                }
                if (buffer.hasRemaining()) throw new IOException("Incomplete encryption key");
            }
            loadedKey = new SecretKeySpec(buffer.array(), "AES");
            return loadedKey;
        }
    }

    private static ApiException unavailable() {
        return new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "AI 密钥存储暂不可用，请检查后台密钥文件");
    }
}
