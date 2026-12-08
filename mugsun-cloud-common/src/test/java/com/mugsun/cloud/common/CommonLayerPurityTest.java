package com.mugsun.cloud.common;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mybatisflex.annotation.Table;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 公共层纯净度守卫：防止任何 MyBatis Mapper、@Table 实体或跨库 extras 拷贝回流到 mugsun-cloud-common。
 */
class CommonLayerPurityTest {

	@Test
	void commonBootSourcesContainZeroMappersAndZeroTableEntities() throws IOException {
		Path bootDir = Path.of("src/boot/java");
		assertThat(bootDir).exists();

		List<String> mappers = new ArrayList<>();
		List<String> tableEntities = new ArrayList<>();
		try (Stream<Path> walk = Files.walk(bootDir)) {
			for (Path file : walk.filter(p -> p.toString().endsWith(".java")).toList()) {
				String rel = bootDir.relativize(file).toString();
				if (rel.endsWith("Mapper.java")) {
					mappers.add(rel);
				}
				String content = Files.readString(file);
				if (content.contains("@Table(")) {
					tableEntities.add(rel);
				}
			}
		}

		assertThat(mappers)
			.as("mugsun-cloud-common 不得包含任何 MyBatis Mapper（应通过 SPI + 内部接口调用属主服务）")
			.isEmpty();
		assertThat(tableEntities)
			.as("mugsun-cloud-common 不得包含任何 @Table 数据库实体（应使用纯 SPI Record/DTO）")
			.isEmpty();
	}

	@Test
	void compiledCommonClassesContainZeroTableAnnotatedClasses() throws IOException {
		Path classesDir = Path.of("target/classes/com/mugsun/boot");
		if (!Files.exists(classesDir)) {
			return;
		}
		List<String> violations = new ArrayList<>();
		ClassLoader loader = Thread.currentThread().getContextClassLoader();
		try (Stream<Path> walk = Files.walk(classesDir)) {
			for (Path file : walk.filter(p -> p.toString().endsWith(".class") && !p.getFileName().toString().contains("$")).toList()) {
				String rel = Path.of("target/classes").relativize(file).toString();
				String className = rel.substring(0, rel.length() - 6).replace('/', '.').replace('\\', '.');
				try {
					Class<?> clazz = Class.forName(className, false, loader);
					if (clazz.isAnnotationPresent(Table.class) || (clazz.isInterface() && className.endsWith("Mapper"))) {
						violations.add(className);
					}
				} catch (ClassNotFoundException | NoClassDefFoundError ignore) {
					// 忽略可选运行时依赖缺失的非表类
				}
			}
		}
		assertThat(violations)
			.as("mugsun-cloud-common 编译产物中不得出现 @Table 实体或 *Mapper 接口")
			.isEmpty();
	}

	@Test
	void syncRulesExtrasContainZeroDatabaseEntityOrMapperCopies() throws IOException {
		Path syncRules = Path.of("../scripts/sync-rules.json");
		assertThat(syncRules).exists();
		JsonNode root = new ObjectMapper().readTree(syncRules.toFile());
		List<String> dbExtras = new ArrayList<>();
		for (JsonNode item : root.path("extras")) {
			for (JsonNode cls : item.path("classes")) {
				String name = cls.asText();
				if (name.contains(".entity.") || name.contains(".mapper.") || name.endsWith("Mapper")) {
					dbExtras.add(name + " -> " + item.path("to").asText());
				}
			}
		}
		assertThat(dbExtras)
			.as("scripts/sync-rules.json 的 extras 不得跨服务复制数据库实体或 Mapper")
			.isEmpty();
	}
}
