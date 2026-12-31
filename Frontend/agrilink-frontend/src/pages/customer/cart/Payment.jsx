import React, { useState, useEffect } from 'react';
import { useNavigate } from 'react-router-dom';
import orderService from '../../../services/orderService';
import { paymentService } from '../../../services/paymentService';
import { useCart } from '../../../context/CartContext';

const Payment = () => {
  const navigate = useNavigate();
  const { clearCart } = useCart();
  const [details, setDetails] = useState(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');

  useEffect(() => {
    const data = sessionStorage.getItem('agrilink_checkout_details');
    if (!data) {
      navigate('/customer/cart');
    } else {
      setDetails(JSON.parse(data));
    }
  }, [navigate]);

  const handlePay = async (e) => {
    e.preventDefault();
    setError('');
    setLoading(true);

    try {
      // 1. Create Order
      const order = await orderService.createOrder({
        items: details.items,
        address: details.address,
        slot: details.slot,
        paymentMethod: 'COD',
        total: details.total
      });

      // 2. Record the cash payment due on each order (one per farm)
      for (const orderId of order.orderIds) {
        try {
          await paymentService.initiatePayment({
            orderId,
            amount: details.total,
            method: 'COD',
            transactionId: `COD-${orderId}`
          });
        } catch (payErr) {
          // The order stands; cash is still collected at the door
          console.warn('Payment record was not saved:', payErr);
        }
      }

      // 3. Clear cart & redirect to order success
      clearCart();
      sessionStorage.removeItem('agrilink_checkout_details');
      sessionStorage.setItem('agrilink_last_order', JSON.stringify({
        ...order,
        total: order.grandTotal,
        slot: details.slot
      }));
      navigate('/customer/order-success');
    } catch (err) {
      console.error('Order creation error:', err);
      setError(err.message || 'Payment confirmation failed. Please try again.');
      setLoading(false);
    }
  };

  if (!details) return null;

  return (
    <div className="min-h-[75vh] flex items-center justify-center bg-background px-4 py-8">
      <div className="bg-white rounded-3xl shadow-xl p-8 max-w-md w-full border border-gray-100 space-y-6">
        <div className="text-center">
          <h2 className="text-2xl font-bold text-gray-800">Secure Payment</h2>
          <p className="text-gray-500 text-xs mt-1">Completing payment of <span className="font-extrabold text-primary">₹{details.total}</span></p>
        </div>

        {error && <div className="p-3 bg-red-50 text-red-600 text-xs rounded-lg text-center font-semibold">{error}</div>}

        <form onSubmit={handlePay} className="space-y-5">
          <div className="p-5 bg-emerald-50/50 border border-emerald-200/80 rounded-2xl text-center space-y-2">
            <div className="w-10 h-10 bg-emerald-100 text-emerald-700 rounded-full flex items-center justify-center mx-auto mb-1">
              <svg className="w-5 h-5" fill="none" stroke="currentColor" viewBox="0 0 24 24">
                <path strokeLinecap="round" strokeLinejoin="round" strokeWidth="2" d="M17 9V7a2 2 0 00-2-2H5a2 2 0 00-2 2v6a2 2 0 002 2h2m2 4h10a2 2 0 002-2v-6a2 2 0 00-2-2H9a2 2 0 00-2 2v6a2 2 0 002 2zm7-5a2 2 0 11-4 0 2 2 0 014 0z" />
              </svg>
            </div>
            <p className="text-sm text-gray-800 font-bold">Cash on Delivery (COD)</p>
            <p className="text-xs text-gray-500">Please keep exact change ready when the order is delivered.</p>
          </div>

          <button
            type="submit"
            disabled={loading}
            className="w-full bg-primary hover:bg-primary-dark text-white font-bold py-3.5 rounded-xl shadow-lg shadow-primary/20 transition flex items-center justify-center text-sm"
          >
            {loading ? (
              <span className="w-5 h-5 border-2 border-white border-t-transparent rounded-full animate-spin"></span>
            ) : (
              'Confirm Order'
            )}
          </button>
        </form>

        <div className="text-center text-[10px] text-gray-400">
          🔒 Secure 256-bit SSL encrypted connection.
        </div>
      </div>
    </div>
  );
};

export default Payment;
