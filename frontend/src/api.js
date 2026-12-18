const API_BASE = '/api'

async function request(path, options = {}) {
  const response = await fetch(path, {
    ...options,
    headers: {
      Accept: 'application/json',
      ...(options.body ? { 'Content-Type': 'application/json' } : {}),
      ...options.headers,
    },
  })

  const text = await response.text()
  let data = null
  if (text) {
    try {
      data = JSON.parse(text)
    } catch {
      data = text
    }
  }

  if (!response.ok) {
    const message =
      typeof data === 'object' && data?.message
        ? data.message
        : typeof data === 'string'
          ? data
          : `Request failed with status ${response.status}`
    throw new Error(message)
  }

  return data
}

export function getAccounts() {
  return request(`${API_BASE}/accounts`)
}

export function createAccount(payload) {
  return request(`${API_BASE}/accounts`, {
    method: 'POST',
    body: JSON.stringify(payload),
  })
}

export function depositMoney(accountId, amount) {
  return request(`${API_BASE}/accounts/${accountId}/deposit`, {
    method: 'POST',
    body: JSON.stringify({ amount }),
  })
}

export function withdrawMoney(accountId, amount) {
  return request(`${API_BASE}/accounts/${accountId}/withdraw`, {
    method: 'POST',
    body: JSON.stringify({ amount }),
  })
}

export function reconcileAccount(accountId) {
  return request(`${API_BASE}/accounts/${accountId}/reconciliation`)
}

export function replayBalance(accountId) {
  return request(`${API_BASE}/accounts/${accountId}/replay-balance`)
}

export function transferMoney(payload) {
  return request(`${API_BASE}/transfers`, {
    method: 'POST',
    headers: { 'Idempotency-Key': payload.idempotencyKey },
    body: JSON.stringify({
      senderAccountId: payload.senderAccountId,
      receiverAccountId: payload.receiverAccountId,
      amount: payload.amount,
    }),
  })
}

export function createLedgerTransaction(payload) {
  return request(`${API_BASE}/ledger/transactions`, {
    method: 'POST',
    body: JSON.stringify(payload),
  })
}

export function getFailedEvents() {
  return request(`${API_BASE}/admin/failed-events`)
}

export function recoverFailedEvent(id) {
  return request(`${API_BASE}/admin/failed-events/${id}/recover`, {
    method: 'POST',
  })
}

export function getHealth() {
  return request('/actuator/health')
}
