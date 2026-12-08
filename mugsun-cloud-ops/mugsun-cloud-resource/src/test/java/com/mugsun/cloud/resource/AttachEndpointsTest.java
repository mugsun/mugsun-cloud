package com.mugsun.cloud.resource;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mugsun.boot.system.spi.AttachPort;
import com.mugsun.boot.system.spi.AttachSummary;
import com.mugsun.cloud.common.inner.InnerCall;
import com.mugsun.cloud.common.inner.InnerPaths;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AttachEndpointsTest {

	private final ObjectMapper mapper = new ObjectMapper();
	private final AttachEndpoints endpoints = new AttachEndpoints();

	@Test
	void delegatesAttachOperationsToLocalPort() {
		AttachPort port = mock(AttachPort.class);
		AttachSummary summary = new AttachSummary(1L, "a.png", "/u", "public", "public/avatar/", 2L, "000000");
		when(port.findSummaryById(1L)).thenReturn(summary);
		when(port.resolveBindableAvatarUrl("/auth/avatar/raw/1", 2L, "000000")).thenReturn("/auth/avatar/raw/1");

		var sumEp = endpoints.attachSummaryEndpoint(port, mapper);
		assertThat(sumEp.path()).isEqualTo(InnerPaths.RESOURCE_ATTACH_SUMMARY);
		assertThat(sumEp.handle(call(Map.of("id", 1L)))).isEqualTo(summary);

		var delEp = endpoints.attachDeleteBatchEndpoint(port, mapper);
		assertThat(delEp.path()).isEqualTo(InnerPaths.RESOURCE_ATTACH_DELETE_BATCH);
		delEp.handle(call(Map.of("ids", List.of(1L, 2L))));
		verify(port).deleteBatchByIds(List.of(1L, 2L));

		var bindEp = endpoints.attachBindAvatarEndpoint(port, mapper);
		assertThat(bindEp.path()).isEqualTo(InnerPaths.RESOURCE_ATTACH_BIND_AVATAR);
		assertThat(bindEp.handle(call(Map.of("avatar", "/auth/avatar/raw/1", "userId", 2L, "tenantId", "000000"))))
			.isEqualTo(new AttachEndpoints.AvatarUrlResponse("/auth/avatar/raw/1"));
	}

	private InnerCall call(Object body) {
		return new InnerCall("mugsun-system", "000000", mapper.valueToTree(body));
	}
}
