package com.mugsun.cloud.system;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mugsun.boot.system.entity.SysDict;
import com.mugsun.boot.system.entity.SysUser;
import com.mugsun.boot.system.mapper.SysUserMapper;
import com.mugsun.boot.system.service.DictService;
import com.mugsun.cloud.common.inner.InnerCall;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SystemInnerEndpointsTest {

	private final ObjectMapper mapper = new ObjectMapper();

	@Test
	@SuppressWarnings("unchecked")
	void userSummaryExcludesSensitiveFields() throws Exception {
		SysUserMapper userMapper = mock(SysUserMapper.class);
		SysUser user = new SysUser();
		user.setId(42L);
		user.setUsername("bob");
		user.setNickname("鲍勃");
		user.setDeptId(7L);
		user.setStatus(1);
		user.setPassword("{bcrypt}secret");
		user.setPhone("13800138000");
		user.setIdCard("110101199001011234");
		when(userMapper.selectOneById(42L)).thenReturn(user);

		UserSummaryEndpoint endpoint = new UserSummaryEndpoint(userMapper);
		Object result = endpoint.handle(new InnerCall("mugsun-demo", "000000", mapper.readTree("{\"userId\":42}")));

		Map<String, Object> map = (Map<String, Object>) result;
		assertThat(map).containsOnlyKeys("id", "username", "nickname", "deptId", "status");
		assertThat(map.get("username")).isEqualTo("bob");
		assertThat(map.get("nickname")).isEqualTo("鲍勃");
	}

	@Test
	@SuppressWarnings("unchecked")
	void dictItemsReturnsItemsForCode() throws Exception {
		DictService dictService = mock(DictService.class);
		SysDict d = new SysDict();
		d.setCode("order_status");
		d.setDictKey("PAID");
		d.setDictValue("已支付");
		d.setSort(10);
		when(dictService.listItems("order_status")).thenReturn(List.of(d));

		DictItemsEndpoint endpoint = new DictItemsEndpoint(dictService);
		Object result = endpoint.handle(new InnerCall("mugsun-demo", "000000", mapper.readTree("{\"code\":\"order_status\"}")));

		List<Map<String, Object>> list = (List<Map<String, Object>>) result;
		assertThat(list).hasSize(1);
		assertThat(list.get(0)).containsEntry("dictKey", "PAID").containsEntry("dictValue", "已支付");
	}
}
