package com.mugsun.cloud.api.scope;

import com.mugsun.boot.security.spi.PermissionLookupPort;
import com.mugsun.cloud.common.inner.InnerTenantScope;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;

/**
 * RBAC 权限与角色远程查询实现：经内部接口向 system 服务查询用户权限码与角色编码，
 * 辅以短 TTL 本地缓存降低高频鉴权场景的跨服务开销。
 */
public class RemotePermissionLookupPort implements PermissionLookupPort {

	private final ScopeInnerExchange exchange;
	private final long ttlMillis;
	private final LongSupplier clock;
	private final Map<Long, Cached<List<String>>> permCache = new ConcurrentHashMap<>();
	private final Map<Long, Cached<List<String>>> roleCache = new ConcurrentHashMap<>();

	public RemotePermissionLookupPort(ScopeInnerExchange exchange, long ttlMillis) {
		this(exchange, ttlMillis, System::currentTimeMillis);
	}

	RemotePermissionLookupPort(ScopeInnerExchange exchange, long ttlMillis, LongSupplier clock) {
		this.exchange = exchange;
		this.ttlMillis = Math.max(0L, ttlMillis);
		this.clock = clock;
	}

	@Override
	public List<String> findPermissions(Long userId) {
		if (userId == null) {
			return Collections.emptyList();
		}
		Cached<List<String>> hit = permCache.get(userId);
		long now = clock.getAsLong();
		if (hit != null && hit.expireAt > now) {
			return hit.value;
		}
		List<String> fresh = InnerTenantScope.execute(InnerTenantScope.ALL, () -> exchange.findPermissions(userId));
		List<String> value = fresh == null ? Collections.emptyList() : List.copyOf(fresh);
		if (ttlMillis > 0) {
			permCache.put(userId, new Cached<>(value, now + ttlMillis));
		}
		return value;
	}

	@Override
	public List<String> findRoles(Long userId) {
		if (userId == null) {
			return Collections.emptyList();
		}
		Cached<List<String>> hit = roleCache.get(userId);
		long now = clock.getAsLong();
		if (hit != null && hit.expireAt > now) {
			return hit.value;
		}
		List<String> fresh = InnerTenantScope.execute(InnerTenantScope.ALL, () -> exchange.findRoles(userId));
		List<String> value = fresh == null ? Collections.emptyList() : List.copyOf(fresh);
		if (ttlMillis > 0) {
			roleCache.put(userId, new Cached<>(value, now + ttlMillis));
		}
		return value;
	}

	/** 清空本地短缓存（供集群共享状态版本变更时即时失效） */
	public void evictAll() {
		permCache.clear();
		roleCache.clear();
	}

	private record Cached<T>(T value, long expireAt) {
	}
}
