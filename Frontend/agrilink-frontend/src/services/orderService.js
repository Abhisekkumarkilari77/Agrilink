import axiosInstance from '../api/axiosConfig';

const currentUser = () => JSON.parse(localStorage.getItem('agrilink_user') || '{}');
const unwrap = (response) => response.data.data || response.data;

// Every call goes to the server. A failure is reported, never replaced with made-up data.
export const orderService = {
  createOrder: async (orderData) => unwrap(await axiosInstance.post(`/orders/customer/${currentUser().id}`, orderData)),

  getOrders: async () => unwrap(await axiosInstance.get(`/orders/customer/${currentUser().id}`)),

  getOrderById: async (id) => unwrap(await axiosInstance.get(`/orders/${id}`)),

  cancelOrder: async (id) => unwrap(await axiosInstance.put(`/orders/${id}/status?status=CANCELLED`))
};

export default orderService;
