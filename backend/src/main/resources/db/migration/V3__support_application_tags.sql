CREATE TABLE link_application_category (
    application_id BIGINT NOT NULL,
    category_id BIGINT NOT NULL,
    PRIMARY KEY (application_id, category_id),
    CONSTRAINT fk_application_category_application FOREIGN KEY (application_id) REFERENCES link_application (id),
    CONSTRAINT fk_application_category_category FOREIGN KEY (category_id) REFERENCES category (id)
);

-- 将已提交的单分类申请转换为标签关联，保留原有审核和发布记录。
INSERT INTO link_application_category (application_id, category_id)
SELECT id, requested_category_id
FROM link_application
WHERE requested_category_id IS NOT NULL;
