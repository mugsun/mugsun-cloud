package com.mugsun.cloud.rpc;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 声明一个强类型零信任内部调用接口：底层自动走 {@link com.mugsun.cloud.common.inner.InnerClient} 的 HMAC 双向验签、
 * 防重放、租户级熔断与全链路灰度，无需引入 OpenFeign，也无需手写 {@code JsonNode} 解析样板。
 */
@Documented
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface InnerExchange {

	/** 目标服务在注册中心里的默认服务名（例如 {@code mugsun-system}） */
	String service();

	/** 可选配置项名（例如 {@code mugsun.cloud.system.service-id}），配置了则优先按配置值解析目标服务名 */
	String serviceProperty() default "";

	/** 该接口下的方法是否默认按慢调用（{@code long-read-timeout}）等待 */
	boolean slow() default false;
}
