import { defineStore } from 'pinia'
import { computed, ref } from 'vue'
import { authApi } from '@/api'
import { clearAuth, getStoredUser, getToken, setStoredUser, setToken } from '@/api/token'
import type { User } from '@/types'

export const useAuthStore = defineStore('auth', () => {
  const token = ref(getToken())
  const user = ref<User | null>(getStoredUser())
  const bootstrapped = ref(false)

  const isLoggedIn = computed(() => !!token.value && !!user.value)
  const isAdmin = computed(() => user.value?.systemRole === 'ADMIN')
  const displayName = computed(() => user.value?.nickname || user.value?.username || '')

  function apply(accessToken: string, u: User) {
    token.value = accessToken
    user.value = u
    setToken(accessToken)
    setStoredUser(u)
  }

  async function login(username: string, password: string) {
    const res = await authApi.login(username, password)
    apply(res.accessToken, res.user)
    bootstrapped.value = true
  }

  async function bootstrap() {
    if (bootstrapped.value) return
    bootstrapped.value = true
    if (token.value) {
      try {
        const me = await authApi.me()
        user.value = me
        setStoredUser(me)
        return
      } catch {
        // fall through to refresh
      }
    }
    try {
      const res = await authApi.refresh()
      apply(res.accessToken, res.user)
    } catch {
      token.value = ''
      user.value = null
      clearAuth()
    }
  }

  async function logout() {
    try {
      await authApi.logout()
    } catch {
      // ignore
    }
    token.value = ''
    user.value = null
    clearAuth()
  }

  return { token, user, bootstrapped, isLoggedIn, isAdmin, displayName, login, bootstrap, logout }
})
