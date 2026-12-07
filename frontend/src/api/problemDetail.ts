import axios from 'axios'

export interface FieldValidationError {
  field: string
  message: string
}

export interface ProblemDetail {
  type?: string
  title: string
  status?: number
  detail?: string
  errors?: FieldValidationError[]
}

export function toProblemDetail(error: unknown): ProblemDetail {
  if (axios.isAxiosError(error)) {
    const data = error.response?.data as Partial<ProblemDetail> | undefined
    if (data && typeof data === 'object' && typeof data.title === 'string') {
      return {
        type: data.type,
        title: data.title,
        status: data.status ?? error.response?.status,
        detail: data.detail,
        errors: Array.isArray(data.errors) ? data.errors : undefined,
      }
    }

    return {
      title: error.response?.statusText || 'Request failed',
      status: error.response?.status,
      detail: error.message,
    }
  }

  if (error instanceof Error) {
    return {
      title: 'Unexpected error',
      detail: error.message,
    }
  }

  return {
    title: 'Unexpected error',
    detail: 'An unknown error occurred.',
  }
}