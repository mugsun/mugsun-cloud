package com.mugsun.cloud.common.inner;

import org.aopalliance.intercept.MethodInterceptor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 为所有数据源（含 {@code JdbcTemplate} 直连的埋点库）补齐内部调用查询时限：
 * 使用子类代理保留 {@code FlexDataSource} 等具体类型，且仅在 {@link InnerDeadline#active()} 为 true 时代理连接，
 * 对非内部调用零开销。
 */
@Component
public class InnerJdbcTimeoutPostProcessor implements BeanPostProcessor {

	private static final Logger log = LoggerFactory.getLogger(InnerJdbcTimeoutPostProcessor.class);

	private final AtomicBoolean warned = new AtomicBoolean();

	@Override
	public Object postProcessAfterInitialization(Object bean, String beanName) {
		if (bean instanceof DataSource dataSource) {
			return wrapDataSource(dataSource);
		}
		return bean;
	}

	DataSource wrapDataSource(DataSource delegate) {
		if (!Modifier.isFinal(delegate.getClass().getModifiers()) && !Proxy.isProxyClass(delegate.getClass())) {
			ProxyFactory factory = new ProxyFactory(delegate);
			factory.setProxyTargetClass(true);
			factory.addAdvice((MethodInterceptor) invocation -> {
				Object result = invocation.proceed();
				if ("getConnection".equals(invocation.getMethod().getName())
					&& result instanceof Connection connection
					&& InnerDeadline.active()) {
					return wrapConnection(connection);
				}
				return result;
			});
			return (DataSource) factory.getProxy(delegate.getClass().getClassLoader());
		}
		return (DataSource) Proxy.newProxyInstance(
			DataSource.class.getClassLoader(),
			new Class<?>[] { DataSource.class },
			(proxy, method, args) -> {
				Object result = invoke(method, delegate, args);
				if ("getConnection".equals(method.getName())
					&& result instanceof Connection connection
					&& InnerDeadline.active()) {
					return wrapConnection(connection);
				}
				return result;
			});
	}

	private Connection wrapConnection(Connection delegate) {
		return (Connection) Proxy.newProxyInstance(
			Connection.class.getClassLoader(),
			new Class<?>[] { Connection.class },
			(proxy, method, args) -> {
				Object result = invoke(method, delegate, args);
				if (result instanceof Statement statement) {
					String name = method.getName();
					if ("createStatement".equals(name) || "prepareStatement".equals(name) || "prepareCall".equals(name)) {
						int seconds = InnerDeadline.secondsLeft();
						if (seconds > 0) {
							applyTimeout(statement, seconds);
						}
					}
				}
				return result;
			});
	}

	private void applyTimeout(Statement statement, int seconds) {
		try {
			int current = statement.getQueryTimeout();
			if (current <= 0 || seconds < current) {
				statement.setQueryTimeout(seconds);
			}
		} catch (SQLException e) {
			if (warned.compareAndSet(false, true)) {
				log.warn("JDBC 驱动不支持给内部调用语句设置查询时限：{}", e.toString());
			}
		}
	}

	private static Object invoke(java.lang.reflect.Method method, Object target, Object[] args) throws Throwable {
		try {
			return method.invoke(target, args);
		} catch (InvocationTargetException e) {
			throw e.getTargetException();
		}
	}
}
