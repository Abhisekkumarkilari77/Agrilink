import axiosInstance from '../api/axiosConfig';
import orderService from './orderService';

const unwrap = (response) => response.data.data;
const label = (status) => String(status || '').replaceAll('_', ' ').toLowerCase();

export const customerService = {
  // Address API Methods. Each returns the saved list, or throws with the server's message.
  getAddresses: async () => unwrap(await axiosInstance.get('/customer/addresses')) || [],

  addAddress: async (addressData) => {
    await axiosInstance.post('/customer/addresses', addressData);
    return customerService.getAddresses();
  },

  updateAddress: async (id, addressData) => {
    await axiosInstance.put(`/customer/addresses/${id}`, { isDefault: false, ...addressData });
    return customerService.getAddresses();
  },

  deleteAddress: async (id) => {
    await axiosInstance.delete(`/customer/addresses/${id}`);
    return customerService.getAddresses();
  },

  setDefaultAddress: async (id) => {
    await axiosInstance.put(`/customer/addresses/${id}/default`);
    return customerService.getAddresses();
  },

  // Dashboard Data, built from the customer's own orders
  getDashboardData: async () => {
    const [addresses, orders] = await Promise.all([customerService.getAddresses(), orderService.getOrders()]);
    return {
      stats: {
        totalOrders: orders.length,
        activeOrders: orders.filter(o => o.status !== 'DELIVERED' && o.status !== 'CANCELLED').length,
        savedAddresses: addresses.length
      },
      notifications: orders.slice(0, 4).map(order => ({
        id: order.id,
        text: `Your order of ${order.items.map(i => i.name).join(', ')} is ${label(order.status)}.`,
        date: order.date
      })),
      recentProducts: orders.flatMap(order => order.items.map(item => ({
        name: item.name,
        farmer: item.farmerName,
        price: `₹${item.price}`,
        date: String(order.date || '').slice(0, 10)
      }))).slice(0, 4)
    };
  },

  // Profile Data
  getProfile: async () => unwrap(await axiosInstance.get('/customer/profile')),

  updateProfile: async ({ name, mobile }) => {
    const saved = unwrap(await axiosInstance.put('/customer/profile', { name, mobile }));
    const stored = JSON.parse(localStorage.getItem('agrilink_user') || '{}');
    localStorage.setItem('agrilink_user', JSON.stringify({ ...stored, name: saved.name, mobile: saved.mobile }));
    return saved;
  },

  // Nearby Farmers
  getNearbyFarmers: async () => unwrap(await axiosInstance.get('/customer/farmers/nearby')) || []
};

export default customerService;
