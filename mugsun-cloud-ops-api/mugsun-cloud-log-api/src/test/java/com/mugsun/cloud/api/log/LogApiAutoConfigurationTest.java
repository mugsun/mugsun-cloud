package com.mugsun.cloud.api.log;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mugsun.boot.log.spi.ApiLogSink;
import com.mugsun.boot.log.spi.DataAuditSink;
import com.mugsun.boot.log.spi.ErrorLogSink;
import com.mugsun.boot.log.spi.LogCleanPort;
import com.mugsun.boot.log.spi.LoginLogSink;
import com.mugsun.boot.log.spi.OperLogSink;
import com.mugsun.boot.log.spi.UsualLogSink;
import com.mugsun.cloud.common.inner.InnerClient;
import com.mugsun.cloud.rpc.InnerExchangeFactory;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class LogApiAutoConfigurationTest {

	private final ApplicationContextRunner runner = new ApplicationContextRunner()
		.withConfiguration(AutoConfigurations.of(LogApiAutoConfiguration.class,
			com.mugsun.cloud.rpc.MugsunCloudRpcAutoConfiguration.class))
		.withBean(InnerClient.class, () -> mock(InnerClient.class))
		.withBean(ObjectMapper.class, ObjectMapper::new);

	@Test
	void registersAllRemoteSinksWhenNoLocalBeanPresent() {
		runner.run(ctx -> {
			assertThat(ctx).hasSingleBean(LogInnerExchange.class);
			assertThat(ctx).hasSingleBean(LogDispatchExecutor.class);
			assertThat(ctx.getBean(OperLogSink.class)).isInstanceOf(RemoteOperLogSink.class);
			assertThat(ctx.getBean(ApiLogSink.class)).isInstanceOf(RemoteApiLogSink.class);
			assertThat(ctx.getBean(ErrorLogSink.class)).isInstanceOf(RemoteErrorLogSink.class);
			assertThat(ctx.getBean(LoginLogSink.class)).isInstanceOf(RemoteLoginLogSink.class);
			assertThat(ctx.getBean(UsualLogSink.class)).isInstanceOf(RemoteUsualLogSink.class);
			assertThat(ctx.getBean(DataAuditSink.class)).isInstanceOf(RemoteDataAuditSink.class);
			assertThat(ctx.getBean(LogCleanPort.class)).isInstanceOf(RemoteLogCleanPort.class);
		});
	}

	@Test
	void backsOffWhenLocalSinksExistInLogService() {
		OperLogSink localOper = entry -> {};
		LogCleanPort localClean = (a, o) -> Map.of();
		runner.withBean("localOper", OperLogSink.class, () -> localOper)
			.withBean("localClean", LogCleanPort.class, () -> localClean)
			.run(ctx -> {
				assertThat(ctx.getBean(OperLogSink.class)).isSameAs(localOper);
				assertThat(ctx.getBean(LogCleanPort.class)).isSameAs(localClean);
				assertThat(ctx.getBean(ApiLogSink.class)).isInstanceOf(RemoteApiLogSink.class);
			});
	}
}
