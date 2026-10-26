package app.kurumi.core.auth

/**
 * Supplies OAuth access tokens for Drive. Implementations are platform-specific
 * (Android: Google Play services AuthorizationClient).
 */
interface TokenProvider {
    /**
     * Returns a valid access token. When [forceRefresh] is true the cached token
     * is invalidated first (use after a 401).
     *
     * @throws AuthRequiredException when user interaction (sign-in/consent) is needed.
     */
    suspend fun accessToken(forceRefresh: Boolean = false): String
}

class AuthRequiredException(message: String = "Google sign-in required") : Exception(message)
