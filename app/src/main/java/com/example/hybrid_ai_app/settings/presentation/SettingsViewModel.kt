package com.example.hybrid_ai_app.settings.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.hybrid_ai_app.core.data.EntitlementManager
import com.example.hybrid_ai_app.core.data.PreferencesManager
import com.example.hybrid_ai_app.core.data.remote.dto.UserDto
import com.example.hybrid_ai_app.core.data.session.SessionManager
import com.example.hybrid_ai_app.core.domain.repository.UserRepository
import com.example.hybrid_ai_app.onboarding.data.remote.dto.ProfileUpdateRequest
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface ProfileState {
    object Loading : ProfileState
    data class Success(val user: UserDto) : ProfileState
    data class Error(val message: String) : ProfileState
}

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val preferencesManager: PreferencesManager,
    private val userRepository: UserRepository,
    private val entitlementManager: EntitlementManager,
    private val sessionManager: SessionManager,
) : ViewModel() {

    val currentLanguage = preferencesManager.languageFlow
    val isDarkMode = preferencesManager.darkModeFlow

    /**
     * Source of truth for the upgrade promo card. Previously the card read `UserDto.isPremium`,
     * which is fetched once in init — so after buying, PaywallScreen popped back to a Settings
     * screen still showing "Go Premium".
     */
    val entitlement = entitlementManager.entitlement

    val localUserName = preferencesManager.userNameFlow
    val localProfilePicPath = preferencesManager.userProfilePicFlow

    private val _profileState = MutableStateFlow<ProfileState>(ProfileState.Loading)
    val profileState: StateFlow<ProfileState> = _profileState.asStateFlow()

    private val _isUpdating = MutableStateFlow(false)
    val isUpdating: StateFlow<Boolean> = _isUpdating.asStateFlow()

    init {
        fetchUserProfile()
    }

    private fun fetchUserProfile() {
        viewModelScope.launch {
            _profileState.value = ProfileState.Loading
            try {
                val result = userRepository.getUserProfile()

                result.onSuccess { user ->
                    _profileState.value = ProfileState.Success(user)
                }.onFailure { exception ->
                    _profileState.value = ProfileState.Error(exception.message ?: "Failed to load profile")
                }
            } catch (e: Exception) {
                _profileState.value = ProfileState.Error(e.localizedMessage ?: "Unknown network error")
            }
        }
    }

    fun updateProfileMetrics(weight: Double?, goal: String, daysAvailable: Int?) {
        viewModelScope.launch {
            val currentState = _profileState.value
            if (currentState !is ProfileState.Success) return@launch

            val currentUser = currentState.user

            _isUpdating.value = true
            try {
                val request = ProfileUpdateRequest(
                    age = currentUser.age ?: 0,
                    weight = weight ?: currentUser.weight ?: 0.0,
                    height = currentUser.height ?: 0.0,
                    sex = currentUser.sex ?: "",
                    goal = goal.ifBlank { currentUser.goal ?: "" },
                    fitnessLevel = currentUser.fitnessLevel ?: "",
                    daysAvailable = daysAvailable ?: currentUser.daysAvailable ?: 0,
                    planDuration = currentUser.planDuration ?: 4,
                    injuries = currentUser.injuries,
                )

                val response = userRepository.updateProfile(request)
                if (response.isSuccess) {
                    fetchUserProfile()
                }
            } catch (e: Exception) {
            } finally {
                _isUpdating.value = false
            }
        }
    }

    fun saveLanguage(language: String) {
        viewModelScope.launch {
            preferencesManager.saveLanguage(language)
        }
    }

    fun toggleDarkMode(isDark: Boolean) {
        viewModelScope.launch { preferencesManager.toggleDarkMode(isDark) }
    }

    fun logout(onLogoutComplete: () -> Unit) {
        viewModelScope.launch {
            // Pushing pending logs can take several seconds; the screen disables the button.
            _isUpdating.value = true
            try {
                sessionManager.signOut()
                onLogoutComplete()
            } finally {
                _isUpdating.value = false
            }
        }
    }

    /**
     * Deletes the account. Failing leaves everything as it was, so [onError] simply lets the
     * athlete try again; [onDeleted] runs once the device is empty and signed out.
     */
    fun deleteAccount(onDeleted: () -> Unit, onError: () -> Unit) {
        viewModelScope.launch {
            _isUpdating.value = true
            try {
                if (sessionManager.deleteAccount().isSuccess) onDeleted() else onError()
            } finally {
                _isUpdating.value = false
            }
        }
    }

    /**
     * Asks to generate a new plan. Nothing is deleted here: the current plan is replaced only when
     * the new one arrives, so a 402, a timeout or backing out leaves it intact. The local quota
     * check only saves a pointless trip; an unknown entitlement is permissive and the backend's 402
     * stays the real gate.
     */
    fun requestRegeneration(onProceed: () -> Unit, onPremiumRequired: () -> Unit) {
        if (entitlementManager.entitlement.value.canGeneratePlan) onProceed() else onPremiumRequired()
    }

    fun updateLocalName(newName: String) {
        viewModelScope.launch {
            preferencesManager.saveLocalUserName(newName)
        }
    }

    fun updateProfilePicture(imagePath: String) {
        viewModelScope.launch {
            preferencesManager.saveLocalProfilePic(imagePath)
        }
    }
}
