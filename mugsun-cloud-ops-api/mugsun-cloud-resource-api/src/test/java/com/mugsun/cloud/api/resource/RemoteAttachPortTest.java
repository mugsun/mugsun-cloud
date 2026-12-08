package com.mugsun.cloud.api.resource;

import com.mugsun.boot.system.spi.AttachSummary;
import com.mugsun.cloud.common.inner.InnerTenantScope;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class RemoteAttachPortTest {

	@Test
	void forwardsSummaryDeleteAndAvatarBind() {
		ResourceInnerExchange exchange = mock(ResourceInnerExchange.class);
		AttachSummary summary = new AttachSummary(10L, "pic.png", "/u", "public", "public/avatar/", 7L, "000000");
		when(exchange.findAttachSummary(10L)).thenReturn(summary);
		AtomicReference<String> bindTenant = new AtomicReference<>();
		when(exchange.resolveBindableAvatarUrl("/auth/avatar/raw/10", 7L, "000000")).thenAnswer(inv -> {
			bindTenant.set(InnerTenantScope.currentTenant());
			return new ResourceInnerExchange.AvatarUrlResult("/auth/avatar/raw/10");
		});

		RemoteAttachPort port = new RemoteAttachPort(exchange);
		assertThat(port.findSummaryById(10L)).isEqualTo(summary);
		port.deleteBatchByIds(List.of(10L, 11L));
		verify(exchange).deleteAttachBatch(List.of(10L, 11L));
		assertThat(port.resolveBindableAvatarUrl("/auth/avatar/raw/10", 7L, "000000")).isEqualTo("/auth/avatar/raw/10");
		assertThat(bindTenant.get()).isEqualTo(InnerTenantScope.ALL);
	}

	@Test
	void skipsNullOrEmptyInputs() {
		ResourceInnerExchange exchange = mock(ResourceInnerExchange.class);
		RemoteAttachPort port = new RemoteAttachPort(exchange);
		assertThat(port.findSummaryById(null)).isNull();
		port.deleteBatchByIds(List.of());
		verifyNoInteractions(exchange);
	}
}
