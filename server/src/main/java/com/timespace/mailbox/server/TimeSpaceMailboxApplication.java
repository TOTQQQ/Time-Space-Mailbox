package com.timespace.mailbox.server;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 《时空信箱》服务端启动类。
 * 技术栈：Spring Boot 3.2.5 + MyBatis-Plus 3.5.5 + MySQL 8.0。
 */
@SpringBootApplication
@EnableScheduling
@MapperScan("com.timespace.mailbox.server.mapper")
public class TimeSpaceMailboxApplication {

    public static void main(String[] args) {
        SpringApplication.run(TimeSpaceMailboxApplication.class, args);
    }
}
