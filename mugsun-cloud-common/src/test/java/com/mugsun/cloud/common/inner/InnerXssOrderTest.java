package com.mugsun.cloud.common.inner;

import com.mugsun.boot.security.xss.XssProperties;
import com.mugsun.boot.security.xss.XssProtectionFilter;
import org.junit.jupiter.api.Test;
import org.springframework.core.annotation.AnnotationUtils;
import org.springframework.core.annotation.Order;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 内部调用验签与 XSS 改写的次序（架构第 7 项）：内部签名校验（{@link InnerRequestFilter}）
 * 必须排在 XSS 过滤器之前，且 XSS 默认跳过 {@code /inner/**}——正文先验签、且不被二次改写，
 * 验签看到的字节与业务方读到的正文始终是同一份。顺序调换或跳过清单丢项都会让带特殊字符的
 * 内部调用正文在改写后验签失败（或业务数据被变形），这里钉住两条。
 */
class InnerXssOrderTest {

	@Test
	void signatureVerificationRunsBeforeXssRewrite() {
		Order innerOrder = AnnotationUtils.findAnnotation(InnerRequestFilter.class, Order.class);
		Order xssOrder = AnnotationUtils.findAnnotation(XssProtectionFilter.class, Order.class);
		assertThat(innerOrder).as("InnerRequestFilter 应带 @Order").isNotNull();
		assertThat(xssOrder).as("XssProtectionFilter 应带 @Order").isNotNull();
		assertThat(innerOrder.value()).isLessThan(xssOrder.value());
	}

	@Test
	void xssDefaultsOffAndSkipsInnerPaths() {
		XssProperties props = new XssProperties();
		assertThat(props.isEnabled()).as("默认关闭语义不被守卫改动影响").isFalse();
		assertThat(props.getSkipPaths()).contains("/inner/**");
	}
}
