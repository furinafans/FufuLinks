-- 三种待处理状态共用原有网址唯一约束。
ALTER TABLE link_application
    DROP CHECK ck_application_status,
    MODIFY COLUMN pending_url_hash BINARY(32) GENERATED ALWAYS AS
        (CASE WHEN status IN ('PENDING', 'AI_REVIEWING', 'AI_SUSPECTED') THEN url_hash ELSE NULL END) STORED,
    ADD CONSTRAINT ck_application_status
        CHECK (status IN ('PENDING', 'AI_REVIEWING', 'AI_SUSPECTED', 'APPROVED', 'REJECTED'));

CREATE TABLE ai_review_task (
    id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    application_id BIGINT NOT NULL,
    state VARCHAR(16) NOT NULL,
    attempts INT NOT NULL DEFAULT 0,
    available_at DATETIME(6) NOT NULL,
    lease_token CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NULL,
    lease_until DATETIME(6) NULL,
    report JSON NULL,
    created_at DATETIME(6) NOT NULL,
    finished_at DATETIME(6) NULL,
    active_application_id BIGINT GENERATED ALWAYS AS
        (CASE WHEN state IN ('QUEUED', 'RUNNING') THEN application_id ELSE NULL END) STORED,
    PRIMARY KEY (id),
    UNIQUE KEY uk_ai_task_active_application (active_application_id),
    KEY ix_ai_task_application (application_id, created_at, id),
    CONSTRAINT fk_ai_task_application FOREIGN KEY (application_id) REFERENCES link_application (id),
    CONSTRAINT ck_ai_task_state CHECK (state IN ('QUEUED', 'RUNNING', 'COMPLETED', 'CANCELLED'))
) DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;

ALTER TABLE review_record
    MODIFY COLUMN admin_id BIGINT NULL,
    ADD COLUMN source VARCHAR(8) NOT NULL DEFAULT 'MANUAL',
    ADD COLUMN ai_task_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NULL,
    ADD CONSTRAINT fk_review_ai_task FOREIGN KEY (ai_task_id) REFERENCES ai_review_task (id),
    ADD CONSTRAINT ck_review_source CHECK (
        (source = 'MANUAL' AND admin_id IS NOT NULL AND ai_task_id IS NULL)
        OR (source = 'AI' AND admin_id IS NULL AND ai_task_id IS NOT NULL AND decision = 'APPROVED')
    );

-- 共用预算覆盖直连接口和站点代理，并在多个后端进程之间生效。
CREATE TABLE ai_review_submission_budget (
    id TINYINT NOT NULL,
    window_started_at DATETIME(6) NOT NULL,
    accepted INT NOT NULL,
    PRIMARY KEY (id)
);
INSERT INTO ai_review_submission_budget (id, window_started_at, accepted) VALUES (1, UTC_TIMESTAMP(6), 0);
