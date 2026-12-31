import React, { useState } from 'react';
import axiosInstance from '../../api/axiosConfig';

/** A customer's complaint about one order, sent to the admins. */
const ReportProblem = ({ orderId }) => {
  const [open, setOpen] = useState(false);
  const [detail, setDetail] = useState('');
  const [note, setNote] = useState('');

  const send = async (e) => {
    e.preventDefault();
    try {
      await axiosInstance.post('/complaints', { title: `Problem with order ${orderId}`, detail, orderId });
      setNote('Sent. An admin will look into it.');
      setOpen(false);
      setDetail('');
    } catch (err) {
      setNote(err.message || 'Could not send your report.');
    }
  };

  return (
    <div className="text-xs space-y-2">
      <button type="button" onClick={() => setOpen(!open)} className="font-bold text-red-600 hover:underline">
        {open ? 'Close' : 'Report a problem'}
      </button>
      {open && (
        <form onSubmit={send} className="space-y-2">
          <textarea value={detail} onChange={(e) => setDetail(e.target.value)} required maxLength={2000}
            placeholder="What went wrong?" className="w-full border rounded-lg px-2 py-1" />
          <button type="submit" className="px-4 py-2 bg-primary text-white font-bold rounded-xl">Send</button>
        </form>
      )}
      {note && <p className="text-stone-500">{note}</p>}
    </div>
  );
};

export default ReportProblem;
