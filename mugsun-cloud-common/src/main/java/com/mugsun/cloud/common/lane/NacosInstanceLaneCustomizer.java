package com.mugsun.cloud.common.lane;

import com.alibaba.cloud.nacos.registry.NacosRegistration;
import com.alibaba.cloud.nacos.registry.NacosRegistrationCustomizer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * 在实例向 Nacos 注册时，把 {@link InstanceLane} 里的灰度标记写入 Nacos 实例元数据。
 */
@Component
public class NacosInstanceLaneCustomizer implements NacosRegistrationCustomizer {

	private static final Logger log = LoggerFactory.getLogger(NacosInstanceLaneCustomizer.class);

	private final InstanceLane instanceLane;

	public NacosInstanceLaneCustomizer(InstanceLane instanceLane) {
		this.instanceLane = instanceLane;
	}

	@Override
	public void customize(NacosRegistration registration) {
		String name = instanceLane.name();
		if (name == null) {
			return;
		}
		registration.getMetadata().put(Lanes.METADATA_KEY, name);
		log.info("这个实例是灰度实例，标记 {}：没有标记的请求不会发到这里，只有网关按规则定了这个标记的请求才会", name);
	}
}
