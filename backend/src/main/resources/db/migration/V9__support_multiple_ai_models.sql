CREATE TABLE ai_model_profile (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(120) NOT NULL,
    provider VARCHAR(32) NOT NULL,
    base_url VARCHAR(2048) NOT NULL,
    model_name VARCHAR(120) NOT NULL,
    api_key_ciphertext VARBINARY(540) NULL,
    revision BIGINT NOT NULL DEFAULT 0
) DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;

-- 保留现有模型和密钥。密钥的加密绑定依赖于供应商与 API 基址。
INSERT INTO ai_model_profile (id, name, provider, base_url, model_name, api_key_ciphertext)
SELECT id, model_name, provider, base_url, model_name, api_key_ciphertext
FROM ai_model_settings WHERE id = 1;

ALTER TABLE ai_model_settings ADD COLUMN active_model_id BIGINT NULL;
UPDATE ai_model_settings SET active_model_id = 1 WHERE id = 1;

ALTER TABLE ai_model_settings DROP CHECK ck_ai_model_has_key;
ALTER TABLE ai_model_settings
    DROP COLUMN provider,
    DROP COLUMN base_url,
    DROP COLUMN model_name,
    DROP COLUMN api_key_ciphertext,
    ADD CONSTRAINT fk_ai_settings_active_model FOREIGN KEY (active_model_id) REFERENCES ai_model_profile (id),
    ADD CONSTRAINT ck_ai_settings_active_model CHECK (NOT enabled OR active_model_id IS NOT NULL);
