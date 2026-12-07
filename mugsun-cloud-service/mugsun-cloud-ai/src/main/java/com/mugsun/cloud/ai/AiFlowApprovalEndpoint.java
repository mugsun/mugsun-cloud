package com.mugsun.cloud.ai;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mugsun.boot.ai.flow.AiApprovalConstants;
import com.mugsun.boot.ai.flow.LocalAiFlowApprovalPort;
import com.mugsun.boot.common.module.AiFlowApprovalPort;
import com.mugsun.cloud.common.inner.InnerCall;
import com.mugsun.cloud.common.inner.InnerEndpoint;
import com.mugsun.cloud.common.inner.InnerPaths;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 内部接口：执行审批流 AI 预审节点绑定的 AI 应用，由审批流服务经内部调用触发。
 */
@Component
public class AiFlowApprovalEndpoint implements InnerEndpoint {

	private final LocalAiFlowApprovalPort localPort;
	private final ObjectMapper objectMapper;

	public AiFlowApprovalEndpoint(LocalAiFlowApprovalPort localPort, ObjectMapper objectMapper) {
		this.localPort = localPort;
		this.objectMapper = objectMapper;
	}

	@Override
	public String path() {
		return InnerPaths.AI_FLOW_APPROVAL;
	}

	@Override
	public Object handle(InnerCall call) {
		JsonNode body = call.body();
		Long aiFlowId = readLong(body, "aiFlowId");
		Long initiatorId = readLong(body, "initiatorId");
		long timeoutMs = body != null && body.hasNonNull("timeoutMs")
			? body.get("timeoutMs").asLong(AiApprovalConstants.DEFAULT_TIMEOUT_MS)
			: AiApprovalConstants.DEFAULT_TIMEOUT_MS;
		Map<String, Object> input = Map.of();
		if (body != null && body.hasNonNull("input") && body.get("input").isObject()) {
			input = objectMapper.convertValue(body.get("input"), new TypeReference<>() {
			});
		}
		AiFlowApprovalPort.RunResult result = localPort.execute(aiFlowId, call.tenant(), initiatorId, input, timeoutMs);
		Map<String, Object> response = new LinkedHashMap<>();
		response.put("ok", result.ok());
		response.put("runId", result.runId());
		response.put("errorCode", result.errorCode());
		response.put("errorMsg", result.errorMsg());
		response.put("vars", result.vars());
		return response;
	}

	private static Long readLong(JsonNode body, String field) {
		if (body == null || !body.hasNonNull(field)) {
			return null;
		}
		JsonNode node = body.get(field);
		if (node.canConvertToLong()) {
			return node.asLong();
		}
		try {
			return Long.valueOf(node.asText().trim());
		} catch (NumberFormatException ignored) {
			return null;
		}
	}
}
