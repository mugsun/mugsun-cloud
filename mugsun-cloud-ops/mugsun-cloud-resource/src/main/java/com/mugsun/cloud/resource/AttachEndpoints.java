package com.mugsun.cloud.resource;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mugsun.boot.system.spi.AttachPort;
import com.mugsun.cloud.common.inner.InnerEndpoint;
import com.mugsun.cloud.common.inner.InnerPaths;
import com.mugsun.cloud.rpc.TypedInnerEndpoint;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;
import java.util.Map;

/**
 * 文件和短信服务附件内部端点：承接系统服务的反馈附件查询/批量删除以及登录服务的头像附件归属校验。
 */
@Configuration
public class AttachEndpoints {

	/** 按附件编号查询请求体 */
	public record IdRequest(Long id) {
	}

	/** 批量删除附件请求体 */
	public record IdsRequest(List<Long> ids) {
	}

	/** 头像绑定校验请求体 */
	public record BindAvatarRequest(String avatar, long userId, String tenantId) {
	}

	/** 规范头像地址响应体 */
	public record AvatarUrlResponse(String url) {
	}

	@Bean
	public InnerEndpoint attachSummaryEndpoint(AttachPort attachPort, ObjectMapper mapper) {
		return TypedInnerEndpoint.of(InnerPaths.RESOURCE_ATTACH_SUMMARY, IdRequest.class, mapper,
			req -> attachPort.findSummaryById(req.id()));
	}

	@Bean
	public InnerEndpoint attachDeleteBatchEndpoint(AttachPort attachPort, ObjectMapper mapper) {
		return TypedInnerEndpoint.of(InnerPaths.RESOURCE_ATTACH_DELETE_BATCH, IdsRequest.class, mapper, req -> {
			attachPort.deleteBatchByIds(req.ids());
			return Map.of("ok", true);
		});
	}

	@Bean
	public InnerEndpoint attachBindAvatarEndpoint(AttachPort attachPort, ObjectMapper mapper) {
		return TypedInnerEndpoint.of(InnerPaths.RESOURCE_ATTACH_BIND_AVATAR, BindAvatarRequest.class, mapper,
			req -> new AvatarUrlResponse(attachPort.resolveBindableAvatarUrl(req.avatar(), req.userId(), req.tenantId())));
	}
}
