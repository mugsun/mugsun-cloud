package com.mugsun.cloud.api.scope;

import com.mugsun.boot.feedback.spi.FeedbackAttachRef;
import com.mugsun.boot.feedback.spi.FeedbackLookupPort;
import com.mugsun.cloud.common.inner.InnerTenantScope;

/**
 * 意见反馈附件关联远程查询实现：文件和短信服务读取反馈附件时向 system 服务校验反馈归属。
 */
public class RemoteFeedbackLookupPort implements FeedbackLookupPort {

	private final ScopeInnerExchange exchange;

	public RemoteFeedbackLookupPort(ScopeInnerExchange exchange) {
		this.exchange = exchange;
	}

	@Override
	public FeedbackAttachRef findAttachRef(Long feedbackId) {
		if (feedbackId == null) {
			return null;
		}
		return InnerTenantScope.execute(InnerTenantScope.ALL, () -> exchange.findFeedbackAttachRef(feedbackId));
	}
}
