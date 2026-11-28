package app.kurumi.auth

import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kurumi.core.sync.SyncManager
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class AuthViewModel(private val auth: GoogleDriveAuth, private val sync: SyncManager) : ViewModel() {
    val state: StateFlow<AuthState> = auth.state

    init {
        signIn()
    }

    fun signIn() {
        viewModelScope.launch { auth.authorize() }
    }

    fun onConsentResult(data: Intent?) {
        viewModelScope.launch {
            auth.onConsentResult(data)
            if (auth.state.value == AuthState.SignedIn) sync.requestSync(0)
        }
    }

    fun signOut() {
        viewModelScope.launch { auth.signOut() }
    }
}
