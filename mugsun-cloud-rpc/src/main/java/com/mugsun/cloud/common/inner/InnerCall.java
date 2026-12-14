package com.mugsun.cloud.common.inner;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * 一次已经验签通过的内部调用。
 *
 * @param caller 调用方的服务名。配了专属密钥（caller-secrets）的调用方冒充不了别人，名字可作授权依据；
 *               只用共用密钥时它只是自称，授权判断须另靠路径白名单（核-16）
 * @param tenant 调用方那边生效的租户编号；{@code -1} 表示不按租户过滤（平台管理员切到了「全部租户」）
 * @param body   请求体；调用方没传时是一个空对象
 */
public record InnerCall(String caller, String tenant, JsonNode body) {
}
