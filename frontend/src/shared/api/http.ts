/**
 * Backend'in tek hata sözleşmesi: RFC 9457 Problem Details.
 * Tüm ekranlar hatayı bu tipten okur; böylece hata gösterme mantığı tek yerdedir.
 */
export interface ProblemDetail {
  type: string
  title: string
  status: number
  detail?: string
  code?: string
  errors?: { field: string; message: string }[]
}

export class ApiError extends Error {
  readonly problem: ProblemDetail

  constructor(problem: ProblemDetail) {
    super(problem.detail ?? problem.title)
    this.problem = problem
  }
}

// Token'ı oturum katmanı (AuthGate) sağlar; http katmanı React'ten bağımsız kalır.
let accessToken: () => string | undefined = () => undefined
let onUnauthorized: () => void = () => {}

export function configureHttp(options: { token: () => string | undefined; onUnauthorized: () => void }) {
  accessToken = options.token
  onUnauthorized = options.onUnauthorized
}

export async function http<T>(path: string, init?: RequestInit): Promise<T> {
  const token = accessToken()
  const response = await fetch(path, {
    ...init,
    headers: {
      // Dosya yüklemede (FormData) tarayıcı multipart sınırını (boundary) kendisi yazar; elle verilmemeli.
      ...(init?.body instanceof FormData ? {} : { 'Content-Type': 'application/json' }),
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
      ...init?.headers,
    },
  })
  if (!response.ok) {
    if (response.status === 401) onUnauthorized()
    const isProblem = response.headers.get('content-type')?.includes('problem+json')
    throw new ApiError(
      isProblem
        ? await response.json()
        : { type: 'about:blank', title: response.statusText, status: response.status },
    )
  }
  return response.status === 204 ? (undefined as T) : response.json()
}

export const api = {
  get: <T>(path: string) => http<T>(path),
  post: <T>(path: string, body: unknown) => http<T>(path, { method: 'POST', body: JSON.stringify(body) }),
  put: <T>(path: string, body: unknown) => http<T>(path, { method: 'PUT', body: JSON.stringify(body) }),
  delete: (path: string) => http<void>(path, { method: 'DELETE' }),
}

/** Sayfalı yanıtların ortak şekli (backend PageResponse). */
export interface PageResponse<T> {
  content: T[]
  page: number
  size: number
  totalElements: number
  totalPages: number
}
