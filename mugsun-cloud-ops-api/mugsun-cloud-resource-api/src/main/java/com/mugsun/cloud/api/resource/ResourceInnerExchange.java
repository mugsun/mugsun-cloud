package com.mugsun.cloud.api.resource;

import com.mugsun.boot.system.spi.AttachSummary;
import com.mugsun.cloud.common.inner.InnerPaths;
import com.mugsun.cloud.rpc.InnerExchange;
import com.mugsun.cloud.rpc.InnerMethod;
import com.mugsun.cloud.rpc.InnerParam;

import java.util.List;

/**
 * 文件和短信服务附件声明式内部调用契约：承接附件摘要查询、批量删除与头像归属校验。
 */
@InnerExchange(service = "mugsun-resource", serviceProperty = ResourceApiAutoConfiguration.SERVICE_ID_KEY)
public interface ResourceInnerExchange {

	/** 规范头像地址响应对象 */
	record AvatarUrlResult(String url) {
	}

	/** 按编号查询附件摘要 */
	@InnerMethod(InnerPaths.RESOURCE_ATTACH_SUMMARY)
	AttachSummary findAttachSummary(@InnerParam("id") Long id);

	/** 批量删除附件登记 */
	@InnerMethod(InnerPaths.RESOURCE_ATTACH_DELETE_BATCH)
	void deleteAttachBatch(@InnerParam("ids") List<Long> ids);

	/** 校验头像附件归属并返回应写入用户表的规范地址 */
	@InnerMethod(InnerPaths.RESOURCE_ATTACH_BIND_AVATAR)
	AvatarUrlResult resolveBindableAvatarUrl(@InnerParam("avatar") String avatar,
											 @InnerParam("userId") long userId,
											 @InnerParam("tenantId") String tenantId);
}
