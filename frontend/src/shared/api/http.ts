/**
 * Backend'in tek hata sözleşmesi: RFC 9457 Problem Details.
 * Tüm ekranlar hatayı bu tipten okur; böylece hata mesajı gösterme mantığı tek yerdedir.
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

export async function http<T>(path: string, init?: RequestInit): Promise<T> {
  const response = await fetch(path, {
    ...init,
    headers: { 'Content-Type': 'application/json', ...init?.headers },
  })
  if (!response.ok) {
    const isProblem = response.headers.get('content-type')?.includes('problem+json')
    throw new ApiError(
      isProblem
        ? await response.json()
        : { type: 'about:blank', title: response.statusText, status: response.status },
    )
  }
  return response.status === 204 ? (undefined as T) : response.json()
}
