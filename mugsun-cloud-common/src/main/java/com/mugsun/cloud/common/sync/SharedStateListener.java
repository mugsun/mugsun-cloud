package com.mugsun.cloud.common.sync;

/**
 * 共享治理状态变更监听器：当 {@link SharedStateSyncTask} 检测到集群版本变化或触发兜底刷新时回调，
 * 供远程权限、数据权限等本地短缓存即时失效。
 */
@FunctionalInterface
public interface SharedStateListener {

	/** 共享治理状态已变更，清理或刷新本实例本地缓存 */
	void onSharedStateChanged();
}
