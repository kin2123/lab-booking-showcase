package com.lab.reservation.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;


@Slf4j
@Component
@Profile("prod")
@RequiredArgsConstructor
public class DemoAccountGuard implements ApplicationRunner {


    private static final List<String> DEMO_PASSWORD_HASHES = List.of(
            "pbkdf2_sha256$120000$166ddbb700e475e598cae7d3c0a6f7cb$532a1f0602c282c37818287290b8a24f794ff78f47d394462ad4c47d25b160e6",
            "pbkdf2_sha256$120000$872ee1943b996c07da5fe710e07307ef$eca331531bc80faf23f89ff338e06e9afdd5cc15a1038922bcf75bb2d4d75ef9",
            "pbkdf2_sha256$120000$6673519e0c839d3dae110e79155ee510$65b3e8643a235fbaaabe0c3db7bc52a9c9bea0f3180f466a352342ddb1d2c059"
    );

    private final JdbcTemplate jdbcTemplate;

    @Override
    public void run(ApplicationArguments args) {
        String placeholders = IntStream.range(0, DEMO_PASSWORD_HASHES.size())
                .mapToObj(i -> "?")
                .collect(Collectors.joining(", "));
        String sql = "SELECT COUNT(*) FROM users WHERE password_hash IN (" + placeholders + ")";
        try {
            Integer count = jdbcTemplate.queryForObject(sql, Integer.class,
                    DEMO_PASSWORD_HASHES.toArray());
            if (count != null && count > 0) {
                throw new IllegalStateException(
                        "检测到 " + count + " 个账号仍在使用 本地演示口令，"
                                + "生产环境拒绝启动。请先登录修改密码，或直接删除这些演示账号后重启。");
            }
        } catch (DataAccessException ex) {
            // 表还没建好等情况不在本检查职责内，交给其余启动流程处理，这里只留痕。
            log.warn("演示账号口令检查未能执行：{}", ex.getMostSpecificCause().getMessage());
        }
    }
}
