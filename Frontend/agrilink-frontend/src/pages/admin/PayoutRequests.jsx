import React, { useState, useEffect } from 'react';
import adminService from '../../services/adminService';

const PayoutRequests = () => {
  const [requests, setRequests] = useState([]);
  const [error, setError] = useState('');

  const load = () => adminService.getWithdrawals().then(setRequests).catch(err => setError(err.message));

  useEffect(() => {
    load();
  }, []);

  const close = async (request, action) => {
    const question = action === 'pay'
      ? `Mark \u20b9${request.amount} to ${request.name} as paid? Do this only after you have sent the money.`
      : `Reject the request of \u20b9${request.amount} from ${request.name}?`;
    if (!window.confirm(question)) return;
    setError('');
    try {
      await adminService.closeWithdrawal(request.id, action);
    } catch (err) {
      setError(err.message);
    }
    load();
  };

  return (
    <div className="bg-white rounded-3xl p-6 border border-gray-150 shadow-sm space-y-4 print:hidden">
      <h2 className="text-xl font-bold text-gray-800 border-b pb-4">Payout Requests</h2>
      {error && <p className="text-xs font-bold text-red-600">{error}</p>}
      {requests.length === 0 ? (
        <p className="text-xs text-gray-400 py-4 text-center">No payout requests yet.</p>
      ) : (
        requests.map(request => (
          <div key={request.id} className="flex flex-wrap justify-between items-center gap-3 border rounded-2xl p-4 text-xs">
            <div>
              <p className="font-bold text-gray-800">{request.name} <span className="text-gray-400">({request.role})</span></p>
              <p className="text-gray-500">{request.bankDetails}</p>
              <p className="text-gray-400">{String(request.createdAt || '').slice(0, 10)}</p>
            </div>
            <span className="font-black text-gray-800">₹{request.amount}</span>
            {request.status === 'PENDING' ? (
              <div className="flex gap-2">
                <button onClick={() => close(request, 'pay')} className="px-3 py-1.5 bg-green-600 text-white rounded-xl font-bold">Mark Paid</button>
                <button onClick={() => close(request, 'reject')} className="px-3 py-1.5 border border-red-200 text-red-600 rounded-xl font-bold">Reject</button>
              </div>
            ) : (
              <span className="font-bold text-gray-500">{request.status}</span>
            )}
          </div>
        ))
      )}
    </div>
  );
};

export default PayoutRequests;
