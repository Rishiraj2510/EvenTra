let onUnauthorizedCallback = null

export function setOnUnauthorized(handler) {
  onUnauthorizedCallback = typeof handler === 'function' ? handler : null
}

export async function request(url, options = {}, { skipUnauthorizedCallback = false } = {}) {
  const method = (options.method || 'GET').toUpperCase()
  const headers = { ...(options.headers || {}) }

  if (method === 'POST' || method === 'PUT' || method === 'PATCH' || method === 'DELETE') {
    headers['X-Requested-With'] = 'EvenTra'
  }

  if (options.body !== undefined && options.body !== null && !(options.body instanceof FormData)) {
    headers['Content-Type'] = 'application/json'
  }

  const res = await fetch(url, {
    ...options,
    method,
    credentials: 'include',
    headers,
  })

  let data = null
  if (res.status !== 204) {
    try {
      const text = await res.text()
      if (text && text.trim().length > 0) {
        data = JSON.parse(text)
      }
    } catch {
      data = null
    }
  }

  if (!res.ok) {
    if (res.status === 401 && !skipUnauthorizedCallback && onUnauthorizedCallback) {
      onUnauthorizedCallback()
    }

    const bodyError =
      data && typeof data.error === 'string' && data.error.trim().length > 0
        ? data.error.trim()
        : data && typeof data === 'object' && !Array.isArray(data)
        ? Object.values(data)
            .filter((v) => typeof v === 'string' && v.trim().length > 0)
            .join('; ') || null
        : null

    let fallbackMessage = 'Request failed'
    if (res.status === 401) {
      fallbackMessage = 'Please sign in again'
    } else if (res.status === 403) {
      fallbackMessage = 'You do not have access'
    } else if (res.status === 429) {
      fallbackMessage = 'Too many requests, try again shortly'
    }

    const error = new Error(bodyError || fallbackMessage)
    error.status = res.status
    throw error
  }

  return data
}

export async function me() {
  try {
    return await request('/api/auth/me', {}, { skipUnauthorizedCallback: true })
  } catch (err) {
    if (err?.status === 401) {
      return null
    }
    throw err
  }
}

export async function login(email, password) {
  return request(
    '/api/auth/login',
    {
      method: 'POST',
      body: JSON.stringify({ email, password }),
    },
    { skipUnauthorizedCallback: true }
  )
}

export async function register(fullName, email, password) {
  return request(
    '/api/auth/register',
    {
      method: 'POST',
      body: JSON.stringify({ fullName, email, password }),
    },
    { skipUnauthorizedCallback: true }
  )
}

export async function logout() {
  return request('/api/auth/logout', {
    method: 'POST',
  })
}

export function toUiEvent(event) {
  if (!event) return event
  return {
    ...event,
    category: null,
    startDate: typeof event.startDate === 'string' ? event.startDate.slice(0, 10) : '',
    endDate: typeof event.endDate === 'string' ? event.endDate.slice(0, 10) : '',
  }
}

export function toApiEvent(ui) {
  const payload = {
    name: ui?.name,
    description: ui?.description,
    status: ui?.status,
    certificateTemplate: ui?.certificateTemplate ?? null,
  }

  if (typeof ui?.startDate === 'string' && ui.startDate.trim().length > 0) {
    payload.startDate = `${ui.startDate.trim().slice(0, 10)}T00:00:00Z`
  }

  if (typeof ui?.endDate === 'string' && ui.endDate.trim().length > 0) {
    payload.endDate = `${ui.endDate.trim().slice(0, 10)}T00:00:00Z`
  }

  return payload
}

export async function getEvents() {
  const data = await request('/api/events')
  return Array.isArray(data) ? data.map(toUiEvent) : []
}

export async function createEvent(eventData) {
  const created = await request('/api/events', {
    method: 'POST',
    body: JSON.stringify(toApiEvent(eventData)),
  })
  return toUiEvent(created)
}

export async function updateEvent(id, eventData) {
  const updated = await request(`/api/events/${encodeURIComponent(id)}`, {
    method: 'PUT',
    body: JSON.stringify(toApiEvent(eventData)),
  })
  return toUiEvent(updated)
}

export async function deleteEvent(id) {
  return request(`/api/events/${encodeURIComponent(id)}`, {
    method: 'DELETE',
  })
}

export async function getVolunteerEvents() {
  const data = await request('/api/volunteer/events')
  return Array.isArray(data) ? data.map(toUiEvent) : []
}

function toIsoOrNull(value) {
  if (typeof value !== 'string' || value.trim().length === 0) {
    return null
  }
  const d = new Date(value)
  return Number.isNaN(d.getTime()) ? value.trim() : d.toISOString()
}

function normalizeRegistrationForm(form, eventId) {
  if (!form) {
    return {
      eventId,
      status: 'draft',
      opensAt: '',
      closesAt: '',
      maxResponses: null,
      offeredSkills: [],
      extraQuestions: [],
      responseCount: 0,
    }
  }
  return {
    ...form,
    opensAt: form.opensAt ?? '',
    closesAt: form.closesAt ?? '',
    maxResponses: form.maxResponses ?? null,
    offeredSkills: Array.isArray(form.offeredSkills) ? form.offeredSkills : [],
    extraQuestions: Array.isArray(form.extraQuestions) ? form.extraQuestions : [],
  }
}

export async function getRegistrationForm(eventId) {
  if (!eventId) return null
  try {
    const data = await request(`/api/events/${encodeURIComponent(eventId)}/registration-form`)
    return normalizeRegistrationForm(data, eventId)
  } catch (err) {
    if (err?.status === 404) {
      return normalizeRegistrationForm(null, eventId)
    }
    throw err
  }
}

export async function saveRegistrationForm(eventId, data) {
  const payload = {
    opensAt: toIsoOrNull(data?.opensAt),
    closesAt: toIsoOrNull(data?.closesAt),
    maxResponses: data?.maxResponses ?? null,
    offeredSkills: Array.isArray(data?.offeredSkills) ? data.offeredSkills : [],
    extraQuestions: Array.isArray(data?.extraQuestions) ? data.extraQuestions : [],
  }
  const saved = await request(`/api/events/${encodeURIComponent(eventId)}/registration-form`, {
    method: 'PUT',
    body: JSON.stringify(payload),
  })
  return normalizeRegistrationForm(saved, eventId)
}

export async function openRegistration(eventId) {
  const res = await request(`/api/events/${encodeURIComponent(eventId)}/registration-form/open`, {
    method: 'POST',
  })
  return normalizeRegistrationForm(res, eventId)
}

export async function closeRegistration(eventId) {
  const res = await request(`/api/events/${encodeURIComponent(eventId)}/registration-form/close`, {
    method: 'POST',
  })
  return normalizeRegistrationForm(res, eventId)
}

function parseYearOfStudy(value) {
  if (typeof value === 'number' && Number.isFinite(value)) {
    return Math.min(4, Math.max(1, Math.trunc(value)))
  }
  const match = String(value ?? '').match(/\d+/)
  if (match) {
    return Math.min(4, Math.max(1, parseInt(match[0], 10)))
  }
  return 1
}

function toExtraAnswersMap(extraAnswers) {
  if (extraAnswers && !Array.isArray(extraAnswers) && typeof extraAnswers === 'object') {
    return extraAnswers
  }
  const map = {}
  if (Array.isArray(extraAnswers)) {
    for (const item of extraAnswers) {
      if (item && item.questionId) {
        map[item.questionId] = typeof item.answer === 'string' ? item.answer : ''
      }
    }
  }
  return map
}

function toVolunteerRegistrationPayload(data, fullName) {
  return {
    fullName: (fullName || data?.fullName || '').trim(),
    phone: (data?.phone || '').trim(),
    department: (data?.department || '').trim(),
    yearOfStudy: parseYearOfStudy(data?.yearOfStudy),
    skills: Array.isArray(data?.skills) ? data.skills : [],
    pastEventsCount: Number.isFinite(Number(data?.pastEventsCount)) ? Number(data.pastEventsCount) : 0,
    availability: Array.isArray(data?.availability) ? data.availability : [],
    maxHoursPerEvent: Number.isFinite(Number(data?.maxHoursPerEvent)) ? Number(data.maxHoursPerEvent) : 8,
    interests: Array.isArray(data?.interests) ? data.interests : [],
    notificationPreference: data?.notificationPreference || 'email',
    extraAnswers: toExtraAnswersMap(data?.extraAnswers),
  }
}

export async function getRegistrationView(eventId, cardItem = null) {
  const view = await request(`/api/events/${encodeURIComponent(eventId)}/registration-form/view`)

  let existingRegistration = null
  if (view?.state === 'registered') {
    try {
      existingRegistration = await request(`/api/events/${encodeURIComponent(eventId)}/registrations/me`)
    } catch (err) {
      if (err?.status === 404) {
        existingRegistration = null
      } else {
        throw err
      }
    }
  }

  return {
    event: {
      id: cardItem?.id || eventId,
      name: cardItem?.name || '',
      description: cardItem?.description || '',
      startDate: cardItem?.startDate || '',
      endDate: cardItem?.endDate || '',
    },
    form: {
      eventId: view?.eventId || eventId,
      status: view?.state === 'open' || view?.state === 'registered' ? 'open' : 'closed',
      opensAt: view?.opensAt ?? '',
      closesAt: view?.closesAt ?? '',
      offeredSkills: Array.isArray(view?.offeredSkills) ? view.offeredSkills : [],
      extraQuestions: Array.isArray(view?.extraQuestions) ? view.extraQuestions : [],
    },
    existingRegistration,
  }
}

export async function submitRegistration(eventId, data, fullName = '') {
  return request(`/api/events/${encodeURIComponent(eventId)}/registrations/me`, {
    method: 'POST',
    body: JSON.stringify(toVolunteerRegistrationPayload(data, fullName)),
  })
}

export async function updateRegistration(eventId, data, fullName = '') {
  return request(`/api/events/${encodeURIComponent(eventId)}/registrations/me`, {
    method: 'PUT',
    body: JSON.stringify(toVolunteerRegistrationPayload(data, fullName)),
  })
}

export async function withdrawRegistration(eventId) {
  await request(`/api/events/${encodeURIComponent(eventId)}/registrations/me`, {
    method: 'DELETE',
  })
}

export async function getVolunteers(eventId) {
  if (!eventId) return []
  const data = await request(`/api/volunteers?eventId=${encodeURIComponent(eventId)}`)
  if (!Array.isArray(data)) return []
  return data.map((v) => ({
    ...v,
    skills: Array.isArray(v?.skills) ? v.skills : [],
    availability: Array.isArray(v?.availability) ? v.availability : [],
    interests: Array.isArray(v?.interests) ? v.interests : [],
    pastEventsCount: v?.pastEventsCount ?? 0,
    yearOfStudy:
      typeof v?.yearOfStudy === 'number'
        ? `Year ${v.yearOfStudy}`
        : v?.yearOfStudy || '',
  }))
}

export async function getDashboardSummary(eventId) {
  return request(`/api/events/${encodeURIComponent(eventId)}/dashboard`)
}

function toHHmm(value) {
  if (typeof value !== 'string') return value
  const trimmed = value.trim()
  return trimmed.length >= 5 ? trimmed.slice(0, 5) : trimmed
}

function toTaskBasePayload(data) {
  return {
    title: data?.title,
    description: data?.description ?? '',
    date: data?.date,
    startTime: toHHmm(data?.startTime),
    endTime: toHHmm(data?.endTime),
    headcount: data?.headcount !== undefined ? Number(data.headcount) : 1,
    mandatorySkills: Array.isArray(data?.mandatorySkills) ? data.mandatorySkills : [],
    preferredSkills: Array.isArray(data?.preferredSkills) ? data.preferredSkills : [],
    critical: Boolean(data?.critical),
    location: data?.location ?? '',
  }
}

export async function getTasks(eventId) {
  if (!eventId) return []
  const data = await request(`/api/tasks?eventId=${encodeURIComponent(eventId)}`)
  if (!Array.isArray(data)) return []
  return data.map((t) => ({
    ...t,
    description: t?.description ?? '',
    location: t?.location ?? '',
    mandatorySkills: Array.isArray(t?.mandatorySkills) ? t.mandatorySkills : [],
    preferredSkills: Array.isArray(t?.preferredSkills) ? t.preferredSkills : [],
  }))
}

export async function createTask(taskData) {
  return request('/api/tasks', {
    method: 'POST',
    body: JSON.stringify({
      eventId: taskData?.eventId,
      ...toTaskBasePayload(taskData),
      status: taskData?.status || 'pending',
    }),
  })
}

export async function updateTask(id, taskData) {
  if (!taskData?.status || !String(taskData.status).trim()) {
    throw new Error('Task status is missing')
  }
  return request(`/api/tasks/${encodeURIComponent(id)}`, {
    method: 'PUT',
    body: JSON.stringify({
      ...toTaskBasePayload(taskData),
      status: String(taskData.status).trim(),
    }),
  })
}

export async function deleteTask(id) {
  await request(`/api/tasks/${encodeURIComponent(id)}`, {
    method: 'DELETE',
  })
}

export async function getPlan(eventId) {
  if (!eventId) return null
  const data = await request(`/api/events/${encodeURIComponent(eventId)}/plan`)
  return data ? { ...data, stale: Boolean(data.stale) } : data
}

export async function runSolver(eventId) {
  const data = await request(`/api/events/${encodeURIComponent(eventId)}/plan/generate`, {
    method: 'POST',
  })
  return data ? { ...data, stale: Boolean(data.stale) } : data
}

export async function approvePlan(eventId) {
  const data = await request(`/api/events/${encodeURIComponent(eventId)}/plan/approve`, {
    method: 'POST',
  })
  return data ? { ...data, stale: Boolean(data.stale) } : data
}

export async function publishPlan(eventId) {
  const data = await request(`/api/events/${encodeURIComponent(eventId)}/plan/publish`, {
    method: 'POST',
  })
  return data ? { ...data, stale: Boolean(data.stale) } : data
}

export async function getMyDuties(eventId) {
  if (!eventId) {
    return { published: false, duties: [] }
  }
  try {
    const data = await request(`/api/events/${encodeURIComponent(eventId)}/plan/mine`)
    const now = new Date()
    const duties = Array.isArray(data)
      ? data.map((item) => {
          const endDt = item.date && item.endTime ? new Date(`${item.date}T${item.endTime}`) : null
          const isCompleted = item.status === 'completed'
          const status = isCompleted
            ? 'done'
            : endDt && !Number.isNaN(endDt.getTime()) && endDt < now
            ? 'overdue'
            : 'upcoming'
          return {
            id: `${item.taskId}-${item.date}-${item.startTime}`,
            taskId: item.taskId,
            taskTitle: item.taskTitle,
            date: item.date,
            startTime: item.startTime,
            endTime: item.endTime,
            location: item.location ?? '',
            status,
          }
        })
      : []
    return { published: true, duties }
  } catch (err) {
    if (err?.status === 404) {
      return { published: false, duties: [] }
    }
    throw err
  }
}

export async function getFeedback(eventId) {
  if (!eventId) return []
  const data = await request(`/api/events/${encodeURIComponent(eventId)}/feedback`)
  return Array.isArray(data) ? data : []
}

export async function saveFeedback(eventId, assignmentId, { rating, comment }) {
  return request(`/api/events/${encodeURIComponent(eventId)}/feedback/${encodeURIComponent(assignmentId)}`, {
    method: 'PUT',
    body: JSON.stringify({
      rating: Number(rating),
      comment: comment ?? '',
    }),
  })
}

export async function uploadCertificate(eventId, volunteerId, file) {
  const formData = new FormData()
  formData.append('file', file)
  return request(`/api/events/${encodeURIComponent(eventId)}/certificates/${encodeURIComponent(volunteerId)}`, {
    method: 'PUT',
    body: formData,
  })
}

export async function downloadMyCertificate(eventId) {
  if (!eventId) return null
  const res = await fetch(`/api/events/${encodeURIComponent(eventId)}/certificates/mine`, {
    method: 'GET',
    credentials: 'include',
    headers: {
      'X-Requested-With': 'EvenTra',
    },
  })

  if (res.status === 404) {
    return null
  }

  if (!res.ok) {
    let message = 'Failed to download certificate'
    try {
      const data = await res.json()
      if (data && typeof data.error === 'string' && data.error.trim().length > 0) {
        message = data.error.trim()
      }
    } catch {
      // ignore parse errors
    }
    const err = new Error(message)
    err.status = res.status
    throw err
  }

  const blob = await res.blob()
  const contentType = res.headers.get('Content-Type') || blob.type || 'application/octet-stream'
  const disposition = res.headers.get('Content-Disposition') || ''
  const match = disposition.match(/filename="?([^";]+)"?/i)
  const filename = match ? match[1] : 'certificate'
  return { blob, contentType, filename }
}

function toUiYearOfStudy(year) {
  const n = Number(year)
  if (n === 1) return '1st Year'
  if (n === 2) return '2nd Year'
  if (n === 3) return '3rd Year'
  if (n === 4) return '4th Year'
  return ''
}

function toApiYearOfStudy(year) {
  if (typeof year === 'number' && Number.isInteger(year) && year >= 1 && year <= 4) return year
  const match = String(year || '').match(/\b([1-4])\b|([1-4])(?:st|nd|rd|th)/i)
  const digit = match ? (match[1] || match[2]) : null
  return digit ? Number(digit) : null
}

function toUiProfile(data) {
  if (!data) return null
  return {
    email: data.email ?? '',
    fullName: data.fullName ?? '',
    phone: data.phone ?? '',
    department: data.department ?? '',
    yearOfStudy: toUiYearOfStudy(data.yearOfStudy),
    skills: Array.isArray(data.skills) ? data.skills : [],
    pastEventsCount: data.pastEventsCount ?? 0,
    availability: Array.isArray(data.availability) ? data.availability : [],
    maxHoursPerEvent: data.maxHoursPerEvent ?? null,
    interests: Array.isArray(data.interests) ? data.interests : [],
    notificationPreference: data.notificationPreference ?? '',
  }
}

export async function getMyProfile() {
  const data = await request('/api/me/profile')
  return toUiProfile(data)
}

export async function updateMyProfile(data) {
  const hours = data?.maxHoursPerEvent !== '' && data?.maxHoursPerEvent !== null && data?.maxHoursPerEvent !== undefined
    ? Number(data.maxHoursPerEvent)
    : NaN
  const res = await request('/api/me/profile', {
    method: 'PUT',
    body: JSON.stringify({
      fullName: data?.fullName ?? '',
      phone: data?.phone ?? '',
      department: data?.department ?? '',
      yearOfStudy: toApiYearOfStudy(data?.yearOfStudy),
      skills: Array.isArray(data?.skills) ? data.skills : [],
      availability: Array.isArray(data?.availability) ? data.availability : [],
      maxHoursPerEvent: Number.isFinite(hours) ? hours : null,
      interests: Array.isArray(data?.interests) ? data.interests : [],
      notificationPreference: data?.notificationPreference ?? '',
    }),
  })
  return toUiProfile(res)
}

export async function updateCertificateTemplate(event, template) {
  if (!event?.id) {
    throw new Error('Event not loaded')
  }
  return updateEvent(event.id, {
    ...event,
    certificateTemplate: {
      type: 'builtin',
      templateId: template?.templateId || 'classic',
      backgroundImage: '',
      namePosition: template?.namePosition || 'center',
      textColor: template?.textColor || 'dark',
    },
  })
}
