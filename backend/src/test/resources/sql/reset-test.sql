SET FOREIGN_KEY_CHECKS=0;
TRUNCATE TABLE chat_messages;
TRUNCATE TABLE chat_sessions;
TRUNCATE TABLE kb_chunks;
TRUNCATE TABLE kb_documents;
TRUNCATE TABLE notifications;
TRUNCATE TABLE waitlists;
TRUNCATE TABLE bookings;
TRUNCATE TABLE maintenance_records;
TRUNCATE TABLE equipment;
TRUNCATE TABLE categories;
TRUNCATE TABLE labs;
TRUNCATE TABLE users;
SET FOREIGN_KEY_CHECKS=1;

INSERT INTO users (id, username, password_hash, token_version, real_name, role, student_no, phone, email, status) VALUES
(1, 'admin', 'pbkdf2_sha256$120000$3832d56cb3db5c7f169dd9c4e3618285$59426237be9cad3c6e9176e18a95610a124a07e0793ad3199c91e3340dce8b26', 0, '实验室管理员', 'admin', 'T001', '00000000000', 'admin@example.invalid', 'active'),
(2, 'student', 'pbkdf2_sha256$120000$ca0d8454fb17a80123526d958528c287$4463f921c7f0756291604005377975ab734a3b3b40f82d83753b6b5dbedf7488', 0, '测试学生', 'student', 'S002', '00000000000', 'student@example.invalid', 'active'),
(3, 'teacher', 'pbkdf2_sha256$120000$8382ccf76515ad37ddea551c0d02623c$dde42984dfea90fae960678f45433eed703ef7865b1a1d84f014b4cf4e1850d0', 0, '测试教师', 'teacher', 'T003', '00000000000', 'teacher@example.invalid', 'active'),
(4, 'disabled', 'pbkdf2_sha256$120000$068fac080bf5fff345192e9bc6a68b17$f1243da9679cf6c11d0ce6b5b7d80bd9f4464890ddd39b9219beea620e60c6b3', 0, '停用账号', 'student', 'S004', '00000000000', 'disabled@example.invalid', 'disabled');

INSERT INTO labs (id, name, code, building, room, capacity, open_time, close_time, description, status) VALUES
(1, '理化分析实验室', 'LAB-T01', 'F2', 'A201', 30, '08:00:00', '20:00:00', '测试实验室', 'open'),
(2, '生物医学实验室', 'LAB-T02', 'F3', 'B305', 20, '08:30:00', '19:00:00', '测试实验室', 'open'),
(3, '暂停开放实验室', 'LAB-T03', 'F1', 'A101', 10, '08:00:00', '18:00:00', '测试实验室', 'closed');

INSERT INTO categories (id, name, description, sort_order) VALUES
(1, '分析仪器', '测试分类', 1),
(2, '通用设备', '测试分类', 2);

INSERT INTO equipment (id, code, name, category_id, lab_id, brand, model, description, specs, status, max_hours, advance_days, requires_approval, custodian, purchase_date) VALUES
(1, 'EQ-T001', '高速冷冻离心机', 1, 2, 'Eppendorf', '5424 R', '测试设备', '{"最高转速":"15000 r/min"}', 'available', 4, 7, 1, '实验室管理员', '2023-09-01'),
(2, 'EQ-T002', '超声波清洗器', 2, 1, '昆山超声', 'KQ-500DE', '测试设备', '{"容量":"22.5 L"}', 'available', 2, 3, 0, '实验室管理员', '2023-09-01'),
(3, 'EQ-T003', '维护中的设备', 1, 1, '测试品牌', 'M-1', '测试设备', '{}', 'maintenance', 4, 7, 1, '实验室管理员', '2023-09-01'),
(4, 'EQ-T004', '停用的设备', 2, 2, '测试品牌', 'M-2', '测试设备', '{}', 'disabled', 4, 7, 1, '实验室管理员', '2023-09-01');

INSERT INTO maintenance_records (id, equipment_id, record_type, title, description, start_time, end_time, cost, operator, status) VALUES
(1, 3, 'repair', '测试维护记录', '测试内容', DATE_SUB(NOW(), INTERVAL 2 DAY), DATE_SUB(NOW(), INTERVAL 1 DAY), '100', '测试工程师', 'done');
