package com.mugsun.cloud.api.scope;

import com.mugsun.boot.datasource.spi.TenantDatasourceConfig;
import com.mugsun.boot.datasource.spi.TenantDatasourceLookupPort;
import com.mugsun.cloud.common.inner.InnerCallException;
import com.mugsun.cloud.common.inner.InnerTenantScope;
import com.mugsun.cloud.common.sync.SharedStateSyncTask;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

/**
 * 租户独立数据源配置远程查询实现：经内部接口从 system 服务拉取全部启用中的租户数据源配置。
 */
public class RemoteTenantDatasourceLookupPort implements TenantDatasourceLookupPort {

	private static final Logger log = LoggerFactory.getLogger(RemoteTenantDatasourceLookupPort.class);

	private final ScopeInnerExchange exchange;

	public RemoteTenantDatasourceLookupPort(ScopeInnerExchange exchange) {
		this.exchange = exchange;
	}

	@Override
	public List<TenantDatasourceConfig> listEnabled() {
		try {
			List<TenantDatasourceConfig> configs = InnerTenantScope.execute(InnerTenantScope.ALL,
				exchange::listEnabledTenantDatasources);
			return configs == null ? List.of() : configs;
		} catch (InnerCallException e) {
			if (!SharedStateSyncTask.isSyncing()) {
				log.warn("启动期暂未连上 system 服务拉取租户数据源配置（{}），暂以空集启动，就绪后由共享状态同步任务自动补齐", e.kind());
				return List.of();
			}
			throw e;
		}
	}
}
