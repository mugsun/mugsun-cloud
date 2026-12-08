package com.mugsun.cloud.rpc;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 声明式内部调用方法的请求体字段名：多参方法或单标量参数标注后，自动拼装成 JSON 对象字段发出。
 */
@Documented
@Target(ElementType.PARAMETER)
@Retention(RetentionPolicy.RUNTIME)
public @interface InnerParam {

	/** JSON 请求对象里的字段名 */
	String value();
}
