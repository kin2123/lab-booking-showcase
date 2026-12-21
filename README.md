# 实验室设备预约系统 · Lab Booking

**Java 17 · Spring Boot 3.5 · MyBatis-Plus · MySQL 8 · Spring Security · Vue 3**

学生和教师按时段预约共享仪器，管理员审批申请、管理设备维护。系统处理同一台设备的并发预约、取消后的候补转正，以及设备停用时的通知。知识问答可按文档检索操作规范，预约流程无需外部模型服务。

[预约服务](backend/src/main/java/com/lab/reservation/service/BookingService.java) · [冲突查询](backend/src/main/java/com/lab/reservation/mapper/BookingMapper.java) · [数据库结构](demo/init.sql) · [集成测试](backend/src/test/java/com/lab/reservation) · [本地运行](#本地运行)

![实验室设备详情和可预约时段](demo/booking.png)

<details>
<summary>查看设备列表和维护状态</summary>

![设备列表](demo/equipment.png)

</details>

## 两个人同时预约会发生什么

假设两位用户都看见离心机明天 10:00–11:00 空闲。列表只反映查询当时的状态，提交时由后端重新判断。

1. [控制器](backend/src/main/java/com/lab/reservation/controller/BookingController.java) 从认证上下文取得用户，校验请求。事务开始后，服务按主键锁定[设备行](backend/src/main/java/com/lab/reservation/mapper/EquipmentMapper.java)。即便该设备还没有预约，两个请求也有共同的加锁对象。
2. 检查实验室开放时间、设备状态、用户时长上限和人数。在同一设备的待审批、已通过和已签到记录中查找重叠时段。
3. 先取得锁的请求创建预约并提交，返回 HTTP 201。另一请求获取锁后通过加锁查询看到已提交的预约，同一时段返回 HTTP 409。不同时间段的请求也会短暂竞争同一设备行，这是当前方案的取舍。

~~~sql
-- BookingMapper.findConflictForUpdate
SELECT * FROM bookings
WHERE equipment_id = #{equipmentId}
  AND status IN ('pending','approved','checked_in')
  AND start_time < #{end}
  AND end_time > #{start}
ORDER BY id ASC LIMIT 1 FOR UPDATE
~~~

两个严格不等式允许首尾相接。已有 10:00–11:00 时，10:30–11:30 冲突，11:00–12:00 可以衔接。管理员审批时再次校验，并排除当前预约自身。

## 从业务规则到测试

| 场景 | 实现 | 代码验证 |
| --- | --- | --- |
| 取消与驳回 | 先读预约取得设备 ID，再依次锁定设备和预约。以加锁后读取的状态做判断，减少反向加锁造成的循环等待。 | [调用顺序断言](backend/src/test/java/com/lab/reservation/BookingLockOrderIntegrationTest.java) |
| 候补转正 | 按申请时间和 ID 排序，单次最多检查 20 条，逐条复查冲突。需要审批的设备转正后仍然待审。 | [预约流程](backend/src/test/java/com/lab/reservation/BookingIntegrationTest.java) |
| 取消与转正同时发生 | [条件更新](backend/src/main/java/com/lab/reservation/mapper/WaitlistMapper.java) 同时匹配申请人和 waiting 状态。影响 0 行时重新检查，防止覆盖已转正的记录。 | [过时读取回归用例](backend/src/test/java/com/lab/reservation/WaitlistCancelRaceTest.java) |
| 设备进入维护 | 取消受影响的待审和已批准预约，关闭候补，提醒使用中的用户签退。 | [状态联动](backend/src/test/java/com/lab/reservation/EquipmentStatusLinkageIntegrationTest.java) |
| 登录与权限 | [JWT 过滤器](backend/src/main/java/com/lab/reservation/security/JwtAuthenticationFilter.java) 检查账号状态和令牌版本，业务层核对预约归属。 | [认证测试](backend/src/test/java/com/lab/reservation/AuthIntegrationTest.java) |

锁顺序测试验证 Mapper 的调用顺序，候补回归测试模拟过时读取。这些断言无法替代真实负载下的并发测试。设备请求集中时，可进一步测量锁等待和候补扫描耗时。

## 本地运行

使用 Docker Compose v2，在仓库根目录执行以下命令。数据库和后端只在 Compose 网络中提供服务，网页入口绑定本机回环地址。首次构建需要下载基础镜像和依赖。

~~~sh
git clone https://github.com/kin2123/lab-booking-showcase.git
cd lab-booking-showcase
~~~

首次启动使用下列任一方式生成本地配置。已有 .env 时请保留原文件，数据库卷首次初始化后不会随配置文件自动更改密码。

**PowerShell**

~~~powershell
if (!(Test-Path .env)) {
    'MYSQL_PASSWORD','JWT_SECRET' | ForEach-Object {
        "$_=$([guid]::NewGuid().ToString('N'))$([guid]::NewGuid().ToString('N'))"
    } | Set-Content .env -Encoding ascii
}
docker compose up -d --build
~~~

**Bash**

~~~bash
if [ ! -e .env ]; then
  (umask 077 && printf 'MYSQL_PASSWORD=%s\nJWT_SECRET=%s\n' "$(openssl rand -hex 32)" "$(openssl rand -hex 32)" > .env)
fi
docker compose up -d --build
~~~

等 [健康检查](http://127.0.0.1:8090/api/health) 返回成功，再打开 [本地演示](http://127.0.0.1:8090)。启动时短暂出现 502 可先用 `docker compose logs --tail=60 backend` 检查应用是否就绪。停止使用 `docker compose down`，保留本地数据。

**以下是专为本地演示生成的虚构账号，凭据公开，禁止用于公网服务。** 本仓库不包含真实用户数据、业务文档或模型密钥。默认演示未接入在线模型。

| 用户名 | 本地演示口令 | 可以尝试的操作 |
| --- | --- | --- |
| student | LocalDemo!2 | 选择高速冷冻离心机，提交明天 10:00 的预约 |
| teacher | LocalDemo!3 | 用另一浏览器会话查看同一时段并申请候补 |
| admin | LocalDemo!1 | 审批新预约，查看设备及实验室管理页面 |

让学生取消未开始的预约，再查看教师的候补记录。离心机需要审批，候补转正后会产生一条新的待审批订单。超声波清洗器可用于对比免审批流程。

## 验证与复现

本版在 JDK 21（编译目标 Java 17）、MySQL 8.0 的独立测试实例上运行 **94 项后端测试，0 失败、0 错误、0 跳过**。前端通过类型检查和生产构建，并使用浏览器验证学生登录、设备列表及预约详情。上述截图取自本地演示数据。

**后端测试会重置专用测试库。** 使用单独的 MySQL 测试容器，默认监听本机 33316 端口。请先生成上面的 .env，安装 JDK 17+ 和 Maven 3.9+。在同一 PowerShell 会话中运行以下命令。

~~~powershell
$env:TEST_DB_PASSWORD = [guid]::NewGuid().ToString('N')
docker compose --profile test up -d --wait --force-recreate test-db
mvn -f backend/pom.xml test
docker compose --profile test stop test-db
~~~

测试库使用临时存储。每次使用新的测试口令时请重新创建测试容器。测试服务使用单独的数据库和账号，与本地演示库隔离。

**前端检查** 使用 Node.js 20+。

~~~sh
cd frontend
npm ci
npm run typecheck
npm run build
~~~

## 扩展阅读

- [设备可用时段与状态推进](backend/src/main/java/com/lab/reservation/service/BookingService.java) 和 [定时任务](backend/src/main/java/com/lab/reservation/service/BookingStatusScheduler.java)
- [向量与 BM25 检索融合](backend/src/main/java/com/lab/reservation/service/RetrievalIndex.java) 和 [引用上下文与生成降级](backend/src/main/java/com/lab/reservation/service/RagGenerator.java)
- [实验室与设备数据结构](demo/init.sql) 和 [前端请求封装](frontend/src/api/index.ts)
