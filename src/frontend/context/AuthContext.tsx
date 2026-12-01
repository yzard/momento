import {
  createContext,
  useState,
  useEffect,
  useCallback,
  useMemo,
  useRef,
  type Dispatch,
  type MutableRefObject,
  type ReactNode,
  type SetStateAction,
} from 'react'
import { useNavigate, type NavigateFunction } from 'react-router-dom'
import { authApi, type User } from '../api/auth'
import { setAuthenticationFailureHandler } from '../api/client'
import {
  activateNamespace,
  namespaceStorage,
  namespaceChanged,
} from '../lib/mediaLoading/cache/namespace'
import { scheduler } from '../lib/mediaLoading/loadScheduler'
import { queryClient } from '../lib/queryClient'

interface AuthContextType {
  user: User | null
  isAuthenticated: boolean
  isLoading: boolean
  login: (username: string, password: string) => Promise<User>
  logout: () => Promise<void>
  changePassword: (currentPassword: string, newPassword: string) => Promise<void>
  refreshUser: () => Promise<void>
}

const AuthContext = createContext<AuthContextType | null>(null)

function useAuthenticationActions(
  navigate: NavigateFunction,
  sessionGeneration: MutableRefObject<number>,
  setUser: Dispatch<SetStateAction<User | null>>,
  clearSession: () => void
) {
  const refreshUser = useCallback(async () => {
    const generation = sessionGeneration.current
    const userData = await authApi.getMe()
    if (generation !== sessionGeneration.current) return
    setUser(userData)
  }, [sessionGeneration, setUser])

  const login = useCallback(
    async (username: string, password: string) => {
      const generation = sessionGeneration.current + 1
      sessionGeneration.current = generation
      await authApi.login(username, password)
      if (generation !== sessionGeneration.current)
        throw new Error('Authentication request was superseded')
      let userData: User
      try {
        userData = await authApi.getMe()
      } catch (error) {
        if (generation !== sessionGeneration.current)
          throw new Error('Authentication request was superseded')
        try {
          await authApi.logout()
        } finally {
          clearSession()
        }
        throw error
      }
      if (generation !== sessionGeneration.current)
        throw new Error('Authentication request was superseded')
      scheduler.reset()
      activateNamespace(userData.id, true)
      setUser(userData)
      return userData
    },
    [clearSession, sessionGeneration, setUser]
  )

  const logout = useCallback(async () => {
    clearSession()
    try {
      await authApi.logout()
    } catch {
      // The local session is already cleared.
    }
  }, [clearSession])

  const changePassword = useCallback(
    async (currentPassword: string, newPassword: string) => {
      await authApi.changePassword(currentPassword, newPassword)
      clearSession()
      navigate('/login', { replace: true })
    },
    [clearSession, navigate]
  )

  return { login, logout, changePassword, refreshUser }
}

function AuthProvider({ children }: { children: ReactNode }) {
  const navigate = useNavigate()
  const [user, setUser] = useState<User | null>(null)
  const [isLoading, setIsLoading] = useState(true)
  const sessionGeneration = useRef(0)

  const clearSession = useCallback(() => {
    sessionGeneration.current += 1
    setUser(null)
    setIsLoading(false)
    scheduler.reset()
    queryClient.clear()
  }, [])

  useEffect(() => {
    setAuthenticationFailureHandler(() => {
      clearSession()
      navigate('/login', { replace: true })
    })

    return () => setAuthenticationFailureHandler(null)
  }, [clearSession, navigate])

  const fetchUser = useCallback(async () => {
    const generation = sessionGeneration.current
    try {
      const userData = await authApi.getMe()
      if (generation !== sessionGeneration.current) return
      activateNamespace(userData.id, false)
      setUser(userData)
    } catch {
      if (generation !== sessionGeneration.current) return
      setUser(null)
    } finally {
      if (generation === sessionGeneration.current) setIsLoading(false)
    }
  }, [])

  useEffect(() => {
    void fetchUser()
    const changed = (event: StorageEvent) => {
      if (event.key !== namespaceStorage || !namespaceChanged()) return
      clearSession()
      if (window.localStorage.getItem(namespaceStorage)) void fetchUser()
    }
    window.addEventListener('storage', changed)
    return () => window.removeEventListener('storage', changed)
  }, [fetchUser, clearSession])
  const { login, logout, changePassword, refreshUser } = useAuthenticationActions(
    navigate,
    sessionGeneration,
    setUser,
    clearSession
  )
  const value = useMemo(
    () => ({
      user,
      isAuthenticated: !!user,
      isLoading,
      login,
      logout,
      changePassword,
      refreshUser,
    }),
    [changePassword, isLoading, login, logout, refreshUser, user]
  )

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}

export { AuthContext, AuthProvider }
