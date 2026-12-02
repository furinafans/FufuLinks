CREATE TABLE admin (
    id BIGINT NOT NULL AUTO_INCREMENT,
    username VARCHAR(64) NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uk_admin_username (username)
) DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;

CREATE TABLE category (
    id BIGINT NOT NULL AUTO_INCREMENT,
    slug VARCHAR(48) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    name VARCHAR(80) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_category_slug (slug)
) DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;

CREATE TABLE link (
    id BIGINT NOT NULL AUTO_INCREMENT,
    name VARCHAR(100) NOT NULL,
    url VARCHAR(2048) NOT NULL,
    url_hash BINARY(32) NOT NULL,
    avatar_url VARCHAR(2048) NOT NULL,
    description VARCHAR(300) NOT NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'PUBLISHED',
    published_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    withdrawn_at DATETIME(6),
    PRIMARY KEY (id),
    UNIQUE KEY uk_link_url (url_hash),
    KEY ix_link_status_id (status, id),
    CONSTRAINT ck_link_status CHECK (status IN ('PUBLISHED', 'WITHDRAWN'))
) DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;

CREATE TABLE link_application (
    id BIGINT NOT NULL AUTO_INCREMENT,
    name VARCHAR(100) NOT NULL,
    url VARCHAR(2048) NOT NULL,
    url_hash BINARY(32) NOT NULL,
    avatar_url VARCHAR(2048) NOT NULL,
    description VARCHAR(300) NOT NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
    link_id BIGINT,
    submitted_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    -- MySQL 唯一索引允许多个 NULL，处理完毕的申请继续保留。
    pending_url_hash BINARY(32) GENERATED ALWAYS AS
        (CASE WHEN status = 'PENDING' THEN url_hash ELSE NULL END) STORED,
    PRIMARY KEY (id),
    UNIQUE KEY uk_application_pending_url (pending_url_hash),
    KEY ix_application_status_id (status, id),
    CONSTRAINT ck_application_status CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED')),
    CONSTRAINT ck_application_link CHECK ((status = 'APPROVED') = (link_id IS NOT NULL)),
    CONSTRAINT fk_application_link FOREIGN KEY (link_id) REFERENCES link (id)
) DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;

CREATE TABLE review_record (
    id BIGINT NOT NULL AUTO_INCREMENT,
    application_id BIGINT NOT NULL,
    admin_id BIGINT NOT NULL,
    decision VARCHAR(16) NOT NULL,
    note VARCHAR(500),
    reviewed_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uk_review_application (application_id),
    CONSTRAINT ck_review_decision CHECK (decision IN ('APPROVED', 'REJECTED')),
    CONSTRAINT fk_review_application FOREIGN KEY (application_id) REFERENCES link_application (id),
    CONSTRAINT fk_review_admin FOREIGN KEY (admin_id) REFERENCES admin (id)
) DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;

CREATE TABLE link_category (
    link_id BIGINT NOT NULL,
    category_id BIGINT NOT NULL,
    PRIMARY KEY (link_id, category_id),
    KEY ix_link_category_category (category_id, link_id),
    CONSTRAINT fk_link_category_link FOREIGN KEY (link_id) REFERENCES link (id),
    CONSTRAINT fk_link_category_category FOREIGN KEY (category_id) REFERENCES category (id)
) DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
