import axiosInstance, { MOCK_MODE } from '../api/axiosConfig';

export const paymentService = {
  initiatePayment: async (paymentData) => {
    const token = localStorage.getItem('agrilink_token');
    const isMock = MOCK_MODE || !token || token.startsWith('mock-');
    if (isMock) {
      await new Promise(resolve => setTimeout(resolve, 400));
      return {
        id: `pay-${Date.now()}`,
        orderId: paymentData.orderId,
        amount: paymentData.amount,
        method: paymentData.method || 'COD',
        status: 'PENDING',
        transactionId: paymentData.transactionId || `tx-${Math.random().toString(36).substr(2, 9)}`
      };
    }
    try {
      const response = await axiosInstance.post('/payments/initiate', paymentData);
      return response.data.data || response.data;
    } catch (err) {
      if (err.response && (err.response.status === 401 || err.response.status === 403 || err.response.status === 404)) {
        console.warn('Backend payment initiate returned ' + err.response.status + ', using mock payment:', err);
        return {
          id: `pay-${Date.now()}`,
          orderId: paymentData.orderId,
          amount: paymentData.amount,
          method: paymentData.method || 'COD',
          status: 'PENDING',
          transactionId: paymentData.transactionId || `tx-${Math.random().toString(36).substr(2, 9)}`
        };
      }
      throw err;
    }
  },

  updatePaymentStatus: async (paymentId, status) => {
    if (MOCK_MODE) {
      await new Promise(resolve => setTimeout(resolve, 600));
      return {
        id: paymentId,
        status: status.toUpperCase()
      };
    }
    const response = await axiosInstance.put(`/payments/${paymentId}/status?status=${status}`);
    return response.data.data || response.data;
  },

  getPaymentStatus: async (paymentId) => {
    if (MOCK_MODE) {
      await new Promise(resolve => setTimeout(resolve, 500));
      return {
        id: paymentId,
        status: 'SUCCESS'
      };
    }
    const response = await axiosInstance.get(`/payments/${paymentId}/status`);
    return response.data.data || response.data;
  },

  getUserPayments: async (userId) => {
    if (MOCK_MODE) {
      await new Promise(resolve => setTimeout(resolve, 500));
      return [];
    }
    const response = await axiosInstance.get(`/payments/user/${userId}`);
    return response.data.data || response.data;
  }
};

export default paymentService;
