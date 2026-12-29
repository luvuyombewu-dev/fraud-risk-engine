export type Credentials = { username: string; password: string }
export type BearerAuthentication = { accessToken: string }
type ApiAuthentication = Credentials | BearerAuthentication

function basicAuthorization(credentials: Credentials): string {
  const bytes = new TextEncoder().encode(`${credentials.username}:${credentials.password}`)
  let binary = ''
  bytes.forEach((byte) => { binary += String.fromCharCode(byte) })
  return `Basic ${btoa(binary)}`
}

async function readError(response: Response): Promise<string> {
  const body = await response.text()
  if (!body) return `${response.status} ${response.statusText}`
  try {
    const parsed = JSON.parse(body) as Record<string, unknown>
    return String(parsed.detail ?? parsed.message ?? parsed.title ?? body)
  } catch {
    return body.slice(0, 500)
  }
}

export class ApiClient {
  constructor(private readonly authentication: ApiAuthentication) {}

  private usesBearerAuthentication(): boolean {
    return 'accessToken' in this.authentication
  }

  private headers(extra?: HeadersInit): Headers {
    const headers = new Headers(extra)
    if ('accessToken' in this.authentication) {
      const token = this.authentication.accessToken.trim()
      if (!token) throw new Error('The OIDC access token is missing.')
      headers.set('Authorization', `Bearer ${token}`)
    } else {
      headers.set('Authorization', basicAuthorization(this.authentication))
    }
    headers.set('Accept', 'application/json')
    headers.set('X-Requested-With', 'XMLHttpRequest')
    return headers
  }

  private async csrfHeader(): Promise<[string, string] | null> {
    // Production bearer tokens are explicitly attached to requests, not ambient cookies.
    if (this.usesBearerAuthentication()) return null

    const response = await fetch('/api/v1/csrf', {
      method: 'GET',
      credentials: 'include',
      headers: this.headers(),
    })

    if (!response.ok) throw new Error(await readError(response))

    const token = await response.json() as {
      token?: string
      headerName?: string
    }

    if (!token.token) return null

    return [token.headerName || 'X-CSRF-TOKEN', token.token]
  }

  async request<T>(path: string, options: RequestInit = {}): Promise<T> {
    const method = (options.method || 'GET').toUpperCase()
    const headers = this.headers(options.headers)

    if (options.body && !headers.has('Content-Type')) {
      headers.set('Content-Type', 'application/json')
    }

    if (!['GET', 'HEAD', 'OPTIONS'].includes(method)) {
      const csrf = await this.csrfHeader()
      if (csrf) headers.set(csrf[0], csrf[1])
    }

    const response = await fetch(path, {
      ...options,
      method,
      headers,
      credentials: 'include',
    })

    if (!response.ok) throw new Error(await readError(response))
    if (response.status === 204) return undefined as T

    const contentType = response.headers.get('content-type') || ''

    if (!contentType.includes('application/json')) {
      return (await response.text()) as T
    }

    return await response.json() as T
  }

  get<T>(path: string): Promise<T> {
    return this.request<T>(path)
  }

  post<T>(path: string, body?: unknown): Promise<T> {
    return this.request<T>(path, {
      method: 'POST',
      body: body === undefined ? undefined : JSON.stringify(body),
    })
  }

  patch<T>(path: string, body: unknown): Promise<T> {
    return this.request<T>(path, {
      method: 'PATCH',
      body: JSON.stringify(body),
    })
  }
}

export function asPage<T>(value: unknown): {
  content: T[]
  totalElements: number
} {
  if (Array.isArray(value)) {
    return { content: value as T[], totalElements: value.length }
  }

  if (value && typeof value === 'object') {
    const record = value as {
      content?: unknown
      totalElements?: unknown
    }

    const content = Array.isArray(record.content)
      ? record.content as T[]
      : []

    const total = typeof record.totalElements === 'number'
      ? record.totalElements
      : content.length

    return { content, totalElements: total }
  }

  return { content: [], totalElements: 0 }
}

export function formatDate(value?: string | null): string {
  if (!value) return '—'
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? value : date.toLocaleString()
}

export function money(amount?: number | string, currency = 'ZAR'): string {
  if (amount === undefined || amount === null || amount === '') return '—'

  const numeric = Number(amount)

  if (!Number.isFinite(numeric)) return `${amount} ${currency}`

  return new Intl.NumberFormat('en-ZA', {
    style: 'currency',
    currency,
    maximumFractionDigits: 2,
  }).format(numeric)
}
