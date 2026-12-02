export const mockApiEnabled = import.meta.env.DEV && import.meta.env.VITE_USE_MOCK === 'true'
export const apiBaseUrl = (import.meta.env.VITE_API_BASE || '/api/v1').replace(/\/+$/, '')
