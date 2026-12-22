package com.timespace.mailbox.server.config;

import com.timespace.mailbox.server.service.DemoService;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

/**
 * 启动后初始化专用演示账号（demo / demo123456）与预置演示胶囊。
 */
@Component
@RequiredArgsConstructor
public class DemoDataInitializer implements CommandLineRunner {

    private final DemoService demoService;

    @Override
    public void run(String... args) {
        demoService.ensureInitialized();
    }
}
