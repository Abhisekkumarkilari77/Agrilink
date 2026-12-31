import axiosInstance from '../api/axiosConfig';

export const reviewService = {
  addReview: async (productId, rating, comment) =>
    (await axiosInstance.post(`/products/${productId}/reviews`, { rating, comment })).data.data
};

export default reviewService;
