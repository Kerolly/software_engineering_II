import axios, { type AxiosRequestConfig } from 'axios'

// No baseURL: the generated client already calls full paths (`/api/v1/...`).
export const httpClient = axios.create({
  headers: {
    'Content-Type': 'application/json',
  },
})

/** Sends the ID token of the signed in user with every API request. Returns the function that stops it. */
export function sendTokenFrom(getIdToken: () => Promise<string | null>): () => void {
  const id = httpClient.interceptors.request.use(async (config) => {
    const token = await getIdToken()
    if (token) config.headers.set('Authorization', `Bearer ${token}`)
    return config
  })
  return () => httpClient.interceptors.request.eject(id)
}

export const customInstance = <T>(
  config: AxiosRequestConfig,
  options?: AxiosRequestConfig,
): Promise<T> => {
  return httpClient
    .request<T>({
      ...config,
      ...options,
    })
    .then((response) => response.data)
}
