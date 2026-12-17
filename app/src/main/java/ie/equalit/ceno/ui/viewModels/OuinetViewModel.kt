package ie.equalit.ceno.ui.viewModels

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ie.equalit.ceno.ext.components
import ie.equalit.ouinet.Ouinet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import mozilla.components.browser.state.selector.selectedTab
import kotlin.time.Duration.Companion.seconds

class OuinetViewModel : ViewModel() {

    private val _restartStateLoading = MutableStateFlow(false)
    val restartStateLoading = _restartStateLoading.asStateFlow()

    fun setRestartStateLoading(state: Boolean) {
        _restartStateLoading.value = state
    }

    fun restartOuinet(
        context: Context,
        callback: () -> Unit
    ) {
        var refreshCount = 0
        _restartStateLoading.value = true
        viewModelScope.launch(Dispatchers.Default) {
            context.components.ouinet.background.shutdown(true) {
                viewModelScope.launch(Dispatchers.IO) {
                    while (context.components.ouinet.background.getState() != Ouinet.RunningState.Stopped.name) {
                        if (refreshCount >= 30) {
                            _restartStateLoading.value = false
                            return@launch
                        }
                        delay(1.seconds)
                        refreshCount += 1
                    }
                }
                context.components.ouinet.background.start {
                    viewModelScope.launch(Dispatchers.Default) {
                        while (context.components.ouinet.background.getState() != Ouinet.RunningState.Started.name) {
                            if (refreshCount >= 40) {
                                _restartStateLoading.value = false
                                return@launch
                            }
                            delay(1.seconds)
                            refreshCount += 1
                        }
                        callback()
                    }
                }
            }
        }
    }
}