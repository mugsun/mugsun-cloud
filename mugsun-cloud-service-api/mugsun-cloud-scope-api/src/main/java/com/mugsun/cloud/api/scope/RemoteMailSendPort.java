package com.mugsun.cloud.api.scope;

import com.mugsun.boot.mail.spi.MailSendPort;
import com.mugsun.cloud.common.inner.InnerTenantScope;

import java.util.Map;

/**
 * 模板邮件远程发送实现：auth 服务找回密码与双因子登录时委托 system 服务发送邮件，消除跨服务复制邮件模板表。
 */
public class RemoteMailSendPort implements MailSendPort {

	private final ScopeInnerExchange exchange;

	public RemoteMailSendPort(ScopeInnerExchange exchange) {
		this.exchange = exchange;
	}

	@Override
	public boolean isConfigured() {
		ScopeInnerExchange.FlagResult res = InnerTenantScope.execute(InnerTenantScope.ALL, exchange::isMailConfigured);
		return res != null && res.value();
	}

	@Override
	public String sendByTemplate(String to, String code, Map<String, String> params) {
		ScopeInnerExchange.TextResult res = InnerTenantScope.execute(InnerTenantScope.ALL,
			() -> exchange.sendMailByTemplate(to, code, params == null ? Map.of() : params));
		return res == null ? null : res.value();
	}
}
