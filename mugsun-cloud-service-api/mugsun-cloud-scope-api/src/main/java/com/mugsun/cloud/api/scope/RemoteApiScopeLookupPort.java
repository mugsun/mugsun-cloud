package com.mugsun.cloud.api.scope;

import com.mugsun.boot.security.spi.ApiScopeLookupPort;
import com.mugsun.boot.security.spi.ApiScopeSnapshot;
import com.mugsun.cloud.common.inner.InnerCallException;
import com.mugsun.cloud.common.inner.InnerTenantScope;
import com.mugsun.cloud.common.sync.SharedStateSyncTask;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Map;

/**
 * 接口权限规则远程加载实现：经内部接口从 system 服务拉取启用中的规则及角色授权全量快照。
 */
public class RemoteApiScopeLookupPort implements ApiScopeLookupPort {

	private static final Logger log = LoggerFactory.getLogger(RemoteApiScopeLookupPort.class);

	private final ScopeInnerExchange exchange;

	public RemoteApiScopeLookupPort(ScopeInnerExchange exchange) {
		this.exchange = exchange;
	}

	@Override
	public ApiScopeSnapshot loadSnapshot() {
		try {
			ApiScopeSnapshot snapshot = InnerTenantScope.execute(InnerTenantScope.ALL, exchange::loadApiScopeSnapshot);
			return snapshot == null ? new ApiScopeSnapshot(List.of(), Map.of()) : snapshot;
		} catch (InnerCallException e) {
			if (!SharedStateSyncTask.isSyncing()) {
				log.warn("启动期暂未连上 system 服务拉取接口权限快照（{}），暂以空集启动，就绪后由共享状态同步任务自动补齐", e.kind());
				return new ApiScopeSnapshot(List.of(), Map.of());
			}
			throw e;
		}
	}
}
