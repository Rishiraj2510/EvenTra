import { createContext, useContext, useState, useEffect, useCallback, useMemo } from 'react'
import { getEvents } from '../services/api'
import { getVolunteerEvents } from '../services/realApi'
import { useAuth } from './AuthContext'

const EventContext = createContext(null)

export function EventProvider({ children }) {
  const { user, authLoading, selectedEventId, setSelectedEventId } = useAuth()
  const [events, setEvents] = useState([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState(null)

  const fetchEvents = useCallback(async () => {
    if (!user) {
      setEvents([])
      setError(null)
      setLoading(false)
      return []
    }

    try {
      setLoading(true)
      const data = user.role === 'volunteer' ? await getVolunteerEvents() : await getEvents()
      setEvents(data)
      if (user.role === 'volunteer' && data.length === 1 && !selectedEventId) {
        setSelectedEventId(data[0].id)
      }
      setError(null)
      return data
    } catch (err) {
      setError(err.message || 'Failed to fetch events')
    } finally {
      setLoading(false)
    }
  }, [user, selectedEventId, setSelectedEventId])

  useEffect(() => {
    if (authLoading) return

    let ignore = false
    if (!user) {
      Promise.resolve().then(() => {
        if (!ignore) {
          setEvents([])
          setError(null)
          setLoading(false)
        }
      })
      return () => {
        ignore = true
      }
    }

    const loadEvents = user.role === 'volunteer' ? getVolunteerEvents : getEvents
    loadEvents()
      .then((data) => {
        if (!ignore) {
          setEvents(data)
          if (user.role === 'volunteer' && data.length === 1 && !selectedEventId) {
            setSelectedEventId(data[0].id)
          }
          setError(null)
          setLoading(false)
        }
      })
      .catch((err) => {
        if (!ignore) {
          setError(err.message || 'Failed to fetch events')
          setLoading(false)
        }
      })

    return () => {
      ignore = true
    }
  }, [user, authLoading])

  const selectedEvent = useMemo(() => {
    return events.find((e) => e.id === selectedEventId) || null
  }, [events, selectedEventId])

  const selectEvent = useCallback((id) => {
    setSelectedEventId(id || '')
  }, [setSelectedEventId])

  return (
    <EventContext.Provider
      value={{
        events,
        selectedEventId,
        setSelectedEventId,
        selectedEvent,
        selectEvent,
        loading,
        error,
        refreshEvents: fetchEvents,
      }}
    >
      {children}
    </EventContext.Provider>
  )
}

// eslint-disable-next-line react-refresh/only-export-components
export function useEvent() {
  const context = useContext(EventContext)
  if (!context) {
    throw new Error('useEvent must be used within an EventProvider')
  }
  return context
}
