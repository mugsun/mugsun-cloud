package com.example.biz;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 业务微服务启动入口：复用 mugsun-cloud-common 提供的登录态、租户、数据权限与内部调用底座。
 */
@SpringBootApplication(scanBasePackages = {
	"com.mugsun.boot",
	"com.mugsun.cloud.common",
	"com.example.biz"
})
@MapperScan({
	"com.mugsun.boot.**.mapper",
	"com.example.biz.**.mapper"
})
public class BizDemoApplication {

	public static void main(String[] args) {
		SpringApplication.run(BizDemoApplication.class, args);
	}
}
