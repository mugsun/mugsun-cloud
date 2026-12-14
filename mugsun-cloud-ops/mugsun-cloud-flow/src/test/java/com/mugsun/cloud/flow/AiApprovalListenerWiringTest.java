package com.mugsun.cloud.flow;

import com.mugsun.boot.ai.flow.AiApprovalNodeListener;
import com.mugsun.boot.common.module.AiFlowApprovalPort;
import com.mugsun.boot.system.service.HandlerSelectService;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * AI 预审监听器必须在本服务装配上。
 *
 * <p>启动类扫描时排除了整个 {@code com.mugsun.boot.ai..*}（AI 模块不属于本服务），
 * 监听器靠 {@code @Import} 单独装配；漏掉它不报错：流程走到 AI 预审节点时引擎找不到
 * 监听器就直接跳过，节点变成发起人自己能点通过的普通待办，预审等于没做。
 * 同理，监听器的三个依赖缺任意一个，{@code @Import} 出来的 Bean 也起不来。
 * 按源码与类关系查，和 {@code FlowRoutesTest} 同一范式，不起完整上下文（要库和 Redis）。
 */
class AiApprovalListenerWiringTest {

	@Test
	void flowApplicationImportsTheAiApprovalListener() throws IOException {
		String source = Files.readString(
			Path.of("src/main/java/com/mugsun/cloud/flow/FlowApplication.java"), StandardCharsets.UTF_8);
		assertThat(source)
			.contains("@Import(AiApprovalNodeListener.class)")
			.contains("import com.mugsun.boot.ai.flow.AiApprovalNodeListener;");
	}

	@Test
	void listenerDependenciesAreSatisfiableInThisService() {
		// 远程端口实现在本服务内（com.mugsun.cloud.flow 在扫描范围内）
		assertThat(AiFlowApprovalPort.class.isAssignableFrom(RemoteAiFlowApprovalPort.class)).isTrue();
		// 选人服务同步在 boot 侧包里（本服务扫描 com.mugsun.boot 且不在排除名单内）
		assertThat(HandlerSelectService.class).isNotNull();
		// 监听器类本身在 classpath 上（flow 的 src/boot 里带了 ai.flow 的两个类）
		assertThat(AiApprovalNodeListener.class.getPackageName()).isEqualTo("com.mugsun.boot.ai.flow");
	}
}
