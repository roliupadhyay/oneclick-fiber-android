package com.example.ui.ulkatv

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.auth.VerifiedCustomerSession
import com.example.data.CustomerAccountSummary
import com.example.data.LiveTvChannel
import com.example.data.UlkaActivationStatus
import com.example.data.UlkaAppLauncher
import com.example.data.UlkaTvRepository
import com.example.firebase.FirebaseProvider
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class UlkaTvUiState(
  val channels: List<LiveTvChannel> = emptyList(),
  val selectedChannelId: String? = null,
  val selectedCategory: String = CATEGORY_ALL,
  val isLoadingChannels: Boolean = true,
  val channelsError: String? = null,
  val isUlkaLiteInstalled: Boolean = false,
  val isMyUlkaInstalled: Boolean = false,
  val isSubmittingActivation: Boolean = false,
  val latestActivationStatus: UlkaActivationStatus? = null,
  val activationSubmittedId: String? = null,
  val activationError: String? = null,
) {
  val categories: List<String>
    get() =
      buildList {
        add(CATEGORY_ALL)
        channels.map { it.category.trim() }.filter { it.isNotBlank() }.distinct().sorted().forEach(::add)
      }

  val filteredChannels: List<LiveTvChannel>
    get() =
      if (selectedCategory == CATEGORY_ALL) channels
      else channels.filter { it.category.equals(selectedCategory, ignoreCase = true) }

  val selectedChannel: LiveTvChannel?
    get() =
      filteredChannels.firstOrNull { it.id == selectedChannelId }
        ?: channels.firstOrNull { it.id == selectedChannelId }
        ?: filteredChannels.firstOrNull()
        ?: channels.firstOrNull()

  val hasPendingActivationRequest: Boolean
    get() = activationSubmittedId != null || latestActivationStatus?.isPending == true

  companion object {
    const val CATEGORY_ALL = "All"
  }
}

class UlkaTvViewModel(
  application: Application,
  private val repository: UlkaTvRepository = UlkaTvRepository(FirebaseProvider.firestoreOrNull(application)),
) : AndroidViewModel(application) {

  private val _uiState = MutableStateFlow(UlkaTvUiState())
  val uiState: StateFlow<UlkaTvUiState> = _uiState.asStateFlow()

  private var channelsJob: Job? = null
  private var activationStatusJob: Job? = null
  private var boundUid: String? = null

  init {
    refreshAppInstallStatus(application)
    startObservingChannels()
  }

  private fun startObservingChannels() {
    channelsJob?.cancel()
    channelsJob =
      viewModelScope.launch {
        _uiState.update { it.copy(isLoadingChannels = true, channelsError = null) }
        repository
          .observeActiveChannels()
          .catch {
            _uiState.update {
              it.copy(
                isLoadingChannels = false,
                channelsError = "Live channels are temporarily unavailable. Please retry.",
              )
            }
          }
          .collect { activeChannels ->
            _uiState.update { state ->
              val validCategory =
                if (
                  state.selectedCategory == UlkaTvUiState.CATEGORY_ALL ||
                  activeChannels.any { it.category.equals(state.selectedCategory, ignoreCase = true) }
                ) {
                  state.selectedCategory
                } else {
                  UlkaTvUiState.CATEGORY_ALL
                }
              val nextSelectedId =
                state.selectedChannelId?.takeIf { id -> activeChannels.any { it.id == id } }
                  ?: activeChannels.firstOrNull()?.id
              state.copy(
                channels = activeChannels,
                selectedCategory = validCategory,
                selectedChannelId = nextSelectedId,
                isLoadingChannels = false,
                channelsError = null,
              )
            }
          }
      }
  }

  fun bindCustomer(customerUid: String?) {
    val cleanUid = customerUid?.trim().orEmpty().takeIf { it.isNotBlank() }
    if (cleanUid == boundUid) return
    boundUid = cleanUid
    activationStatusJob?.cancel()
    if (cleanUid == null) {
      _uiState.update { it.copy(latestActivationStatus = null, activationSubmittedId = null) }
      return
    }
    activationStatusJob =
      viewModelScope.launch {
        repository
          .observeLatestActivationRequest(cleanUid)
          .catch { /* keep quiet on permission/network errors */ }
          .collect { status ->
            _uiState.update { it.copy(latestActivationStatus = status) }
          }
      }
  }

  fun refreshAppInstallStatus(context: Context = getApplication()) {
    val liteInstalled = UlkaAppLauncher.isPackageInstalled(context, UlkaAppLauncher.ULKA_LITE_PACKAGE)
    val myUlkaInstalled = UlkaAppLauncher.isPackageInstalled(context, UlkaAppLauncher.MY_ULKA_PACKAGE)
    _uiState.update {
      it.copy(
        isUlkaLiteInstalled = liteInstalled,
        isMyUlkaInstalled = myUlkaInstalled,
      )
    }
  }

  fun selectCategory(category: String) {
    _uiState.update { state ->
      val matching =
        if (category == UlkaTvUiState.CATEGORY_ALL) state.channels
        else state.channels.filter { it.category.equals(category, ignoreCase = true) }
      val nextSelectedId =
        state.selectedChannelId?.takeIf { id -> matching.any { it.id == id } }
          ?: matching.firstOrNull()?.id
      state.copy(selectedCategory = category, selectedChannelId = nextSelectedId)
    }
  }

  fun selectChannel(channelId: String) {
    _uiState.update { it.copy(selectedChannelId = channelId) }
  }

  fun stepChannel(delta: Int) {
    _uiState.update { state ->
      val list = state.filteredChannels
      if (list.isEmpty()) return@update state
      val currentIndex = list.indexOfFirst { it.id == state.selectedChannelId }.coerceAtLeast(0)
      val nextIndex = ((currentIndex + delta) % list.size + list.size) % list.size
      state.copy(selectedChannelId = list[nextIndex].id)
    }
  }

  fun requestUlkaTvActivation(
    session: VerifiedCustomerSession?,
    summary: CustomerAccountSummary,
  ) {
    if (_uiState.value.isSubmittingActivation) return
    _uiState.update { it.copy(isSubmittingActivation = true, activationError = null) }
    viewModelScope.launch {
      repository
        .submitUlkaActivationRequest(
          context = getApplication(),
          session = session,
          summary = summary,
        )
        .onSuccess { docId ->
          _uiState.update {
            it.copy(
              isSubmittingActivation = false,
              activationSubmittedId = docId,
              latestActivationStatus = UlkaActivationStatus(requestId = docId, status = "pending"),
              activationError = null,
            )
          }
        }
        .onFailure { error ->
          _uiState.update {
            it.copy(
              isSubmittingActivation = false,
              activationError =
                error.localizedMessage ?: "Could not submit ULKA TV activation request. Please try again.",
            )
          }
        }
    }
  }

  fun clearActivationFeedback() {
    _uiState.update { it.copy(activationError = null) }
  }

  fun clearSession() {
    boundUid = null
    activationStatusJob?.cancel()
    _uiState.update {
      it.copy(
        latestActivationStatus = null,
        activationSubmittedId = null,
        activationError = null,
        isSubmittingActivation = false,
      )
    }
  }

  override fun onCleared() {
    super.onCleared()
    channelsJob?.cancel()
    activationStatusJob?.cancel()
  }
}
