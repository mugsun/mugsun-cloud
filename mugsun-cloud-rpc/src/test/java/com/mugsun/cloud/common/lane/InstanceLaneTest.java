package com.mugsun.cloud.common.lane;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class InstanceLaneTest {

	@ParameterizedTest
	@ValueSource(strings = {"", " ", "\t"})
	void notConfiguredMeansABaseInstance(String configured) {
		assertThat(new InstanceLane(configured).name()).isNull();
	}

	@Test
	void missingPropertyMeansABaseInstance() {
		assertThat(new InstanceLane(null).name()).isNull();
	}

	@Test
	void configuredLaneTrimsWhitespace() {
		assertThat(new InstanceLane(" canary ").name()).isEqualTo("canary");
	}

	/** 写错的标记和谁都对不上，实例会一直收不到请求：启动时就报出来 */
	@ParameterizedTest
	@ValueSource(strings = {"Canary", "-canary", "can ary", "can_ary", "灰度", "a,b", "abcdefghijklmnopqrstuvwxyz0123456"})
	void malformedLaneRefusesToStart(String configured) {
		assertThatThrownBy(() -> new InstanceLane(configured))
			.isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("MUGSUN_LANE")
			.hasMessageContaining(configured);
	}

	@Test
	void theNameBaseIsReserved() {
		assertThatThrownBy(() -> new InstanceLane("base"))
			.isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("MUGSUN_LANE")
			.hasMessageContaining("base");
	}
}
