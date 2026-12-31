import axios from 'axios';

// Set this to true to run in local mock mode without a backend
// Set to false to connect to the real Spring Boot backend + MongoDB
export const MOCK_MODE = import.meta.env.VITE_MOCK_MODE === 'true' || false;

const axiosInstance = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080/api',
  timeout: 10000,
  headers: {
    'Content-Type': 'application/json',
  },
});

// Request Interceptor
axiosInstance.interceptors.request.use(
  (config) => {
    const token = localStorage.getItem('agrilink_token');
    if (token) {
      config.headers.Authorization = `Bearer ${token}`;
    }
    return config;
  },
  (error) => {
    return Promise.reject(error);
  }
);

// Response Interceptor
axiosInstance.interceptors.response.use(
  (response) => response,
  (error) => {
    // Show the server's own explanation instead of "Request failed with status code 400"
    if (error.response?.data?.message) {
      error.message = error.response.data.message;
    }
    if (error.response && error.response.status === 401) {
      // Clean up local auth on session expiry
      localStorage.removeItem('agrilink_token');
      localStorage.removeItem('agrilink_user');
      if (window.location.pathname !== '/login') {
        window.location.href = '/login?expired=true';
      }
    }
    return Promise.reject(error);
  }
);

export default axiosInstance;
