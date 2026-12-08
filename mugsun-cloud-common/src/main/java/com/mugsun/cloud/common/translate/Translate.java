package com.mugsun.cloud.common.translate;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 声明式批量回显注解：标注在 DTO/VO 的编号或字典键字段上，由 {@link BatchTranslator} 按整页聚合一次批量翻译，
 * 自动写入同对象的目标展示字段，消除逐行 N+1 远程调用与手写包装器样板。
 */
@Target(ElementType.FIELD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface Translate {

	/** 翻译维度（用户 / 部门 / 字典） */
	TranslateType type();

	/** 目标字段名（位于同一 DTO/VO 类及其父类上的 String 字段） */
	String target();

	/** 字典类型编码，仅当 {@link #type()} 为 {@link TranslateType#DICT} 时必填 */
	String dictCode() default "";

	/** 未命中翻译结果时的兜底展示值；为空串时不覆盖目标字段原值 */
	String fallback() default "";
}
