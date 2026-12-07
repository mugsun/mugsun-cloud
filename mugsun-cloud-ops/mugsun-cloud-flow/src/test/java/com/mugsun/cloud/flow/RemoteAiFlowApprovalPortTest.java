package com.mugsun.cloud.flow;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mugsun.boot.ai.flow.AiApprovalConstants;
import com.mugsun.boot.common.module.AiFlowApprovalPort;
import com.mugsun.cloud.common.inner.InnerCallException;
import com.mugsun.cloud.common.inner.InnerClient;
import com.mugsun.cloud.common.inner.InnerPaths;
import com.mugsun.cloud.common.inner.ServiceNames;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RemoteAiFlowApprovalPortTest {

	private final ObjectMapper mapper = new ObjectMapper();
	private final InnerClient innerClient = mock(InnerClient.class);
	private final ServiceNames services = new ServiceNames("mugsun-gis", "mugsun-track", "mugsun-ai");
	private final RemoteAiFlowApprovalPort port = new RemoteAiFlowApprovalPort(innerClient, services, mapper);

	@Test
	void forwardsToAiServiceAndParsesSuccessResult() throws Exception {
		JsonNode resp = mapper.readTree("{\"ok\":true,\"runId\":88,\"vars\":{\"ai_pass\":true,\"ai_summary\":\"通过\"}}");
		when(innerClient.call(eq("mugsun-ai"), eq(InnerPaths.AI_FLOW_APPROVAL), any(), any(Duration.class)))
			.thenReturn(resp);

		AiFlowApprovalPort.RunResult result = port.execute(7L, "000000", 1L, Map.of("reason", "出差"), 30_000L);

		assertThat(result.ok()).isTrue();
		assertThat(result.runId()).isEqualTo(88L);
		assertThat(result.vars()).containsEntry("ai_pass", true).containsEntry("ai_summary", "通过");
	}

	@Test
	void returnsFailureWhenAiServiceUnavailable() {
		when(innerClient.call(eq("mugsun-ai"), eq(InnerPaths.AI_FLOW_APPROVAL), any(), any(Duration.class)))
			.thenThrow(new InnerCallException(InnerCallException.Kind.NO_INSTANCE, "offline"));

		AiFlowApprovalPort.RunResult result = port.execute(7L, "000000", 1L, Map.of(), 30_000L);

		assertThat(result.ok()).isFalse();
		assertThat(result.errorCode()).isEqualTo(AiApprovalConstants.ERR_EXECUTE);
		assertThat(result.errorMsg()).contains("暂时不可用");
	}
}
