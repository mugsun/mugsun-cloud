package com.mugsun.cloud.common.lane;

import com.alibaba.cloud.nacos.registry.NacosRegistration;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class NacosInstanceLaneCustomizerTest {

	@Test
	void baseInstanceRegistersNothingExtra() {
		Map<String, String> metadata = new HashMap<>(Map.of("preserved.register.source", "SPRING_CLOUD"));
		new NacosInstanceLaneCustomizer(new InstanceLane("")).customize(registrationWith(metadata));
		assertThat(metadata).containsOnlyKeys("preserved.register.source");
	}

	@Test
	void configuredLaneGoesIntoTheRegistrationMetadata() {
		Map<String, String> metadata = new HashMap<>(Map.of("preserved.register.source", "SPRING_CLOUD"));
		new NacosInstanceLaneCustomizer(new InstanceLane(" canary ")).customize(registrationWith(metadata));
		assertThat(metadata).containsEntry(Lanes.METADATA_KEY, "canary").containsKey("preserved.register.source");
	}

	private static NacosRegistration registrationWith(Map<String, String> metadata) {
		NacosRegistration registration = mock(NacosRegistration.class);
		when(registration.getMetadata()).thenReturn(metadata);
		return registration;
	}
}
