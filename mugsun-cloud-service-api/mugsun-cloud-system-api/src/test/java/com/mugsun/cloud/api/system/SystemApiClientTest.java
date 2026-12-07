package com.mugsun.cloud.api.system;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.NullNode;
import com.mugsun.cloud.common.inner.InnerClient;
import com.mugsun.cloud.common.inner.InnerPaths;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class SystemApiClientTest {

	private final ObjectMapper mapper = new ObjectMapper();
	private final InnerClient innerClient = mock(InnerClient.class);
	private final SystemApiClient apiClient = new SystemApiClient(innerClient, "mugsun-system");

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
		verifyNoInteractions(innerClient);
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
	@SuppressWarnings("unchecked")
	void fallbackMethodsReturnNullOrEmpty() {
		when(innerClient.callOrDefault(eq("mugsun-system"), eq(InnerPaths.SYSTEM_USER_SUMMARY), any(), any(Supplier.class)))
			.thenReturn(NullNode.getInstance());
		when(innerClient.callOrDefault(eq("mugsun-system"), eq(InnerPaths.SYSTEM_DICT_ITEMS), any(), any(Supplier.class)))
			.thenReturn(NullNode.getInstance());

		assertThat(apiClient.findUserOrNull(1L)).isNull();
		assertThat(apiClient.listDictItemsOrEmpty("user_sex")).isEmpty();
	}
}
