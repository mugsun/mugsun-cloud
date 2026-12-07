package com.mugsun.cloud.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mugsun.boot.ai.flow.LocalAiFlowApprovalPort;
import com.mugsun.boot.common.module.AiFlowApprovalPort;
import com.mugsun.cloud.common.inner.InnerCall;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AiFlowApprovalEndpointTest {

	private final ObjectMapper mapper = new ObjectMapper();

	@Test
	@SuppressWarnings("unchecked")
	void delegatesToLocalPortWithCallTenant() throws Exception {
		LocalAiFlowApprovalPort localPort = mock(LocalAiFlowApprovalPort.class);
		when(localPort.execute(12L, "T001", 9L, Map.of("amount", 500), 60_000L))
			.thenReturn(AiFlowApprovalPort.RunResult.success(99L, Map.of("ai_pass", true)));

		AiFlowApprovalEndpoint endpoint = new AiFlowApprovalEndpoint(localPort, mapper);
		Object out = endpoint.handle(new InnerCall("mugsun-flow", "T001",
			mapper.readTree("{\"aiFlowId\":12,\"initiatorId\":9,\"timeoutMs\":60000,\"input\":{\"amount\":500}}")));

		Map<String, Object> map = (Map<String, Object>) out;
		assertThat(map).containsEntry("ok", true).containsEntry("runId", 99L);
		assertThat((Map<String, Object>) map.get("vars")).containsEntry("ai_pass", true);
	}
}
