package com.mugsun.cloud.common.translate;

import com.mugsun.boot.system.spi.OrgDirectoryPort;
import com.mugsun.core.tool.api.R;
import com.mybatisflex.core.paginate.Page;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 声明式批量回显引擎：扫描任意单对象、集合、分页或 {@link R} 包装结果中标注了 {@link Translate} 的字段，
 * 聚合全部唯一用户/部门/字典键，按维度仅发一次批量查询后回填目标展示字段，彻底避免 N+1 远程调用。
 */
@Component
public class BatchTranslator {

	private static final Logger log = LoggerFactory.getLogger(BatchTranslator.class);

	private final ObjectProvider<OrgDirectoryPort> orgDirectoryProvider;
	private final ObjectProvider<TranslateDictPort> dictPortProvider;
	private final ConcurrentHashMap<Class<?>, List<TranslateFieldMeta>> metaCache = new ConcurrentHashMap<>();

	public BatchTranslator(ObjectProvider<OrgDirectoryPort> orgDirectoryProvider,
						   ObjectProvider<TranslateDictPort> dictPortProvider) {
		this.orgDirectoryProvider = orgDirectoryProvider;
		this.dictPortProvider = dictPortProvider;
	}

	/** 对任意返回体执行批量回显（支持 R、Page、Collection、Map 及普通 DTO/VO） */
	public void translate(Object root) {
		if (root == null) {
			return;
		}
		List<TargetSlot> slots = new ArrayList<>();
		Set<Long> userIds = new HashSet<>();
		Set<Long> deptIds = new HashSet<>();
		Set<String> dictCodes = new HashSet<>();
		Set<Object> visited = Collections.newSetFromMap(new IdentityHashMap<>());

		collect(root, visited, slots, userIds, deptIds, dictCodes);
		if (slots.isEmpty()) {
			return;
		}

		OrgDirectoryPort orgDirectory = orgDirectoryProvider == null ? null : orgDirectoryProvider.getIfAvailable();
		TranslateDictPort dictPort = dictPortProvider == null ? null : dictPortProvider.getIfAvailable();

		Map<Long, String> userNames = resolveUsers(orgDirectory, userIds);
		Map<Long, String> deptNames = resolveDepts(orgDirectory, deptIds);
		Map<String, Map<String, String>> dictMaps = resolveDicts(dictPort, dictCodes);

		for (TargetSlot slot : slots) {
			String resolved = switch (slot.meta.type) {
				case USER -> slot.longKey == null ? null : userNames.get(slot.longKey);
				case DEPT -> slot.longKey == null ? null : deptNames.get(slot.longKey);
				case DICT -> {
					Map<String, String> labels = dictMaps.get(slot.meta.dictCode);
					yield labels == null || slot.stringKey == null ? null : labels.get(slot.stringKey);
				}
			};
			String finalVal = resolved != null ? resolved : (slot.meta.fallback.isEmpty() ? null : slot.meta.fallback);
			if (finalVal != null) {
				try {
					slot.meta.targetField.set(slot.bean, finalVal);
				} catch (IllegalAccessException e) {
					log.warn("回填 @Translate 字段失败 {}.{}：{}",
						slot.bean.getClass().getSimpleName(), slot.meta.targetField.getName(), e.getMessage());
				}
			}
		}
	}

	/** 快速判断某个类型是否声明了 @Translate（首次反射后缓存） */
	public boolean hasTranslateFields(Class<?> type) {
		if (type == null || isScalarOrJdk(type)) {
			return false;
		}
		return !metadataOf(type).isEmpty();
	}

	private void collect(Object obj, Set<Object> visited, List<TargetSlot> slots,
						 Set<Long> userIds, Set<Long> deptIds, Set<String> dictCodes) {
		if (obj == null) {
			return;
		}
		Class<?> type = obj.getClass();
		if (isScalarOrJdk(type)) {
			return;
		}
		if (!visited.add(obj)) {
			return;
		}
		if (obj instanceof R<?> r) {
			collect(r.getData(), visited, slots, userIds, deptIds, dictCodes);
			return;
		}
		if (obj instanceof Page<?> page) {
			collect(page.getRecords(), visited, slots, userIds, deptIds, dictCodes);
			return;
		}
		if (obj instanceof Collection<?> col) {
			for (Object item : col) {
				collect(item, visited, slots, userIds, deptIds, dictCodes);
			}
			return;
		}
		if (obj instanceof Map<?, ?> map) {
			for (Object val : map.values()) {
				collect(val, visited, slots, userIds, deptIds, dictCodes);
			}
			return;
		}

		List<TranslateFieldMeta> metas = metadataOf(type);
		for (TranslateFieldMeta meta : metas) {
			Object raw;
			try {
				raw = meta.sourceField.get(obj);
			} catch (IllegalAccessException e) {
				continue;
			}
			if (raw == null) {
				continue;
			}
			if (meta.type == TranslateType.USER) {
				Long id = parseLong(raw);
				if (id != null) {
					userIds.add(id);
					slots.add(new TargetSlot(obj, meta, id, null));
				}
			} else if (meta.type == TranslateType.DEPT) {
				Long id = parseLong(raw);
				if (id != null) {
					deptIds.add(id);
					slots.add(new TargetSlot(obj, meta, id, null));
				}
			} else if (meta.type == TranslateType.DICT && !meta.dictCode.isEmpty()) {
				String key = raw.toString().trim();
				if (!key.isEmpty()) {
					dictCodes.add(meta.dictCode);
					slots.add(new TargetSlot(obj, meta, null, key));
				}
			}
		}
	}

	private Map<Long, String> resolveUsers(OrgDirectoryPort port, Set<Long> userIds) {
		if (port == null || userIds.isEmpty()) {
			return Map.of();
		}
		try {
			Map<Long, String> result = port.findDisplayNamesByIds(userIds);
			return result == null ? Map.of() : result;
		} catch (Exception e) {
			log.warn("批量回显用户名称失败（已降级跳过）：{}", e.getMessage());
			return Map.of();
		}
	}

	private Map<Long, String> resolveDepts(OrgDirectoryPort port, Set<Long> deptIds) {
		if (port == null || deptIds.isEmpty()) {
			return Map.of();
		}
		try {
			Map<Long, String> result = port.findDeptNamesByIds(deptIds);
			return result == null ? Map.of() : result;
		} catch (Exception e) {
			log.warn("批量回显部门名称失败（已降级跳过）：{}", e.getMessage());
			return Map.of();
		}
	}

	private Map<String, Map<String, String>> resolveDicts(TranslateDictPort port, Set<String> dictCodes) {
		if (port == null || dictCodes.isEmpty()) {
			return Map.of();
		}
		Map<String, Map<String, String>> result = new HashMap<>(dictCodes.size() * 2);
		for (String code : dictCodes) {
			try {
				Map<String, String> labels = port.labelsByCode(code);
				if (labels != null) {
					result.put(code, labels);
				}
			} catch (Exception e) {
				log.warn("批量回显字典 {} 失败（已降级跳过）：{}", code, e.getMessage());
			}
		}
		return result;
	}

	private List<TranslateFieldMeta> metadataOf(Class<?> type) {
		return metaCache.computeIfAbsent(type, BatchTranslator::inspectClass);
	}

	private static List<TranslateFieldMeta> inspectClass(Class<?> type) {
		List<TranslateFieldMeta> list = new ArrayList<>();
		Map<String, Field> allFields = new HashMap<>();
		for (Class<?> cur = type; cur != null && cur != Object.class; cur = cur.getSuperclass()) {
			for (Field f : cur.getDeclaredFields()) {
				allFields.putIfAbsent(f.getName(), f);
			}
		}
		for (Field source : allFields.values()) {
			Translate ann = source.getAnnotation(Translate.class);
			if (ann == null) {
				continue;
			}
			Field target = allFields.get(ann.target());
			if (target == null || target.getType() != String.class) {
				log.warn("@Translate 目标字段无效：{}.{} -> {}", type.getSimpleName(), source.getName(), ann.target());
				continue;
			}
			source.setAccessible(true);
			target.setAccessible(true);
			list.add(new TranslateFieldMeta(source, target, ann.type(), ann.dictCode(), ann.fallback()));
		}
		return list.isEmpty() ? List.of() : List.copyOf(list);
	}

	private static boolean isScalarOrJdk(Class<?> type) {
		if (type.isPrimitive() || type.isEnum() || type.isArray()) {
			return true;
		}
		String name = type.getName();
		if (name.startsWith("java.lang.") || name.startsWith("java.time.") || name.startsWith("java.math.")) {
			return true;
		}
		return false;
	}

	private static Long parseLong(Object raw) {
		if (raw instanceof Number n) {
			return n.longValue();
		}
		String s = raw.toString().trim();
		if (s.isEmpty() || !s.matches("\\d+")) {
			return null;
		}
		try {
			return Long.valueOf(s);
		} catch (NumberFormatException e) {
			return null;
		}
	}

	private record TranslateFieldMeta(Field sourceField, Field targetField, TranslateType type,
									  String dictCode, String fallback) {
	}

	private record TargetSlot(Object bean, TranslateFieldMeta meta, Long longKey, String stringKey) {
	}
}
