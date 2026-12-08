package com.mugsun.cloud.api.scope;

import com.mugsun.boot.message.spi.MessageSendPort;
import com.mugsun.cloud.common.inner.InnerTenantScope;

import java.util.List;

/**
 * 站内信系统消息发送远程实现：非 system 业务服务委托 system 服务落库并推送站内信。
 */
public class RemoteMessageSendPort implements MessageSendPort {

	private final ScopeInnerExchange exchange;

	public RemoteMessageSendPort(ScopeInnerExchange exchange) {
		this.exchange = exchange;
	}

	@Override
	public void sendSystem(String title, String content, String type, List<Long> recipientIds) {
		if (recipientIds == null || recipientIds.isEmpty()) {
			return;
		}
		String tenant = currentOrAll();
		InnerTenantScope.execute(tenant, () -> {
			exchange.sendSystemMessage(title, content, type, recipientIds);
			return null;
		});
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
