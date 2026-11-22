package com.kiteoffice.core.storage

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class OpenTabEntry(
    val id: String,
    val displayName: String,
    val extension: String,
)

sealed class TabNavAction {
    data class SwitchTo(val documentId: String) : TabNavAction()
    data object GoHome : TabNavAction()
    data object CreateNew : TabNavAction()
}

/** In-memory registry of open document tabs shared across Home and all editors. */
object OpenTabsRegistry {
    private const val MAX_TABS = 30

    private val lock = Any()
    private val _tabs = MutableStateFlow<List<OpenTabEntry>>(emptyList())
    val tabs: StateFlow<List<OpenTabEntry>> = _tabs.asStateFlow()

    private val _activeId = MutableStateFlow<String?>(null)
    val activeId: StateFlow<String?> = _activeId.asStateFlow()

    private val _pendingNavAction = MutableStateFlow<TabNavAction?>(null)
    val pendingNavAction: StateFlow<TabNavAction?> = _pendingNavAction.asStateFlow()

    private val _pendingCreateSheet = MutableStateFlow(false)
    val pendingCreateSheet: StateFlow<Boolean> = _pendingCreateSheet.asStateFlow()

    fun openTab(entry: OpenTabEntry) {
        synchronized(lock) {
            val current = _tabs.value
            val existingIdx = current.indexOfFirst { it.id == entry.id }
            val updated = if (existingIdx >= 0) {
                current.toMutableList().apply { set(existingIdx, entry) }
            } else {
                val list = (current + entry).toMutableList()
                while (list.size > MAX_TABS) {
                    val dropIdx = list.indexOfFirst { it.id != entry.id }
                    if (dropIdx >= 0) list.removeAt(dropIdx) else break
                }
                list
            }
            _tabs.value = updated
            _activeId.value = entry.id
        }
    }

    fun updateTitle(id: String, displayName: String) {
        synchronized(lock) {
            val current = _tabs.value
            val idx = current.indexOfFirst { it.id == id }
            if (idx < 0) return
            val existing = current[idx]
            if (existing.displayName == displayName) return
            val updated = current.toMutableList().apply {
                set(idx, existing.copy(displayName = displayName))
            }
            _tabs.value = updated
        }
    }

    fun closeTab(id: String) {
        synchronized(lock) {
            val updated = _tabs.value.filterNot { it.id == id }
            _tabs.value = updated
            if (_activeId.value == id) {
                _activeId.value = updated.lastOrNull()?.id
            }
        }
    }

    fun requestSwitch(id: String) {
        _pendingNavAction.value = TabNavAction.SwitchTo(id)
    }

    fun requestGoHome() {
        _pendingNavAction.value = TabNavAction.GoHome
    }

    fun requestCreateNew() {
        _pendingNavAction.value = TabNavAction.CreateNew
        _pendingCreateSheet.value = true
    }

    fun consumeNavAction() {
        _pendingNavAction.value = null
    }

    fun consumeCreateSheet() {
        _pendingCreateSheet.value = false
    }
}
