package com.mugsun.cloud.common.monitor;

import com.mugsun.core.observability.ActuatorAccessChecker;
import com.mugsun.core.observability.DenyAllActuatorAccessChecker;
import com.mugsun.core.observability.ObservabilityProperties;
import com.mugsun.core.observability.web.ActuatorAuthFilter;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 把 {@link MonitorAccessFilter} 换到 core 的 {@link ActuatorAuthFilter} 原来的位置上。
 *
 * <p>{@link ActuatorAuthFilter} 对 {@code /actuator} 下面的请求一律要登录，监控中心直接连上来的请求过不去。
 * 它本身不改（机制在 {@code mugsun-starter-observability} 里），只是不再让容器直接调用，
 * 改由 {@link MonitorAccessFilter} 在请求是经网关来的时候调用。
 *
 * <p>这里自己定义 {@link ActuatorAuthFilter} Bean、并用同名 Bean 把 starter 的
 * {@code mugsunActuatorAuthFilterRegistration} 登记顶掉（{@code @ConditionalOnMissingBean(name=…)}），
 * 是为了保证容器里只有一个门：starter 自动注册的门控若也生效，直连监控中心的请求
 * （带令牌、没有登录态）会被它先拦掉，{@link MonitorAccessFilter} 的令牌那道门就永远轮不上。
 * 鉴权实现仍走 starter 的 SPI：容器里有 {@link ActuatorAccessChecker}（Sa-Token 实现）就用它，
 * 没有就用 fail-closed 的 {@link DenyAllActuatorAccessChecker}。
 *
 * <p>登记写在同一个类里：要么都生效，要么都不生效，不会出现「原来的停了、新的没上」、监控接口没人管的情况。
 */
@Configuration(proxyBeanMethods = false)
public class MonitorAccessConfiguration {

	/** 登录门本体：这里定义后 starter 自动配置的同名 Bean 会退让，只剩这一个实例供 {@link MonitorAccessFilter} 调用 */
	@Bean
	public ActuatorAuthFilter actuatorAuthFilter(ObjectProvider<ObservabilityProperties> propertiesProvider,
			ObjectProvider<ActuatorAccessChecker> checkerProvider) {
		ObservabilityProperties properties = propertiesProvider.getIfAvailable(ObservabilityProperties::new);
		ActuatorAccessChecker checker = checkerProvider.getIfAvailable(DenyAllActuatorAccessChecker::new);
		return new ActuatorAuthFilter(properties, checker);
	}

	@Bean
	public FilterRegistrationBean<MonitorAccessFilter> monitorAccessFilter(ActuatorAuthFilter loginGate,
			@Value("${mugsun.cloud.monitor.token:}") String monitorToken) {
		FilterRegistrationBean<MonitorAccessFilter> registration =
			new FilterRegistrationBean<>(new MonitorAccessFilter(loginGate, monitorToken));
		registration.setOrder(MonitorAccessFilter.ORDER);
		return registration;
	}

	/**
	 * 给过滤器单独写了登记、又把登记关掉，容器就不会直接调用它，只供 {@link MonitorAccessFilter} 按需调用。
	 * Bean 名特意与 starter 的登记 Bean 同名（{@code mugsunActuatorAuthFilterRegistration}）：
	 * starter 那边按名退让，避免它再注册一份启用的门控与这里冲突。
	 */
	@Bean
	public FilterRegistrationBean<ActuatorAuthFilter> mugsunActuatorAuthFilterRegistration(ActuatorAuthFilter filter) {
		FilterRegistrationBean<ActuatorAuthFilter> registration = new FilterRegistrationBean<>(filter);
		registration.setEnabled(false);
		return registration;
	}
}
