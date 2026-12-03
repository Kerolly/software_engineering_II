import axios, { type AxiosRequestConfig } from 'axios'

export const API_BASE_URL = '/api/v1'

export const httpClient = axios.create({
  baseURL: API_BASE_URL,
  headers: {
    'Content-Type': 'application/json',
  },
})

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