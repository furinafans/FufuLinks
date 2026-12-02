-- 手动新增直接关联正式友链，审核记录仍只关联已有申请。
CREATE TABLE manual_link_creation (
    link_id BIGINT NOT NULL,
    admin_id BIGINT NOT NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (link_id),
    CONSTRAINT fk_manual_creation_link FOREIGN KEY (link_id) REFERENCES link (id),
    CONSTRAINT fk_manual_creation_admin FOREIGN KEY (admin_id) REFERENCES admin (id)
);
