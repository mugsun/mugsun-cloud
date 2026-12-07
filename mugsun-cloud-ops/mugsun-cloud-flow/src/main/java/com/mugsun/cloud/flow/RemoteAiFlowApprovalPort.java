package com.mugsun.cloud.flow;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mugsun.boot.ai.flow.AiApprovalConstants;
import com.mugsun.boot.common.module.AiFlowApprovalPort;
import com.mugsun.boot.tenant.TenantContext;
import com.mugsun.cloud.common.inner.InnerCallException;
import com.mugsun.cloud.common.inner.InnerClient;
import com.mugsun.cloud.common.inner.InnerPaths;
import com.mugsun.cloud.common.inner.ServiceNames;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 审批流 AI 预审节点的远程端口实现：经内部接口请 ai 服务执行已发布的 AI 应用。
 */
@Component
public class RemoteAiFlowApprovalPort implements AiFlowApprovalPort {

	private static final Logger log = LoggerFactory.getLogger(RemoteAiFlowApprovalPort.class);

	private final InnerClient client;
	private final ServiceNames services;
	private final ObjectMapper objectMapper;

	public RemoteAiFlowApprovalPort(InnerClient client, ServiceNames services, ObjectMapper objectMapper) {
		this.client = client;
		this.services = services;
		this.objectMapper = objectMapper;
	}

	@Override
	public RunResult execute(Long aiFlowId, String tenantId, Long initiatorId, Map<String, Object> input, long timeoutMs) {
		if (aiFlowId == null) {
			return RunResult.failure(null, AiApprovalConstants.ERR_APP_MISSING, "未绑定 AI 应用");
		}
		if (tenantId == null || tenantId.isBlank()) {
			return RunResult.failure(null, AiApprovalConstants.ERR_TENANT_DENIED, "租户为空，AI 预审没有运行");
		}
		long clamped = AiApprovalConstants.clampTimeoutMs(timeoutMs);
		Map<String, Object> payload = new LinkedHashMap<>();
		payload.put("aiFlowId", aiFlowId);
		payload.put("initiatorId", initiatorId);
		payload.put("timeoutMs", clamped);
		payload.put("input", input == null ? Map.of() : input);

		try {
			JsonNode response = TenantContext.execute(tenantId, () ->
				client.call(services.ai(), InnerPaths.AI_FLOW_APPROVAL, payload,
					Duration.ofMillis(clamped + 5_000L)));
			return parseResult(response);
		} catch (InnerCallException e) {
			log.warn("调用 AI 预审接口失败（{}）：{}", e.kind(), e.getMessage());
			String msg = e.kind() == InnerCallException.Kind.BUSY
				? "AI 服务正忙，请稍后再试"
				: "AI 服务暂时不可用，AI 预审未执行";
			return RunResult.failure(null, AiApprovalConstants.ERR_EXECUTE, msg);
		} catch (RuntimeException e) {
			log.warn("调用 AI 预审接口异常：{}", e.toString());
			return RunResult.failure(null, AiApprovalConstants.ERR_EXECUTE,
				e.getMessage() == null ? "AI 预审调用失败" : e.getMessage());
		}
	}

	private RunResult parseResult(JsonNode node) {
		if (node == null || !node.isObject()) {
			return RunResult.failure(null, AiApprovalConstants.ERR_EXECUTE, "AI 服务返回格式异常");
		}
		boolean ok = node.path("ok").asBoolean(false);
		Long runId = node.hasNonNull("runId") && node.get("runId").canConvertToLong()
			? node.get("runId").asLong() : null;
		if (!ok) {
			String code = node.path("errorCode").asText(AiApprovalConstants.ERR_EXECUTE);
			String msg = node.path("errorMsg").asText("AI 预审失败");
			return RunResult.failure(runId, code, msg);
		}
		Map<String, Object> vars = Map.of();
		if (node.hasNonNull("vars") && node.get("vars").isObject()) {
			vars = objectMapper.convertValue(node.get("vars"), new TypeReference<>() {
			});
		}
		return RunResult.success(runId, vars);
	}
}
