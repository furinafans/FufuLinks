CREATE TABLE ai_model_settings (
    id TINYINT NOT NULL PRIMARY KEY,
    enabled BOOLEAN NOT NULL,
    provider VARCHAR(32) NOT NULL,
    base_url VARCHAR(2048) NOT NULL,
    model_name VARCHAR(120) NOT NULL,
    api_key_ciphertext VARBINARY(540) NULL,
    revision BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT ck_ai_model_singleton CHECK (id = 1),
    CONSTRAINT ck_ai_model_has_key CHECK (NOT enabled OR api_key_ciphertext IS NOT NULL)
) DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;

-- 首次进入后台时预填供应商，首个密钥保存前维持人工审核。
INSERT INTO ai_model_settings (id, enabled, provider, base_url, model_name)
VALUES (1, FALSE, 'deepseek', 'https://api.deepseek.com', 'deepseek-flash');
