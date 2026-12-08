package com.mugsun.cloud.rpc;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 绑定声明式内部调用方法对应的 {@code /inner/...} 路径与降级策略。
 */
@Documented
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface InnerMethod {

	/** 内部接口路径（必须以 {@code /inner/} 开头） */
	String value();

	/** 通信故障、超时或熔断时的降级策略，默认快速失败 */
	InnerFallback fallback() default InnerFallback.FAIL_FAST;

	/** 是否使用慢调用等待上限（{@code long-read-timeout}），如 AI 大模型推理 */
	boolean slow() default false;
}
