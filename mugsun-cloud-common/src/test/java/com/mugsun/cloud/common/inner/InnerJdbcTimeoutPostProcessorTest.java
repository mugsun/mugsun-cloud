package com.mugsun.cloud.common.inner;

import com.mybatisflex.core.datasource.FlexDataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.Statement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class InnerJdbcTimeoutPostProcessorTest {

	private final InnerJdbcTimeoutPostProcessor processor = new InnerJdbcTimeoutPostProcessor();

	@AfterEach
	void clearDeadline() {
		InnerDeadline.clear();
	}

	@Test
	void preservesFlexDataSourceConcreteType() throws Exception {
		DataSource inner = mock(DataSource.class);
		Connection conn = mock(Connection.class);
		java.sql.DatabaseMetaData meta = mock(java.sql.DatabaseMetaData.class);
		when(inner.getConnection()).thenReturn(conn);
		when(conn.getMetaData()).thenReturn(meta);
		when(meta.getURL()).thenReturn("jdbc:postgresql://localhost:5432/mugsun");
		FlexDataSource flex = new FlexDataSource("primary", inner);

		Object wrapped = processor.postProcessAfterInitialization(flex, "dataSource");
		assertThat(wrapped).isInstanceOf(FlexDataSource.class);
	}

	@Test
	void returnsRawConnectionWhenNotInsideInnerCall() throws Exception {
		DataSource delegate = mock(DataSource.class);
		Connection raw = mock(Connection.class);
		when(delegate.getConnection()).thenReturn(raw);

		DataSource wrapped = processor.wrapDataSource(delegate);
		Connection got = wrapped.getConnection();
		assertThat(got).isSameAs(raw);
	}

	@Test
	void appliesQueryTimeoutToJdbcStatementsDuringInnerCall() throws Exception {
		DataSource delegate = mock(DataSource.class);
		Connection raw = mock(Connection.class);
		Statement stmt = mock(Statement.class);
		PreparedStatement ps = mock(PreparedStatement.class);
		when(delegate.getConnection()).thenReturn(raw);
		when(raw.createStatement()).thenReturn(stmt);
		when(raw.prepareStatement("select 1")).thenReturn(ps);
		when(stmt.getQueryTimeout()).thenReturn(0);
		when(ps.getQueryTimeout()).thenReturn(30);

		InnerDeadline.set(System.nanoTime() + 5_000_000_000L);
		DataSource wrapped = processor.wrapDataSource(delegate);
		Connection conn = wrapped.getConnection();
		conn.createStatement();
		conn.prepareStatement("select 1");

		verify(stmt).setQueryTimeout(anyInt());
		verify(ps).setQueryTimeout(anyInt());
	}

	@Test
	void keepsShorterExistingTimeout() throws Exception {
		DataSource delegate = mock(DataSource.class);
		Connection raw = mock(Connection.class);
		Statement stmt = mock(Statement.class);
		when(delegate.getConnection()).thenReturn(raw);
		when(raw.createStatement()).thenReturn(stmt);
		when(stmt.getQueryTimeout()).thenReturn(2);

		InnerDeadline.set(System.nanoTime() + 20_000_000_000L);
		DataSource wrapped = processor.wrapDataSource(delegate);
		wrapped.getConnection().createStatement();

		verify(stmt, never()).setQueryTimeout(anyInt());
	}
}
