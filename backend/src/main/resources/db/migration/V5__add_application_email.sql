-- 联系邮箱仅保存于申请表，历史记录默认没有邮箱。
ALTER TABLE link_application ADD COLUMN email VARCHAR(254) NULL;
