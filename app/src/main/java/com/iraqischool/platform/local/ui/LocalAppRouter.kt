package com.iraqischool.platform.local.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.iraqischool.platform.local.model.SchoolModule

/**
 * Lightweight, saveable route target supporting cross-module navigation
 * with optional context parameters without replacing the existing Compose shell.
 */
@Immutable
data class LocalModuleRequest(
  val module: SchoolModule,
  val initialTabIndex: Int? = null,
  val filterEntityId: String? = null,
  val highlightEntityId: String? = null,
  val initialTabId: String? = null,
) {
  fun encode(): String = buildString {
    append(module.name)
    append(DELIMITER)
    append(initialTabIndex?.toString().orEmpty())
    append(DELIMITER)
    append(escape(filterEntityId))
    append(DELIMITER)
    append(escape(highlightEntityId))
    append(DELIMITER)
    append(escape(initialTabId))
  }

  companion object {
    private const val DELIMITER = "|"

    fun decodeOrNull(raw: String?): LocalModuleRequest? {
      if (raw.isNullOrBlank()) return null
      val parts = raw.split(DELIMITER, limit = 5)
      val module = SchoolModule.entries.firstOrNull { it.name == parts.getOrNull(0) } ?: return null
      val tabIndex = parts.getOrNull(1)?.takeIf { it.isNotBlank() }?.toIntOrNull()
      val filterId = parts.getOrNull(2)?.takeIf { it.isNotBlank() }?.let(::unescape)
      val highlightId = parts.getOrNull(3)?.takeIf { it.isNotBlank() }?.let(::unescape)
      val tabId = parts.getOrNull(4)?.takeIf { it.isNotBlank() }?.let(::unescape)
      return LocalModuleRequest(
        module = module,
        initialTabIndex = tabIndex,
        filterEntityId = filterId,
        highlightEntityId = highlightId,
        initialTabId = tabId,
      )
    }

    private fun escape(value: String?): String =
      value.orEmpty().replace("%", "%25").replace(DELIMITER, "%7C").replace("\n", "%0A")

    private fun unescape(value: String): String =
      value.replace("%0A", "\n").replace("%7C", DELIMITER).replace("%25", "%")
  }
}

enum class LocalShellTabKey {
  HOME,
  MODULES,
  SYSTEM,
}

/**
 * Centralized saveable router state for the Local-First shell.
 * Preserves the active shell tab across module navigation and supports
 * popping a simple backstack for cross-module links.
 */
class LocalAppRouterState(
  initialTab: LocalShellTabKey = LocalShellTabKey.HOME,
  initialShowLegacyCloud: Boolean = false,
  initialStack: List<LocalModuleRequest> = emptyList(),
) {
  var activeTab: LocalShellTabKey by mutableStateOf(initialTab)
    private set

  var showLegacyCloudFlow: Boolean by mutableStateOf(initialShowLegacyCloud)
    private set

  var moduleStack: List<LocalModuleRequest> by mutableStateOf(initialStack)
    private set

  val activeModuleRequest: LocalModuleRequest?
    get() = moduleStack.lastOrNull()

  fun selectTab(tab: LocalShellTabKey) {
    activeTab = tab
  }

  fun openModule(
    module: SchoolModule,
    initialTabIndex: Int? = null,
    filterEntityId: String? = null,
    highlightEntityId: String? = null,
    initialTabId: String? = null,
  ) {
    if (!module.isImplementedInP21) return
    val request = LocalModuleRequest(
      module = module,
      initialTabIndex = initialTabIndex,
      filterEntityId = filterEntityId,
      highlightEntityId = highlightEntityId,
      initialTabId = initialTabId,
    )
    val current = moduleStack.lastOrNull()
    moduleStack = if (current?.module == module) {
      moduleStack.dropLast(1) + request
    } else {
      moduleStack + request
    }
  }

  fun navigateBack(): Boolean {
    if (showLegacyCloudFlow) {
      showLegacyCloudFlow = false
      return true
    }
    if (moduleStack.isNotEmpty()) {
      moduleStack = moduleStack.dropLast(1)
      return true
    }
    return false
  }

  fun openLegacyCloudFlow() {
    showLegacyCloudFlow = true
  }

  fun closeLegacyCloudFlow() {
    showLegacyCloudFlow = false
  }

  companion object {
    val Saver: Saver<LocalAppRouterState, List<String>> = Saver(
      save = { state ->
        listOf(
          state.activeTab.name,
          state.showLegacyCloudFlow.toString(),
        ) + state.moduleStack.map { it.encode() }
      },
      restore = { saved ->
        val tab = LocalShellTabKey.entries.firstOrNull { it.name == saved.getOrNull(0) }
          ?: LocalShellTabKey.HOME
        val legacy = saved.getOrNull(1)?.toBooleanStrictOrNull() ?: false
        val stack = if (saved.size > 2) {
          saved.drop(2).mapNotNull { LocalModuleRequest.decodeOrNull(it) }
        } else {
          emptyList()
        }
        LocalAppRouterState(
          initialTab = tab,
          initialShowLegacyCloud = legacy,
          initialStack = stack,
        )
      },
    )
  }
}

@Composable
fun rememberLocalAppRouterState(
  initialTab: LocalShellTabKey = LocalShellTabKey.HOME,
): LocalAppRouterState = rememberSaveable(saver = LocalAppRouterState.Saver) {
  LocalAppRouterState(initialTab = initialTab)
}
