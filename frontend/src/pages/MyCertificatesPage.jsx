import { useState, useCallback, useEffect } from 'react'
import { Navigate } from 'react-router-dom'
import { useAuth, getHomeRoute } from '../context/AuthContext'
import { useEvent } from '../context/EventContext'
import { downloadMyCertificate } from '../services/api'
import { useFetch } from '../hooks/useFetch'

export default function MyCertificatesPage() {
  const { role } = useAuth()
  const { selectedEventId, selectedEvent } = useEvent()
  const [objectUrl, setObjectUrl] = useState(null)

  const fetchCertificateCallback = useCallback(() => {
    if (!selectedEventId) return Promise.resolve(null)
    return downloadMyCertificate(selectedEventId)
  }, [selectedEventId])

  const { data: cert, loading, error, reload } = useFetch(fetchCertificateCallback)

  useEffect(() => {
    if (!cert?.blob) {
      setObjectUrl(null)
      return undefined
    }
    const url = URL.createObjectURL(cert.blob)
    setObjectUrl(url)
    return () => {
      URL.revokeObjectURL(url)
    }
  }, [cert])

  if (role !== 'volunteer') {
    return <Navigate to={getHomeRoute(role)} replace />
  }

  const isImage = cert?.contentType?.startsWith('image/')
  const isPdf = cert?.contentType === 'application/pdf'

  return (
    <div className="flex flex-col w-full pb-20">
      <div className="p-margin-lg flex flex-col gap-space-xl max-w-[1100px] mx-auto w-full">
        <div className="flex flex-col gap-space-xs">
          <span className="font-label-sm text-label-sm uppercase tracking-wider text-outline font-semibold">
            Volunteer Workspace
          </span>
          <h1 className="font-headline-xl text-headline-xl text-on-surface tracking-tight font-bold">
            My Certificates
          </h1>
          <p className="font-body-md text-body-md text-on-surface-variant">
            {selectedEvent ? `Certificate for ${selectedEvent.name}` : 'Select an event to view your certificate.'}
          </p>
        </div>

        {!selectedEventId ? (
          <div className="bg-surface-container-lowest rounded-xl p-space-xl text-center text-on-surface-variant font-body-md text-body-md border border-outline-variant/20">
            Select an event
          </div>
        ) : loading ? (
          <div className="bg-surface-container-lowest rounded-xl p-space-xl text-center text-outline font-body-md text-body-md border border-outline-variant/20">
            Loading certificate...
          </div>
        ) : error ? (
          <div className="bg-error-container/40 border border-error/30 rounded-xl p-space-lg flex items-center justify-between gap-4">
            <span className="text-error font-body-md text-body-md">{error}</span>
            <button
              type="button"
              onClick={reload}
              className="px-4 py-2 rounded-lg bg-primary text-on-primary font-label-md text-label-md cursor-pointer"
            >
              Retry
            </button>
          </div>
        ) : !cert ? (
          <div className="bg-surface-container-lowest rounded-xl p-space-xl text-center text-on-surface-variant font-body-md text-body-md border border-outline-variant/20">
            No certificate available for this event yet
          </div>
        ) : (
          <div className="bg-surface-container-lowest rounded-xl shadow-sm border border-outline-variant/20 p-space-xl flex flex-col gap-space-lg">
            <div className="flex flex-wrap items-center justify-between gap-4">
              <div>
                <h2 className="font-headline-sm text-headline-sm text-on-surface font-semibold">
                  {selectedEvent?.name || 'Event Certificate'}
                </h2>
                <p className="font-body-sm text-body-sm text-on-surface-variant">
                  {cert.filename}
                </p>
              </div>
              {objectUrl && (
                <a
                  href={objectUrl}
                  download={cert.filename}
                  className="px-4 py-2 rounded-lg bg-primary hover:bg-primary-container text-on-primary font-label-md text-label-md transition-colors"
                >
                  Download
                </a>
              )}
            </div>

            {objectUrl && isImage && (
              <div className="rounded-xl overflow-hidden border border-outline-variant/20 bg-surface-container-low p-2">
                <img
                  src={objectUrl}
                  alt={selectedEvent?.name || 'Certificate'}
                  className="max-h-[600px] w-auto mx-auto object-contain"
                />
              </div>
            )}

            {objectUrl && isPdf && (
              <div className="rounded-xl overflow-hidden border border-outline-variant/20 bg-surface-container-low">
                <iframe
                  src={objectUrl}
                  title={selectedEvent?.name || 'Certificate'}
                  className="w-full h-[600px]"
                />
              </div>
            )}
          </div>
        )}
      </div>
    </div>
  )
}
