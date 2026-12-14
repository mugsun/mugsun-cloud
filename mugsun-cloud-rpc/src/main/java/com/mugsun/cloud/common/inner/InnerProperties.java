package com.mugsun.cloud.common.inner;

import org.springframework.beans.factory.InitializingBean;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.util.unit.DataSize;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 服务之间互相调用（{@code /inner} 开头的接口）的配置，前缀 {@code mugsun.cloud.inner}。
 *
 * <p>{@link #secret} 是所有业务服务共用的一把密钥，没有默认值。不配时内部调用整体停用：本服务不接受任何 {@code /inner} 请求，
 * 也不向别的服务发起调用，依赖内部调用的功能按「对方服务没有部署」处理。配了但不足 {@value #MIN_SECRET_LENGTH} 个字符时拒绝启动，
 * 免得用一把猜得出来的密钥上线。
 */
@Component
@ConfigurationProperties(prefix = "mugsun.cloud.inner")
public class InnerProperties implements InitializingBean {

	/** 密钥最少要这么多个字符 */
	public static final int MIN_SECRET_LENGTH = 32;

	/** 时间差上限最多能配到这么大：再大，截获的请求能重放的时间窗口就太长了 */
	static final Duration MAX_CLOCK_SKEW = Duration.ofMinutes(10);

	/** 共享密钥。各服务必须一致；首尾的空白会去掉 */
	private String secret = "";

	/**
	 * 轮换窗口期内的旧密钥（环境变量 {@code MUGSUN_INNER_PREVIOUS_SECRET}）。
	 * 滚动换密钥期间配在这里：外发仍用 {@link #secret} 签名，入站同时接受新旧两把密钥并用命中的那把给响应签名，换完后清空即可。
	 */
	private String previousSecret = "";

	/**
	 * 可选的逐调用方密钥（服务名 → 该服务专属密钥）。审计核-16 收口：全员共用一把密钥时，
	 * 任一服务都能冒充白名单里的调用方；给调用方配了专属密钥后，它只能用自己的密钥签名、
	 * 对方也只认它自己的密钥，共用密钥对它失效。轮换直接改本表的值后重启（或滚动更新）即可，
	 * 不需要 previous-secret 窗口的场景可直接替换。
	 */
	private Map<String, String> callerSecrets = new LinkedHashMap<>();

	/**
	 * 调用方白名单（路径 → 允许调用的服务名列表）。审计核-16 改为严格语义：
	 * 一旦配了任何条目，未列出的路径一律拒绝（不再是「没配的路径放行」）；
	 * 完全留空时维持兼容行为（已验签即放行），但启动时告警。
	 */
	private Map<String, List<String>> allowedCallers = new LinkedHashMap<>();

	/** 调用方和被调用方的机器时间最多差多少，超过就拒绝 */
	private Duration clockSkew = Duration.ofSeconds(60);

	/** 连接超时 */
	private Duration connectTimeout = Duration.ofSeconds(2);

	/** 等对方返回的时间上限 */
	private Duration readTimeout = Duration.ofSeconds(10);

	/** 对方要去调大模型的那几个接口，等返回的时间上限 */
	private Duration longReadTimeout = Duration.ofSeconds(120);

	/** 接受的请求体上限 */
	private DataSize maxRequestSize = DataSize.ofMegabytes(1);

	/** 接受的响应体上限 */
	private DataSize maxResponseSize = DataSize.ofMegabytes(8);

	/**
	 * 本服务的每个内部接口同时最多处理几个请求。满了的时候新来的先等 {@link #maxWait}，还轮不到就回「忙」。
	 * 默认 6，数据库连接池默认 10 个连接：内部接口的查询卡住时，本服务自己的接口还有连接可用
	 */
	private int maxConcurrent = 6;

	/**
	 * 上面这些名额里，同一个租户最多占几个，剩下的留给别的租户：一个租户的请求再多再慢，别的租户也进得来。
	 * 0 是自动算：留出四分之一（至少 1 个），默认 6 个名额时是 5。自己配要在 1 和 {@link #maxConcurrent} 之间，
	 * 配成和它一样就是不分租户
	 */
	private int maxConcurrentPerTenant;

	/** 内部接口处理满了的时候，新来的请求最多等多久；0 是不等 */
	private Duration maxWait = Duration.ofSeconds(2);

	/** 替同一个租户调同一个实例的同一个接口接连失败几次就熔断（先不调它，直接报失败）；0 是不熔断 */
	private int breakerFailures = 3;

	/** 熔断以后停多久再放一个请求过去试 */
	private Duration breakerPause = Duration.ofSeconds(10);

	@Override
	public void afterPropertiesSet() {
		validate();
	}

	void validate() {
		secret = secret == null ? "" : secret.strip();
		if (!secret.isEmpty() && secret.length() < MIN_SECRET_LENGTH) {
			throw new IllegalStateException("mugsun.cloud.inner.secret（环境变量 MUGSUN_INNER_SECRET）至少要 "
				+ MIN_SECRET_LENGTH + " 个字符，现在只有 " + secret.length() + " 个。可以用 openssl rand -hex 32 生成一个");
		}
		previousSecret = previousSecret == null ? "" : previousSecret.strip();
		if (!previousSecret.isEmpty() && previousSecret.length() < MIN_SECRET_LENGTH) {
			throw new IllegalStateException("mugsun.cloud.inner.previous-secret 至少要 "
				+ MIN_SECRET_LENGTH + " 个字符，现在只有 " + previousSecret.length() + " 个");
		}
		requirePositive("clock-skew", clockSkew);
		if (clockSkew.compareTo(MAX_CLOCK_SKEW) > 0) {
			throw new IllegalStateException("mugsun.cloud.inner.clock-skew 最大 " + MAX_CLOCK_SKEW.toMinutes() + " 分钟");
		}
		requirePositive("connect-timeout", connectTimeout);
		requirePositive("read-timeout", readTimeout);
		requirePositive("long-read-timeout", longReadTimeout);
		requireSize("max-request-size", maxRequestSize);
		requireSize("max-response-size", maxResponseSize);
		if (maxConcurrent < 1) {
			throw new IllegalStateException("mugsun.cloud.inner.max-concurrent 至少是 1，现在是 " + maxConcurrent);
		}
		if (maxConcurrentPerTenant < 0 || maxConcurrentPerTenant > maxConcurrent) {
			throw new IllegalStateException("mugsun.cloud.inner.max-concurrent-per-tenant 要在 1 和 max-concurrent（现在是 "
				+ maxConcurrent + "）之间，或者配 0 让它自动算，现在是 " + maxConcurrentPerTenant);
		}
		if (maxWait == null || maxWait.isNegative()) {
			throw new IllegalStateException("mugsun.cloud.inner.max-wait 不能是负数");
		}
		if (breakerFailures < 0) {
			throw new IllegalStateException("mugsun.cloud.inner.breaker-failures 不能是负数（不想熔断就配 0），现在是 "
				+ breakerFailures);
		}
		requirePositive("breaker-pause", breakerPause);
		if (callerSecrets != null) {
			for (Map.Entry<String, String> e : callerSecrets.entrySet()) {
				String v = e.getValue() == null ? "" : e.getValue().strip();
				if (v.length() < MIN_SECRET_LENGTH) {
					throw new IllegalStateException("mugsun.cloud.inner.caller-secrets." + e.getKey()
						+ " 至少要 " + MIN_SECRET_LENGTH + " 个字符，现在只有 " + v.length() + " 个");
				}
				e.setValue(v);
			}
		}
		if (!secret.isEmpty() && (allowedCallers == null || allowedCallers.isEmpty())) {
			// 核-16 残留提示：空名单 = 任一持共用密钥的服务可调全部内部接口（含改密/注册/写参数）
			org.slf4j.LoggerFactory.getLogger(InnerProperties.class).warn(
				"未配置 mugsun.cloud.inner.allowed-callers 白名单：任一持有共用密钥的服务可调用本服务全部内部接口。"
				+ "建议为敏感路径（如参数写入、口令记录、日志清理、租户清除）配置白名单，并逐步为各调用方设置专属 caller-secrets");
		}
	}

	private static void requirePositive(String name, Duration value) {
		if (value == null || value.isZero() || value.isNegative()) {
			throw new IllegalStateException("mugsun.cloud.inner." + name + " 必须大于 0");
		}
	}

	private static void requireSize(String name, DataSize value) {
		if (value == null || value.toBytes() <= 0 || value.toBytes() > Integer.MAX_VALUE - 8) {
			throw new IllegalStateException("mugsun.cloud.inner." + name + " 必须大于 0，且不超过 2GB");
		}
	}

	/** 配了密钥才启用内部调用（方法名不用 is/get 开头，免得被当成一个配置项） */
	public boolean configured() {
		return !secret.isEmpty();
	}

	byte[] key() {
		return secret.getBytes(StandardCharsets.UTF_8);
	}

	boolean hasPreviousKey() {
		return !previousSecret.isEmpty();
	}

	byte[] previousKey() {
		return previousSecret.getBytes(StandardCharsets.UTF_8);
	}

	public boolean isCallerAllowed(String path, String caller) {
		if (allowedCallers == null || allowedCallers.isEmpty()) {
			return true;
		}
		// 严格白名单：配了表就只认表内条目，未列出的路径拒绝（核-16）
		List<String> allowed = allowedCallers.get(path);
		return allowed != null && allowed.contains(caller);
	}

	/** 某调用方配了专属密钥没有（配了则共用密钥对它失效，见 {@link #keyForCaller}） */
	public boolean hasCallerSecret(String caller) {
		return callerSecrets != null && caller != null
			&& callerSecrets.get(caller) != null && !callerSecrets.get(caller).isBlank();
	}

	/** 按调用方选签名密钥：有专属密钥用专属的，没有回退共用密钥（兼容滚动期） */
	byte[] keyForCaller(String caller) {
		if (hasCallerSecret(caller)) {
			return callerSecrets.get(caller).strip().getBytes(StandardCharsets.UTF_8);
		}
		return key();
	}

	public Map<String, String> getCallerSecrets() {
		return callerSecrets;
	}

	public void setCallerSecrets(Map<String, String> callerSecrets) {
		this.callerSecrets = callerSecrets == null ? new LinkedHashMap<>() : new LinkedHashMap<>(callerSecrets);
	}

	/** 一个内部接口的名额里同一个租户最多占几个：配了就用配的，没配就留出四分之一、至少 1 个给别的租户 */
	int perTenantLimit() {
		if (maxConcurrentPerTenant > 0) {
			return maxConcurrentPerTenant;
		}
		return Math.max(1, maxConcurrent - Math.max(1, maxConcurrent / 4));
	}

	public void setSecret(String secret) {
		this.secret = secret;
	}

	public String getPreviousSecret() {
		return previousSecret;
	}

	public void setPreviousSecret(String previousSecret) {
		this.previousSecret = previousSecret;
	}

	public Map<String, List<String>> getAllowedCallers() {
		return allowedCallers;
	}

	public void setAllowedCallers(Map<String, List<String>> allowedCallers) {
		this.allowedCallers = allowedCallers == null ? new LinkedHashMap<>() : new LinkedHashMap<>(allowedCallers);
	}

	public Duration getClockSkew() {
		return clockSkew;
	}

	public void setClockSkew(Duration clockSkew) {
		this.clockSkew = clockSkew;
	}

	public Duration getConnectTimeout() {
		return connectTimeout;
	}

	public void setConnectTimeout(Duration connectTimeout) {
		this.connectTimeout = connectTimeout;
	}

	public Duration getReadTimeout() {
		return readTimeout;
	}

	public void setReadTimeout(Duration readTimeout) {
		this.readTimeout = readTimeout;
	}

	public Duration getLongReadTimeout() {
		return longReadTimeout;
	}

	public void setLongReadTimeout(Duration longReadTimeout) {
		this.longReadTimeout = longReadTimeout;
	}

	public DataSize getMaxRequestSize() {
		return maxRequestSize;
	}

	public void setMaxRequestSize(DataSize maxRequestSize) {
		this.maxRequestSize = maxRequestSize;
	}

	public DataSize getMaxResponseSize() {
		return maxResponseSize;
	}

	public void setMaxResponseSize(DataSize maxResponseSize) {
		this.maxResponseSize = maxResponseSize;
	}

	public int getMaxConcurrent() {
		return maxConcurrent;
	}

	public void setMaxConcurrent(int maxConcurrent) {
		this.maxConcurrent = maxConcurrent;
	}

	public int getMaxConcurrentPerTenant() {
		return maxConcurrentPerTenant;
	}

	public void setMaxConcurrentPerTenant(int maxConcurrentPerTenant) {
		this.maxConcurrentPerTenant = maxConcurrentPerTenant;
	}

	public Duration getMaxWait() {
		return maxWait;
	}

	public void setMaxWait(Duration maxWait) {
		this.maxWait = maxWait;
	}

	public int getBreakerFailures() {
		return breakerFailures;
	}

	public void setBreakerFailures(int breakerFailures) {
		this.breakerFailures = breakerFailures;
	}

	public Duration getBreakerPause() {
		return breakerPause;
	}

	public void setBreakerPause(Duration breakerPause) {
		this.breakerPause = breakerPause;
	}
}
