import axiosInstance, { MOCK_MODE } from '../api/axiosConfig';

const unwrap = (response) => response.data.data ?? response.data;

// Mock Complaints
const getMockComplaints = () => {
  let complaints = localStorage.getItem('agrilink_mock_complaints');
  if (!complaints) {
    const initial = [
      { id: 'cmp-501', type: 'CUSTOMER', title: 'Late Delivery', detail: 'Tomato package did not arrive in Morning slot.', orderId: 'ord-101', status: 'PENDING' },
      { id: 'cmp-502', type: 'FARMER', title: 'Payment Delay', detail: 'Earnings not credited after delivery verification.', orderId: 'ord-101', status: 'RESOLVED' }
    ];
    localStorage.setItem('agrilink_mock_complaints', JSON.stringify(initial));
    return initial;
  }
  return JSON.parse(complaints);
};

export const adminService = {
  getDashboardData: async () => {
    if (MOCK_MODE) {
      await new Promise(resolve => setTimeout(resolve, 400));
      const users = JSON.parse(localStorage.getItem('agrilink_mock_users') || '[]');
      const products = JSON.parse(localStorage.getItem('agrilink_farmer_products') || '[]');
      const orders = JSON.parse(localStorage.getItem('agrilink_mock_orders') || '[]');

      return {
        users: {
          farmers: users.filter(u => u.role === 'FARMER').length,
          verifiedFarmers: users.filter(u => u.role === 'FARMER' && u.status === 'APPROVED').length,
          pendingFarmers: users.filter(u => u.role === 'FARMER' && u.status === 'PENDING').length,
          customers: users.filter(u => u.role === 'CUSTOMER').length,
          delivery: users.filter(u => u.role === 'DELIVERY').length,
          pendingDelivery: users.filter(u => u.role === 'DELIVERY' && u.status === 'PENDING').length,
        },
        marketplace: {
          productsListed: products.length,
          ordersToday: 8,
          activeDeliveries: orders.filter(o => o.status !== 'DELIVERED' && o.status !== 'CANCELLED').length,
          completedOrders: orders.filter(o => o.status === 'DELIVERED').length,
          cancelledOrders: orders.filter(o => o.status === 'CANCELLED').length,
        },
        revenue: {
          today: 18450,
          weekly: 125000,
          monthly: 485000,
          commission: 72750
        },
        notifications: [
          '15 Farmers waiting for approval',
          '7 Delivery Partners pending verification',
          '3 Customer complaints received'
        ]
      };
    }
    const response = await axiosInstance.get('/admin/dashboard');
    return response.data.data || response.data;
  },

  getUsers: async () => {
    if (MOCK_MODE) {
      await new Promise(resolve => setTimeout(resolve, 500));
      return JSON.parse(localStorage.getItem('agrilink_mock_users') || '[]');
    }
    return unwrap(await axiosInstance.get('/admin/users'));
  },

  blockUser: async (id) => {
    if (MOCK_MODE) {
      await new Promise(resolve => setTimeout(resolve, 400));
      const users = JSON.parse(localStorage.getItem('agrilink_mock_users') || '[]');
      const idx = users.findIndex(u => u.id === id);
      if (idx !== -1) {
        users[idx].status = 'SUSPENDED';
        localStorage.setItem('agrilink_mock_users', JSON.stringify(users));
        return { message: 'User suspended successfully' };
      }
      throw new Error('User not found');
    }
    return unwrap(await axiosInstance.put(`/admin/users/${id}/suspend`));
  },

  unblockUser: async (id) => {
    if (MOCK_MODE) {
      await new Promise(resolve => setTimeout(resolve, 400));
      const users = JSON.parse(localStorage.getItem('agrilink_mock_users') || '[]');
      const idx = users.findIndex(u => u.id === id);
      if (idx !== -1) {
        users[idx].status = 'ACTIVE';
        localStorage.setItem('agrilink_mock_users', JSON.stringify(users));
        return { message: 'User activated successfully' };
      }
      throw new Error('User not found');
    }
    const response = await axiosInstance.put(`/admin/users/${id}/approve`);
    return response.data.data || response.data;
  },

  approveUser: async (id) => {
    if (MOCK_MODE) {
      await new Promise(resolve => setTimeout(resolve, 400));
      const users = JSON.parse(localStorage.getItem('agrilink_mock_users') || '[]');
      const idx = users.findIndex(u => u.id === id);
      if (idx !== -1) {
        users[idx].status = 'APPROVED';
        localStorage.setItem('agrilink_mock_users', JSON.stringify(users));
        return { message: 'User approved' };
      }
      throw new Error('User not found');
    }
    const response = await axiosInstance.put(`/admin/users/${id}/approve`);
    return response.data.data || response.data;
  },

  rejectUser: async (id, reason) => {
    if (MOCK_MODE) {
      await new Promise(resolve => setTimeout(resolve, 400));
      const users = JSON.parse(localStorage.getItem('agrilink_mock_users') || '[]');
      const idx = users.findIndex(u => u.id === id);
      if (idx !== -1) {
        users[idx].status = 'REJECTED';
        users[idx].rejectReason = reason;
        localStorage.setItem('agrilink_mock_users', JSON.stringify(users));
        return { message: 'User rejected' };
      }
      throw new Error('User not found');
    }
    const response = await axiosInstance.put(`/admin/users/${id}/reject`, null, {
      params: { reason }
    });
    return response.data.data || response.data;
  },

  deleteUser: async (id) => {
    if (MOCK_MODE) {
      await new Promise(resolve => setTimeout(resolve, 500));
      const users = JSON.parse(localStorage.getItem('agrilink_mock_users') || '[]');
      const filtered = users.filter(u => u.id !== id);
      localStorage.setItem('agrilink_mock_users', JSON.stringify(filtered));
      return { message: 'User account deleted' };
    }
    return unwrap(await axiosInstance.delete(`/admin/users/${id}`));
  },

  getProducts: async () => {
    if (MOCK_MODE) {
      await new Promise(resolve => setTimeout(resolve, 400));
      return JSON.parse(localStorage.getItem('agrilink_farmer_products') || '[]');
    }
    return unwrap(await axiosInstance.get('/admin/products'));
  },

  hideProduct: async (id, hidden) => {
    if (MOCK_MODE) {
      await new Promise(resolve => setTimeout(resolve, 400));
      const prods = JSON.parse(localStorage.getItem('agrilink_farmer_products') || '[]');
      const idx = prods.findIndex(p => p.id === id);
      if (idx !== -1) {
        prods[idx].status = hidden ? 'HIDDEN' : 'AVAILABLE';
        localStorage.setItem('agrilink_farmer_products', JSON.stringify(prods));
        return { message: 'Product visibility toggled' };
      }
      throw new Error('Product not found');
    }
    return unwrap(await axiosInstance.put(`/admin/products/${id}/visibility?hidden=${hidden}`));
  },

  deleteProduct: async (id) => {
    if (MOCK_MODE) {
      await new Promise(resolve => setTimeout(resolve, 400));
      const prods = JSON.parse(localStorage.getItem('agrilink_farmer_products') || '[]');
      const filtered = prods.filter(p => p.id !== id);
      localStorage.setItem('agrilink_farmer_products', JSON.stringify(filtered));
      return { message: 'Product deleted successfully' };
    }
    const response = await axiosInstance.delete(`/products/${id}`);
    return response.data.data || response.data;
  },

  getOrders: async () => {
    if (MOCK_MODE) {
      await new Promise(resolve => setTimeout(resolve, 400));
      return JSON.parse(localStorage.getItem('agrilink_mock_orders') || '[]');
    }
    return unwrap(await axiosInstance.get('/admin/orders'));
  },

  cancelOrder: async (id) => {
    if (MOCK_MODE) {
      await new Promise(resolve => setTimeout(resolve, 500));
      const orders = JSON.parse(localStorage.getItem('agrilink_mock_orders') || '[]');
      const idx = orders.findIndex(o => o.id === id);
      if (idx !== -1) {
        orders[idx].status = 'CANCELLED';
        localStorage.setItem('agrilink_mock_orders', JSON.stringify(orders));
        return { message: 'Order cancelled successfully' };
      }
      throw new Error('Order not found');
    }
    const response = await axiosInstance.put(`/orders/${id}/status?status=CANCELLED`);
    return response.data.data || response.data;
  },

  refundOrder: async (id) => {
    if (MOCK_MODE) {
      await new Promise(resolve => setTimeout(resolve, 500));
      return { message: 'Refund initiated successfully. Funds will settle within 3-5 working days.' };
    }
    return (await axiosInstance.post(`/admin/orders/${id}/refund`)).data;
  },

  getComplaints: async () => {
    if (MOCK_MODE) {
      await new Promise(resolve => setTimeout(resolve, 400));
      return getMockComplaints();
    }
    return unwrap(await axiosInstance.get('/admin/complaints'));
  },

  resolveComplaint: async (id) => {
    if (MOCK_MODE) {
      await new Promise(resolve => setTimeout(resolve, 500));
      const complaints = getMockComplaints();
      const idx = complaints.findIndex(c => c.id === id);
      if (idx !== -1) {
        complaints[idx].status = 'RESOLVED';
        localStorage.setItem('agrilink_mock_complaints', JSON.stringify(complaints));
        return { message: 'Dispute marked as RESOLVED.' };
      }
      throw new Error('Complaint not found');
    }
    return unwrap(await axiosInstance.put(`/admin/complaints/${id}/resolve`));
  },

  getWithdrawals: async () => {
    if (MOCK_MODE) return [];
    return unwrap(await axiosInstance.get('/admin/withdrawals'));
  },

  // action is 'pay' (money already sent by hand) or 'reject'
  closeWithdrawal: async (id, action) => unwrap(await axiosInstance.put(`/admin/withdrawals/${id}/${action}`)),

  getAnalytics: async () => {
    if (MOCK_MODE) {
      return {
        monthly: [], categories: [], settlements: [], topCustomers: [], growth: [],
        sales: { gross: 0, commission: 0, commissionRate: 15, completedOrders: 0, cancelledOrders: 0 }
      };
    }
    return unwrap(await axiosInstance.get('/admin/analytics'));
  },

  getSettings: async () => {
    if (MOCK_MODE) {
      return JSON.parse(localStorage.getItem('agrilink_platform_settings') || 'null')
        || { deliveryCharge: 40, commission: 15, gst: 5, maxRadius: 15 };
    }
    return unwrap(await axiosInstance.get('/admin/settings'));
  },

  updateSettings: async (data) => {
    if (MOCK_MODE) {
      localStorage.setItem('agrilink_platform_settings', JSON.stringify(data));
      return data;
    }
    return unwrap(await axiosInstance.put('/admin/settings', data));
  }
};

export default adminService;
