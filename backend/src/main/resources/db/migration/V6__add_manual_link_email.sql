-- 手动新增的联系邮箱随操作记录保存，已存在的记录默认没有邮箱。
ALTER TABLE manual_link_creation ADD COLUMN email VARCHAR(254) NULL;
