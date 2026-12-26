package com.deploy.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 系统健康检查接口
 * 后续发布健康检查会复用该能力
 */
@RestController
@RequestMapping("/api")
public class HealthController {

    /**
     * 返回服务运行状态
     */
    @GetMapping("/health")
    public Object health() {
        return new Object() {
            public final String status = "UP";
        };
    }
}
