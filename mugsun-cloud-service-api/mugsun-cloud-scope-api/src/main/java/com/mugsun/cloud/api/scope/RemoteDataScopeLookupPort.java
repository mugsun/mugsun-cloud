package com.mugsun.cloud.api.scope;

import com.mugsun.boot.datascope.spi.DataScopeLookupPort;
import com.mugsun.boot.datascope.spi.DataScopeRule;
import com.mugsun.boot.datascope.spi.UserDataScope;
import com.mugsun.cloud.common.inner.InnerCallException;
import com.mugsun.cloud.common.inner.InnerTenantScope;
import com.mugsun.cloud.common.sync.SharedStateSyncTask;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;

/**
 * 数据权限远程查询实现：经内部接口向 system 服务查询用户数据范围（短 TTL 本地缓存）与受控表规则清单。
 */
public class RemoteDataScopeLookupPort implements DataScopeLookupPort {

	private static final Logger log = LoggerFactory.getLogger(RemoteDataScopeLookupPort.class);

	private final ScopeInnerExchange exchange;
	private final long ttlMillis;
	private final LongSupplier clock;
	private final Map<Long, Cached<UserDataScope>> userCache = new ConcurrentHashMap<>();

	public RemoteDataScopeLookupPort(ScopeInnerExchange exchange, long ttlMillis) {
		this(exchange, ttlMillis, System::currentTimeMillis);
	}

	RemoteDataScopeLookupPort(ScopeInnerExchange exchange, long ttlMillis, LongSupplier clock) {
		this.exchange = exchange;
		this.ttlMillis = Math.max(0L, ttlMillis);
		this.clock = clock;
	}

	@Override
	public UserDataScope resolveUserScope(Long userId) {
		if (userId == null) {
			return new UserDataScope(null, null, Set.of(), List.of(), List.of(), List.of());
		}
		Cached<UserDataScope> hit = userCache.get(userId);
		long now = clock.getAsLong();
		if (hit != null && hit.expireAt > now) {
			return hit.value;
		}
		UserDataScope fresh = InnerTenantScope.execute(InnerTenantScope.ALL, () -> exchange.resolveUserScope(userId));
		UserDataScope value = fresh != null
			? fresh
			: new UserDataScope(userId, null, Set.of(), List.of(), List.of(), List.of());
		if (ttlMillis > 0) {
			userCache.put(userId, new Cached<>(value, now + ttlMillis));
		}
		return value;
	}

	@Override
	public List<DataScopeRule> listEnabledRules() {
		try {
			List<DataScopeRule> rules = InnerTenantScope.execute(InnerTenantScope.ALL, exchange::listEnabledDataScopeRules);
			return rules == null ? List.of() : rules;
		} catch (InnerCallException e) {
			if (!SharedStateSyncTask.isSyncing()) {
				// 返回 null 而不是空集：加载器据此保持「未加载」态，引擎拒绝放行（架构第 6 项）
				log.warn("启动期暂未连上 system 服务拉取数据权限规则（{}），暂保持未加载态拒绝放行，就绪后由共享状态同步任务自动补齐", e.kind());
				return null;
			}
			throw e;
		}
	}

	/** 清空本地用户数据范围短缓存 */
	public void evictAll() {
		userCache.clear();
	}

	private record Cached<T>(T value, long expireAt) {
	}
}
