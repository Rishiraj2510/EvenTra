import { createContext, useContext, useState, useEffect, useCallback } from 'react'
import { useNavigate } from 'react-router-dom'
import { getHomeRoute } from '../utils/navigation'
import * as realApi from '../services/realApi'

// eslint-disable-next-line react-refresh/only-export-components
export { getHomeRoute }

const AuthContext = createContext(null)

export function AuthProvider({ children }) {
  const navigate = useNavigate()
  const [user, setUser] = useState(null) // null when logged out
  const [role, setRole] = useState('organiser') // 'organiser' | 'volunteer'
  const [selectedEventId, setSelectedEventId] = useState('') // selected event id for topbar picker
  const [authLoading, setAuthLoading] = useState(true)

  const loginUser = useCallback((userData) => {
    const assignedRole = userData?.role || 'organiser'
    setRole(assignedRole)
    const userObj = {
      id: userData?.id,
      name: userData?.fullName || userData?.name || '',
      email: userData?.email || '',
      role: assignedRole,
      displayRole: assignedRole === 'organiser' ? 'Lead Organiser' : 'Student Volunteer',
      volunteerId: userData?.volunteerId ?? null,
    }
    setUser(userObj)
  }, [])

  const register = useCallback((userData) => {
    loginUser(userData)
    const targetRole = userData?.role || 'volunteer'
    navigate(getHomeRoute(targetRole), { replace: true })
  }, [loginUser, navigate])

  const logout = useCallback(async () => {
    try {
      await realApi.logout()
    } catch {
      // ignore logout network errors
    }
    setUser(null)
    setSelectedEventId('')
    navigate('/login')
  }, [navigate])

  const logoutUser = useCallback(() => {
    logout()
  }, [logout])

  const toggleRole = useCallback(() => {
    // Role comes only from the server
  }, [])

  useEffect(() => {
    realApi.setOnUnauthorized(() => {
      setUser(null)
      setSelectedEventId('')
      navigate('/login', { replace: true })
    })
    return () => {
      realApi.setOnUnauthorized(null)
    }
  }, [navigate])

  useEffect(() => {
    let ignore = false
    realApi
      .me()
      .then((meUser) => {
        if (!ignore && meUser) {
          loginUser(meUser)
        }
      })
      .catch(() => {
        // Not signed in or network failure
      })
      .finally(() => {
        if (!ignore) {
          setAuthLoading(false)
        }
      })

    return () => {
      ignore = true
    }
  }, [loginUser])

  return (
    <AuthContext.Provider
      value={{
        user,
        role: user?.role || role,
        authLoading,
        selectedEventId,
        setSelectedEventId,
        setUser,
        loginUser,
        register,
        logout,
        logoutUser,
        setRole,
        toggleRole,
        getHomeRoute,
      }}
    >
      {children}
    </AuthContext.Provider>
  )
}

// eslint-disable-next-line react-refresh/only-export-components
export function useAuth() {
  const context = useContext(AuthContext)
  if (!context) {
    throw new Error('useAuth must be used within an AuthProvider')
  }
  return context
}
