function uniqueId(prefix) {
  if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
    return `${prefix}-${crypto.randomUUID()}`
  }
  return `${prefix}-${Date.now()}-${Math.random().toString(36).slice(2, 9)}`
}

async function request(url, options = {}) {
  const method = (options.method || 'GET').toUpperCase()
  const headers = { ...(options.headers || {}) }

  if (method === 'POST') {
    headers['Content-Type'] = 'application/json'
    headers['X-Requested-With'] = 'EvenTra'
  }

  const res = await fetch(url, {
    ...options,
    method,
    credentials: 'include',
    headers,
  })

  let data
  try {
    data = await res.json()
  } catch {
    data = null
  }

  if (!res.ok) {
    const bodyError =
      data && typeof data.error === 'string' && data.error.trim().length > 0
        ? data.error.trim()
        : null

    let statusMessage = 'Request failed'
    if (res.status === 503) {
      statusMessage = 'Assistant unavailable'
    } else if (res.status === 401) {
      statusMessage = 'Please sign in again'
    } else if (res.status === 403) {
      statusMessage = 'You do not have access'
    } else if (res.status === 429) {
      statusMessage = 'Too many requests, try again shortly'
    }

    throw new Error(bodyError || statusMessage)
  }

  return data
}

export async function sendChat(eventId, history) {
  const normalized = (Array.isArray(history) ? history : [])
    .filter(
      (msg) =>
        msg &&
        (msg.role === 'user' || msg.role === 'assistant') &&
        typeof msg.text === 'string' &&
        msg.text.trim().length > 0
    )
    .map((msg) => ({
      role: msg.role,
      content: msg.text.slice(0, 2000),
    }))
    .slice(-20)

  while (normalized.length > 0 && normalized[normalized.length - 1].role !== 'user') {
    normalized.pop()
  }

  if (normalized.length === 0) {
    throw new Error('Request failed')
  }

  const data = await request('/api/agent/chat', {
    method: 'POST',
    body: JSON.stringify({ eventId, messages: normalized }),
  })

  const toolsUsed = Array.isArray(data?.toolsUsed) ? data.toolsUsed : []

  return {
    id: uniqueId('msg'),
    role: 'assistant',
    text: typeof data?.reply === 'string' ? data.reply : '',
    createdAt: new Date().toISOString(),
    toolCalls: toolsUsed.map((name) => ({
      id: uniqueId('tc'),
      tool: name,
      status: 'done',
      resultSummary: '',
    })),
    approval: null,
  }
}

export async function listApprovals(eventId) {
  const data = await request(`/api/agent/approvals?eventId=${encodeURIComponent(eventId)}`)
  return Array.isArray(data) ? data : []
}

export async function approveApproval(id) {
  return request(`/api/agent/approvals/${encodeURIComponent(id)}/approve`, {
    method: 'POST',
  })
}

export async function rejectApproval(id) {
  return request(`/api/agent/approvals/${encodeURIComponent(id)}/reject`, {
    method: 'POST',
  })
}

const AUDIT_LABELS = {
  proposed: 'Proposal created',
  approved: 'Approved',
  rejected: 'Rejected',
  executed: 'Executed',
  failed: 'Failed',
}

const AUDIT_STATUSES = {
  proposed: 'pending',
  approved: 'success',
  executed: 'success',
  rejected: 'rejected',
  failed: 'failed',
}

export async function listAudit(eventId) {
  const data = await request(`/api/agent/audit?eventId=${encodeURIComponent(eventId)}`)
  if (!Array.isArray(data)) return []

  return data.map((entry) => ({
    id: entry.id,
    tool: AUDIT_LABELS[entry.eventType] || entry.eventType || 'Activity',
    status: AUDIT_STATUSES[entry.eventType] || entry.eventType || 'pending',
    createdAt: entry.createdAt,
    approvedBy: null,
  }))
}

export function describeApproval(approval) {
  if (approval?.action === 'generate_plan') {
    return 'Generate a draft plan for this event'
  }
  if (approval?.action === 'remove_volunteer') {
    return 'Remove a volunteer from this event'
  }
  return 'Agent action'
}
