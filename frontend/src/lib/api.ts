import axios, { AxiosError } from 'axios';
import type { ApiErrorResponse } from '../types/api';

export const TOKEN_STORAGE_KEY = 'pulsegrid_jwt';
export const UNAUTHORIZED_EVENT = 'pulsegrid:unauthorized';
export const ALERTS_REFRESH_EVENT = 'pulsegrid:refresh-alerts';
export const DASHBOARD_REFRESH_EVENT = 'pulsegrid:refresh-dashboard';
export const PROJECTS_REFRESH_EVENT = 'pulsegrid:refresh-projects';

export function notifyAlertsChanged(): void {
  window.dispatchEvent(new CustomEvent(ALERTS_REFRESH_EVENT));
}

export function notifyDashboardChanged(): void {
  window.dispatchEvent(new CustomEvent(DASHBOARD_REFRESH_EVENT));
}

export function notifyProjectsChanged(): void {
  window.dispatchEvent(new CustomEvent(PROJECTS_REFRESH_EVENT));
}

const api = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL || import.meta.env.VITE_API_URL || 'https://pulsegrid-api-r4x1.onrender.com/api',
  headers: {
    'Content-Type': 'application/json',
  },
});

api.interceptors.request.use((config) => {
  const token = localStorage.getItem(TOKEN_STORAGE_KEY);
  if (token) {
    config.headers.Authorization = `Bearer ${token}`;
  }
  return config;
});

api.interceptors.response.use(
  (response) => response,
  (error: AxiosError) => {
    const requestUrl = error.config?.url ?? '';
    const isLoginRequest = requestUrl.includes('/auth/login');
    if (error.response?.status === 401 && !isLoginRequest) {
      localStorage.removeItem(TOKEN_STORAGE_KEY);
      window.dispatchEvent(new CustomEvent(UNAUTHORIZED_EVENT));
      if (window.location.pathname !== '/login') {
        window.history.replaceState(null, '', '/login');
        window.dispatchEvent(new PopStateEvent('popstate'));
      }
    }
    return Promise.reject(error);
  }
);

export function extractApiErrorMessage(err: unknown, fallback = 'Something went wrong.'): string {
  if (axios.isAxiosError<ApiErrorResponse>(err)) {
    const data = err.response?.data;
    if (data) {
      const fieldValues = data.fieldErrors ? Object.values(data.fieldErrors) : [];
      if (fieldValues.length > 0) {
        return `${data.message} (${fieldValues[0]})`;
      }
      if (data.message) {
        return data.message;
      }
    }
    if (err.message) {
      return err.message;
    }
  }
  if (err instanceof Error && err.message) {
    return err.message;
  }
  return fallback;
}

export default api;
