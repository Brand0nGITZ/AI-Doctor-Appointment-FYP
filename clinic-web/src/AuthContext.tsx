import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from 'react'
import { onAuthStateChanged, signInWithEmailAndPassword, signOut, type User } from 'firebase/auth'
import axios from 'axios'
import { auth } from './firebase'
import { api } from './api'
import type { ApiErrorBody, ClinicProfile } from './types'

interface AuthValue {
  user: User | null; profile: ClinicProfile | null; loading: boolean; error: string | null;
  login(email: string, password: string): Promise<ClinicProfile | null>; logout(): Promise<void>; refreshProfile(): Promise<ClinicProfile | null>;
}

const AuthContext = createContext<AuthValue | undefined>(undefined)

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<User | null>(null)
  const [profile, setProfile] = useState<ClinicProfile | null>(null)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)

  const refreshProfile = useCallback(async () => {
    if (!auth.currentUser) { setProfile(null); return null }
    try {
      const { data } = await api.get<ClinicProfile>('/api/clinics/me')
      setProfile(data); setError(null); return data
    } catch (caught) {
      if (axios.isAxiosError<ApiErrorBody>(caught) && caught.response?.status === 404) {
        setProfile(null)
        // A rejected application is removed with its sign-in account; that account then no longer exists.
        try { await auth.currentUser?.reload() } catch {
          await signOut(auth); setUser(null)
          setError('Your application was rejected and removed. Check your email for the reasons, then register again.')
        }
        return null
      }
      const message = axios.isAxiosError<ApiErrorBody>(caught) ? caught.response?.data?.message : undefined
      setProfile(null); setError(message || 'Unable to check account access. Please try again.')
      if (axios.isAxiosError(caught) && caught.response?.status === 403) { await signOut(auth); setUser(null) }
      throw caught
    }
  }, [])

  useEffect(() => onAuthStateChanged(auth, async (nextUser) => {
    setLoading(true); setUser(nextUser); setProfile(null)
    try {
      if (nextUser) { setError(null); await refreshProfile() } else { setProfile(null) }
    } catch {
      // refreshProfile stores the actionable error for the login screen.
    } finally {
      setLoading(false)
    }
  }), [refreshProfile])

  const value = useMemo<AuthValue>(() => ({
    user, profile, loading, error,
    login: async (email, password) => {
      setError(null); setProfile(null); setLoading(true)
      try {
        const credential = await signInWithEmailAndPassword(auth, email, password)
        setUser(credential.user)
        return await refreshProfile()
      } finally { setLoading(false) }
    },
    logout: async () => { setError(null); await signOut(auth); setProfile(null) },
    refreshProfile,
  }), [user, profile, loading, error, refreshProfile])

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}

export function useAuth() {
  const value = useContext(AuthContext)
  if (!value) throw new Error('useAuth must be used inside AuthProvider')
  return value
}
