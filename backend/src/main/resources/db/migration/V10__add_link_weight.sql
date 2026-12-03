-- 默认权重保留已有友链的 ID 降序，新增友链也从 0 开始。
ALTER TABLE link
    ADD COLUMN weight INT NOT NULL DEFAULT 0,
    ADD INDEX ix_link_status_weight_id (status, weight DESC, id DESC);
