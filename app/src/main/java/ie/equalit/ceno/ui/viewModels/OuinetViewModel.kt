package ie.equalit.ceno.ui.viewModels

import android.content.Context
import androidx.core.content.ContentProviderCompat.requireContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ie.equalit.ceno.ext.components
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mozilla.components.browser.state.selector.selectedTab
import kotlin.time.Duration.Companion.seconds

class OuinetViewModel: ViewModel() {

    private val _restartStateLoading = MutableStateFlow(false)
    val restartStateLoading = _restartStateLoading.asStateFlow()

    fun restartOuinet(context: Context) {
        var refreshCount = 0
        _restartStateLoading.value = true
        viewModelScope.launch(Dispatchers.Default) {
            context.components.ouinet.background.shutdown(true) {
                viewModelScope.launch(Dispatchers.IO) {
                    while (context.components.ouinet.background.getState() != "Stopped") {
                        if (refreshCount >= 30) {
                            return@launch
                        }
                        delay(1.seconds)
                        refreshCount += 1
                    }
                }
                context.components.ouinet.background.start {
                    viewModelScope.launch(Dispatchers.Default) {
                        while (context.components.ouinet.background.getState() == "Degraded" ||
                            context.components.ouinet.background.getState() == "Stopping"
                        ) {
                            if (refreshCount >= 30) {
                                return@launch
                            }
                            delay(1.seconds)
                            refreshCount += 1
                        }
                        context.components.core.store.state.selectedTab
                            ?.engineState
                            ?.engineSession
                            ?.reload()
                        _restartStateLoading.value = false
                    }
                }
            }
        }
    }
}