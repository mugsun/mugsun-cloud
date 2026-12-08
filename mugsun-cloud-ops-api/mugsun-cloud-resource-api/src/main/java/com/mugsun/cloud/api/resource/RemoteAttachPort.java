package com.mugsun.cloud.api.resource;

import com.mugsun.boot.system.spi.AttachPort;
import com.mugsun.boot.system.spi.AttachSummary;
import com.mugsun.cloud.common.inner.InnerTenantScope;

import java.util.Collection;
import java.util.List;

/**
 * 附件登记与头像校验远程实现：非文件服务经内部接口委托文件和短信服务操作附件表。
 */
public class RemoteAttachPort implements AttachPort {

	private final ResourceInnerExchange exchange;

	public RemoteAttachPort(ResourceInnerExchange exchange) {
		this.exchange = exchange;
	}

	@Override
	public AttachSummary findSummaryById(Long id) {
		if (id == null) {
			return null;
		}
		return InnerTenantScope.execute(currentOrAll(), () -> exchange.findAttachSummary(id));
	}

	@Override
	public void deleteBatchByIds(Collection<Long> ids) {
		if (ids == null || ids.isEmpty()) {
			return;
		}
		InnerTenantScope.execute(currentOrAll(), () -> {
			exchange.deleteAttachBatch(List.copyOf(ids));
			return null;
		});
	}

	@Override
	public String resolveBindableAvatarUrl(String avatar, long userId, String tenantId) {
		ResourceInnerExchange.AvatarUrlResult res = InnerTenantScope.execute(InnerTenantScope.ALL,
			() -> exchange.resolveBindableAvatarUrl(avatar, userId, tenantId));
		return res == null ? null : res.url();
	}

	private static String currentOrAll() {
		try {
			String cur = InnerTenantScope.currentTenant();
			return cur == null || cur.isBlank() ? InnerTenantScope.ALL : cur;
		} catch (RuntimeException ignored) {
			return InnerTenantScope.ALL;
		}
	}
}
