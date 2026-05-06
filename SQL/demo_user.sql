-- 插入演示账号
USE guanxiang_plant;
INSERT INTO user (openid, nickname, password, create_time, update_time)
VALUES ('demo_account', 'demo', '123456', NOW(), NOW());
