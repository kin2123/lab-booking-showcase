package com.lab.reservation;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
@ConfigurationPropertiesScan
@MapperScan("com.lab.reservation.mapper")
// 预约状态（过期/超时未签退）需要有人主动推进，不能只依赖“恰好有人访问查询接口”。
@EnableScheduling
public class LabReservationApplication {

    public static void main(String[] args) {
        SpringApplication.run(LabReservationApplication.class, args);
    }
}
