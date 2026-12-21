package com.lab.reservation;

import com.lab.reservation.config.AppProperties;
import com.lab.reservation.security.JwtService;
import io.jsonwebtoken.Claims;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {

    private final JwtService service = service();

    private static JwtService service() {
        AppProperties properties = new AppProperties();
        properties.getJwt().setSecret("test-secret-key-for-lab-reservation-java-0123456789abcdef");
        properties.getJwt().setExpireMinutes(60);
        return new JwtService(properties);
    }

    @Test
    void createsAndParsesToken() {
        String token = service.createToken(2L, "student", 3);
        Claims claims = service.parseToken(token);
        assertThat(claims.getSubject()).isEqualTo("2");
        assertThat(claims.get("role", String.class)).isEqualTo("student");
        assertThat(claims.get("ver", Integer.class)).isEqualTo(3);
        assertThat(claims.getExpiration()).isAfter(claims.getIssuedAt());
    }

    @Test
    void rejectsTamperedToken() {
        String token = service.createToken(2L, "student", 0);
        String tampered = token.substring(0, token.length() - 2) + "aa";
        assertThatThrownBy(() -> service.parseToken(tampered)).isInstanceOf(Exception.class);
    }

    @Test
    void ignoresShippedDefaultSecret() {
        // 两个实例都使用仓库里公开的默认占位密钥，各自应生成随机密钥，
        // 因此 A 签出的令牌不可能被 B 接受 —— 这正是「任何人拿源码即可伪造管理员令牌」的回归防线。
        String forged = new JwtService(new AppProperties()).createToken(1L, "admin", 0);
        JwtService another = new JwtService(new AppProperties());
        assertThatThrownBy(() -> another.parseToken(forged)).isInstanceOf(Exception.class);
    }

    @Test
    void rejectsTokenSignedWithOtherSecret() {
        AppProperties other = new AppProperties();
        other.getJwt().setSecret("another-secret-key-for-lab-reservation-java-0123456789");
        String token = new JwtService(other).createToken(1L, "admin", 0);
        assertThatThrownBy(() -> service.parseToken(token)).isInstanceOf(Exception.class);
    }
}
