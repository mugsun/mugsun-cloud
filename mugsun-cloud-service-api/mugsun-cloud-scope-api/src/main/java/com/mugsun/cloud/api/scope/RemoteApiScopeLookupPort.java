package com.mugsun.cloud.api.scope;

import com.mugsun.boot.security.spi.ApiScopeLookupPort;
import com.mugsun.boot.security.spi.ApiScopeSnapshot;
import com.mugsun.cloud.common.inner.InnerCallException;
import com.mugsun.cloud.common.inner.InnerTenantScope;
import com.mugsun.cloud.common.sync.SharedStateSyncTask;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;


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
			// 对方没返回内容（null）也按未加载透传：加载器不会据此标记已加载
			return InnerTenantScope.execute(InnerTenantScope.ALL, exchange::loadApiScopeSnapshot);
		} catch (InnerCallException e) {
			if (!SharedStateSyncTask.isSyncing()) {
				// 返回 null 而不是空快照：加载器据此保持「未加载」态，守卫拒绝而非放行（架构第 6 项）；
				// 同步任务的下一轮重试成功时才算已加载。原来返回空快照会让空窗期全体登录用户绕过接口权限。
				log.warn("启动期暂未连上 system 服务拉取接口权限快照（{}），暂保持未加载态拒绝放行，就绪后由共享状态同步任务自动补齐", e.kind());
				return null;
			}
			throw e;
		}
	}
}
