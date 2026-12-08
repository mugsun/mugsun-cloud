package com.mugsun.cloud.rpc;

/**
 * 声明式内部调用在遭遇 {@link com.mugsun.cloud.common.inner.InnerCallException}（网络、超时、熔断、对方忙或未部署）时的降级策略。
 * 对方显式返回的业务失败（{@link com.mugsun.core.tool.exception.ServiceException}）始终照常抛出，不被吞掉。
 */
public enum InnerFallback {
	/** 快速失败：原样抛出 {@code InnerCallException} */
	FAIL_FAST,
	/** 自动空值降级：按方法返回类型自动返回 {@code Optional.empty()}、空集合、空 Map、失败 {@code R} 或 {@code null} */
	EMPTY
}
