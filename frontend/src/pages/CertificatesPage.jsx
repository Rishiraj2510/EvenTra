import { useState, useCallback, useMemo } from 'react'
import { Navigate } from 'react-router-dom'
import { useAuth, getHomeRoute } from '../context/AuthContext'
import { useEvent } from '../context/EventContext'
import { getPlan, uploadCertificate } from '../services/api'
import { useFetch } from '../hooks/useFetch'

const MAX_FILE_BYTES = 5 * 1024 * 1024
const ALLOWED_TYPES = new Set(['application/pdf', 'image/png', 'image/jpeg'])

export default function CertificatesPage() {
  const { role } = useAuth()
  const { selectedEventId, selectedEvent } = useEvent()

  const [selectedFiles, setSelectedFiles] = useState({})
  const [rowStatus, setRowStatus] = useState({})

  const fetchPlanCallback = useCallback(() => {
    if (!selectedEventId) return Promise.resolve(null)
    return getPlan(selectedEventId)
  }, [selectedEventId])

  const { data: plan, loading, error, reload } = useFetch(fetchPlanCallback)

  const assignedVolunteers = useMemo(() => {
    if (!plan || plan.status !== 'published' || !Array.isArray(plan.assignments)) {
      return []
    }
    const byVolunteer = new Map()
    for (const asg of plan.assignments) {
      if (!asg?.volunteerId) continue
      if (!byVolunteer.has(asg.volunteerId)) {
        byVolunteer.set(asg.volunteerId, {
          volunteerId: asg.volunteerId,
          volunteerName: asg.volunteerName || 'Volunteer',
          taskTitle: asg.taskTitle || '',
        })
      }
    }
    return Array.from(byVolunteer.values())
  }, [plan])

  if (role !== 'organiser') {
    return <Navigate to={getHomeRoute(role)} replace />
  }

  const handleFileChange = (volunteerId, file) => {
    setSelectedFiles((prev) => ({ ...prev, [volunteerId]: file || null }))
    setRowStatus((prev) => ({
      ...prev,
      [volunteerId]: { ...(prev[volunteerId] || {}), error: '' },
    }))
  }

  const handleUpload = async (volunteerId) => {
    const file = selectedFiles[volunteerId]
    if (!file) {
      setRowStatus((prev) => ({
        ...prev,
        [volunteerId]: { ...(prev[volunteerId] || {}), error: 'Please select a file first.' },
      }))
      return
    }
    if (!ALLOWED_TYPES.has(file.type)) {
      setRowStatus((prev) => ({
        ...prev,
        [volunteerId]: { ...(prev[volunteerId] || {}), error: 'Unsupported file type. Use PDF, PNG, or JPEG.' },
      }))
      return
    }
    if (file.size === 0) {
      setRowStatus((prev) => ({
        ...prev,
        [volunteerId]: { ...(prev[volunteerId] || {}), error: 'File is empty.' },
      }))
      return
    }
    if (file.size > MAX_FILE_BYTES) {
      setRowStatus((prev) => ({
        ...prev,
        [volunteerId]: { ...(prev[volunteerId] || {}), error: 'File too large (max 5 MB).' },
      }))
      return
    }

    setRowStatus((prev) => ({
      ...prev,
      [volunteerId]: { ...(prev[volunteerId] || {}), uploading: true, error: '' },
    }))

    try {
      const res = await uploadCertificate(selectedEventId, volunteerId, file)
      const timeLabel = res?.updatedAt
        ? new Date(res.updatedAt).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' })
        : new Date().toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' })
      setRowStatus((prev) => ({
        ...prev,
        [volunteerId]: { uploading: false, uploadedAt: timeLabel, error: '' },
      }))
    } catch (err) {
      setRowStatus((prev) => ({
        ...prev,
        [volunteerId]: {
          ...(prev[volunteerId] || {}),
          uploading: false,
          error: err instanceof Error ? err.message : 'Upload failed',
        },
      }))
    }
  }

  return (
    <div className="flex flex-col w-full pb-20">
      <div className="p-margin-lg flex flex-col gap-space-xl max-w-[1360px] mx-auto w-full">
        <div className="flex flex-col gap-space-xs">
          <span className="font-label-sm text-label-sm uppercase tracking-wider text-outline font-semibold">
            {selectedEvent ? selectedEvent.name : 'Certificates'}
          </span>
          <h1 className="font-headline-xl text-headline-xl text-on-surface tracking-tight font-bold">
            Certificates
          </h1>
          <p className="font-body-md text-body-md text-on-surface-variant">
            Upload PDF, PNG, or JPEG certificates (max 5 MB) for volunteers assigned to a published plan.
          </p>
        </div>

        <div className="rounded-xl bg-surface-container-low border border-outline-variant/20 px-4 py-3 text-on-surface-variant font-body-sm text-body-sm">
          Template editing and bulk issue are not available yet. Uploaded status resets on reload.
        </div>

        {!selectedEventId ? (
          <div className="bg-surface-container-lowest rounded-xl p-space-xl text-center text-on-surface-variant font-body-md text-body-md border border-outline-variant/20">
            Select an event
          </div>
        ) : loading ? (
          <div className="bg-surface-container-lowest rounded-xl p-space-xl text-center text-outline font-body-md text-body-md border border-outline-variant/20">
            Loading plan...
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
        ) : plan?.status !== 'published' ? (
          <div className="bg-surface-container-lowest rounded-xl p-space-xl text-center text-on-surface-variant font-body-md text-body-md border border-outline-variant/20">
            Publish the assignment plan before uploading certificates
          </div>
        ) : assignedVolunteers.length === 0 ? (
          <div className="bg-surface-container-lowest rounded-xl p-space-xl text-center text-on-surface-variant font-body-md text-body-md border border-outline-variant/20">
            No volunteers are assigned in this published plan.
          </div>
        ) : (
          <div className="bg-surface-container-lowest rounded-xl shadow-sm border border-outline-variant/20 overflow-hidden">
            <table className="w-full text-left border-collapse">
              <thead>
                <tr className="border-b border-surface-container bg-surface-container-low/60">
                  <th className="py-3 px-4 font-label-sm text-label-sm text-outline uppercase tracking-wider">Volunteer</th>
                  <th className="py-3 px-4 font-label-sm text-label-sm text-outline uppercase tracking-wider">Task</th>
                  <th className="py-3 px-4 font-label-sm text-label-sm text-outline uppercase tracking-wider">Certificate File</th>
                  <th className="py-3 px-4 font-label-sm text-label-sm text-outline uppercase tracking-wider text-right">Action</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-surface-container/60">
                {assignedVolunteers.map((v) => {
                  const st = rowStatus[v.volunteerId] || {}
                  return (
                    <tr key={v.volunteerId} className="hover:bg-surface-container-low/30">
                      <td className="py-3 px-4 font-body-md text-body-md text-on-surface font-medium">
                        {v.volunteerName}
                      </td>
                      <td className="py-3 px-4 font-body-sm text-body-sm text-on-surface-variant">
                        {v.taskTitle}
                      </td>
                      <td className="py-3 px-4">
                        <div className="flex flex-col gap-1">
                          <input
                            type="file"
                            accept=".pdf,.png,.jpg,.jpeg"
                            disabled={Boolean(st.uploading)}
                            onChange={(e) => handleFileChange(v.volunteerId, e.target.files?.[0])}
                            className="text-body-sm text-on-surface-variant file:mr-3 file:py-1 file:px-3 file:rounded-lg file:border-0 file:bg-surface-container file:text-on-surface file:font-label-sm file:cursor-pointer"
                          />
                          {st.error && (
                            <span className="text-error font-body-sm text-body-sm">{st.error}</span>
                          )}
                          {st.uploadedAt && !st.error && (
                            <span className="text-emerald-700 font-label-sm text-label-sm">
                              Uploaded at {st.uploadedAt}
                            </span>
                          )}
                        </div>
                      </td>
                      <td className="py-3 px-4 text-right">
                        <button
                          type="button"
                          disabled={Boolean(st.uploading)}
                          onClick={() => handleUpload(v.volunteerId)}
                          className="px-4 py-1.5 rounded-lg bg-primary hover:bg-primary-container text-on-primary font-label-sm text-label-sm transition-colors cursor-pointer disabled:opacity-50"
                        >
                          {st.uploading ? 'Uploading...' : 'Upload'}
                        </button>
                      </td>
                    </tr>
                  )
                })}
              </tbody>
            </table>
          </div>
        )}
      </div>
    </div>
  )
}
