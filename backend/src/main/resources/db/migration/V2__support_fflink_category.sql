ALTER TABLE link_application
    ADD COLUMN requested_category_id BIGINT NULL,
    ADD CONSTRAINT fk_application_requested_category
        FOREIGN KEY (requested_category_id) REFERENCES category (id);

-- 安装默认分类时保留已有同编码分类的显示名称。
INSERT INTO category (slug, name)
VALUES ('technology', '技术'), ('acg', '二次元'), ('lifestyle', '生活')
ON DUPLICATE KEY UPDATE slug = category.slug;
