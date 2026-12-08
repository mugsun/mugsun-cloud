package com.mugsun.cloud.api.system;

import com.mugsun.cloud.common.inner.InnerPaths;
import com.mugsun.cloud.rpc.InnerExchange;
import com.mugsun.cloud.rpc.InnerFallback;
import com.mugsun.cloud.rpc.InnerMethod;
import com.mugsun.cloud.rpc.InnerParam;

import java.util.List;
import java.util.Optional;

/**
 * system 服务声明式内部调用契约：基于 {@link InnerExchange} 自动完成参数序列化、HMAC 验签与强类型反序列化。
 */
@InnerExchange(service = "mugsun-system", serviceProperty = SystemApiAutoConfiguration.SERVICE_ID_KEY)
public interface SystemInnerExchange {

	/** 按编号查询当前租户下的用户非敏感摘要；失败抛异常 */
	@InnerMethod(InnerPaths.SYSTEM_USER_SUMMARY)
	Optional<SystemApi.UserSummary> findUser(@InnerParam(SystemApi.USER_ID) Long userId);

	/** 查询用户摘要；system 不可用或触发熔断时自动降级返回空 */
	@InnerMethod(value = InnerPaths.SYSTEM_USER_SUMMARY, fallback = InnerFallback.EMPTY)
	Optional<SystemApi.UserSummary> findUserOrEmpty(@InnerParam(SystemApi.USER_ID) Long userId);

	/** 按字典编码查询字典项列表；失败抛异常 */
	@InnerMethod(InnerPaths.SYSTEM_DICT_ITEMS)
	List<SystemApi.DictItem> listDictItems(@InnerParam(SystemApi.DICT_CODE) String code);

	/** 查询字典项列表；system 不可用或触发熔断时自动降级返回空列表 */
	@InnerMethod(value = InnerPaths.SYSTEM_DICT_ITEMS, fallback = InnerFallback.EMPTY)
	List<SystemApi.DictItem> listDictItemsOrEmpty(@InnerParam(SystemApi.DICT_CODE) String code);
}
