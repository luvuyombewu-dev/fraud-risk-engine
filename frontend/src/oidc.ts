import { UserManager, WebStorageStateStore, type User } from 'oidc-client-ts'

class InMemoryStorage implements Storage {
  private readonly values = new Map<string, string>()

  get length(): number { return this.values.size }
  clear(): void { this.values.clear() }
  getItem(key: string): string | null { return this.values.get(key) ?? null }
  key(index: number): string | null { return Array.from(this.values.keys())[index] ?? null }
  removeItem(key: string): void { this.values.delete(key) }
  setItem(key: string, value: string): void { this.values.set(key, String(value)) }
}

export const oidcEnabled = import.meta.env.VITE_OIDC_ENABLED === 'true'
const authority = import.meta.env.VITE_OIDC_AUTHORITY?.trim()
const clientId = import.meta.env.VITE_OIDC_CLIENT_ID?.trim()

export const oidcConfigurationError = oidcEnabled && (!authority || !clientId)
  ? 'OIDC mode is enabled but VITE_OIDC_AUTHORITY or VITE_OIDC_CLIENT_ID is missing.'
  : ''

const redirectUri = import.meta.env.VITE_OIDC_REDIRECT_URI?.trim()
  || (typeof window !== 'undefined' ? `${window.location.origin}/auth/callback` : '')
const postLogoutRedirectUri = import.meta.env.VITE_OIDC_POST_LOGOUT_REDIRECT_URI?.trim()
  || (typeof window !== 'undefined' ? `${window.location.origin}/` : '')

export const oidcManager = oidcEnabled && !oidcConfigurationError
  ? new UserManager({
      authority: authority!,
      client_id: clientId!,
      redirect_uri: redirectUri,
      post_logout_redirect_uri: postLogoutRedirectUri,
      response_type: 'code',
      scope: import.meta.env.VITE_OIDC_SCOPE?.trim() || 'openid profile email',
      userStore: new WebStorageStateStore({ store: new InMemoryStorage() }),
      automaticSilentRenew: false,
      monitorSession: false,
      loadUserInfo: false,
    })
  : null

export function oidcDisplayName(user: User): string {
  const profile = user.profile as Record<string, unknown>
  const candidate = profile.preferred_username ?? profile.name ?? profile.email ?? profile.sub
  return typeof candidate === 'string' && candidate.trim()
    ? candidate.trim()
    : 'Authenticated operator'
}
