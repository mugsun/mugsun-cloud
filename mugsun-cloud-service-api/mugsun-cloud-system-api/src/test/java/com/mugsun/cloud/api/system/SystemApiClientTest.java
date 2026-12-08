package com.mugsun.cloud.api.system;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mugsun.cloud.common.inner.InnerCallException;
import com.mugsun.cloud.common.inner.InnerClient;
import com.mugsun.cloud.common.inner.InnerPaths;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SystemApiClientTest {

	private final ObjectMapper mapper = new ObjectMapper();
	private final InnerClient innerClient = mock(InnerClient.class);
	private final SystemApiClient apiClient;

	SystemApiClientTest() {
		when(innerClient.objectMapper()).thenReturn(mapper);
		this.apiClient = new SystemApiClient(innerClient, "mugsun-system");
	}

	@Test
	void readsUserSummary() throws Exception {
		JsonNode node = mapper.readTree("{\"id\":1001,\"username\":\"alice\",\"nickname\":\"爱丽丝\",\"deptId\":10,\"status\":1}");
		when(innerClient.call("mugsun-system", InnerPaths.SYSTEM_USER_SUMMARY, Map.of("userId", 1001L)))
			.thenReturn(node);

		SystemApi.UserSummary user = apiClient.findUser(1001L);
		assertThat(user).isEqualTo(new SystemApi.UserSummary(1001L, "alice", "爱丽丝", 10L, 1));
	}

	@Test
	void nullUserIdSkipsRemoteCall() {
		assertThat(apiClient.findUser(null)).isNull();
		assertThat(apiClient.listDictItems("  ")).isEmpty();
		verify(innerClient, never()).call(any(), any(), any());
	}

	@Test
	void readsDictItemsList() throws Exception {
		JsonNode node = mapper.readTree("[{\"code\":\"user_sex\",\"dictKey\":\"1\",\"dictValue\":\"男\",\"sort\":1},"
			+ "{\"code\":\"user_sex\",\"dictKey\":\"2\",\"dictValue\":\"女\",\"sort\":2}]");
		when(innerClient.call("mugsun-system", InnerPaths.SYSTEM_DICT_ITEMS, Map.of("code", "user_sex")))
			.thenReturn(node);

		List<SystemApi.DictItem> items = apiClient.listDictItems("user_sex");
		assertThat(items).containsExactly(
			new SystemApi.DictItem("user_sex", "1", "男", 1),
			new SystemApi.DictItem("user_sex", "2", "女", 2));
	}

	@Test
	void fallbackMethodsReturnNullOrEmptyOnInnerFailure() {
		when(innerClient.call(eq("mugsun-system"), eq(InnerPaths.SYSTEM_USER_SUMMARY), any()))
			.thenThrow(new InnerCallException(InnerCallException.Kind.BREAKER_OPEN, "open"));
		when(innerClient.call(eq("mugsun-system"), eq(InnerPaths.SYSTEM_DICT_ITEMS), any()))
			.thenThrow(new InnerCallException(InnerCallException.Kind.NO_INSTANCE, "down"));

		assertThat(apiClient.findUserOrNull(1L)).isNull();
		assertThat(apiClient.listDictItemsOrEmpty("user_sex")).isEmpty();
	}

	@Test
	void systemApiClasspathHasZeroDbAndEntityBloat() {
		ClassLoader cl = getClass().getClassLoader();
		assertAbsent(cl, "org.apache.ibatis.session.SqlSession");
		assertAbsent(cl, "org.flywaydb.core.Flyway");
		assertAbsent(cl, "org.postgresql.Driver");
		assertAbsent(cl, "com.alibaba.cloud.nacos.registry.NacosRegistration");
		assertAbsent(cl, "com.mugsun.boot.system.entity.SysUser");
	}

	private static void assertAbsent(ClassLoader cl, String className) {
		try {
			Class.forName(className, false, cl);
			throw new AssertionError("*-api 模块不应该把 " + className + " 带进类路径");
		} catch (ClassNotFoundException expected) {
			// 预期：零数据库与业务实体依赖
		}
	}
}
