import React, { useState, useEffect } from 'react';
import adminService from '../../services/adminService';
import { downloadCsv } from '../../utils/exportFile';
import PayoutRequests from './PayoutRequests';

const rupees = (value) => `₹${Number(value || 0).toLocaleString('en-IN')}`;

const buildReport = (type, data) => {
  if (type === 'REVENUE') {
    return {
      title: 'Farmer Revenue Settlement (all delivered orders)',
      header: ['Farmer', 'Farm', 'Goods sold', 'Commission', 'Payable to farmer'],
      rows: data.settlements.map(s => [s.name, s.farmName, rupees(s.gross), rupees(s.commission), rupees(s.net)]),
      raw: data.settlements.map(s => [s.name, s.farmName, s.gross, s.commission, s.net])
    };
  }
  if (type === 'GROWTH') {
    const rows = data.growth.map(g => [g.month, g.customers, g.farmers, g.delivery]);
    return { title: 'New Registrations by Month', header: ['Month', 'Customers', 'Farmers', 'Delivery partners'], rows, raw: rows };
  }
  const sales = data.sales;
  return {
    title: 'Sales Summary (last 30 days)',
    header: ['Measure', 'Value'],
    rows: [
      ['Gross sales', rupees(sales.gross)],
      [`Platform commission (${sales.commissionRate}%)`, rupees(sales.commission)],
      ['Completed deliveries', sales.completedOrders],
      ['Cancelled orders', sales.cancelledOrders]
    ],
    raw: [
      ['Gross sales', sales.gross],
      [`Platform commission (${sales.commissionRate}%)`, sales.commission],
      ['Completed deliveries', sales.completedOrders],
      ['Cancelled orders', sales.cancelledOrders]
    ]
  };
};

const Reports = () => {
  const [reportType, setReportType] = useState('SALES');
  const [data, setData] = useState(null);
  const [error, setError] = useState('');

  useEffect(() => {
    adminService.getAnalytics().then(setData).catch(err => setError(err.message));
  }, []);

  if (!data) {
    return <p className="text-center text-sm text-gray-400 py-24">{error || 'Loading report...'}</p>;
  }

  const report = buildReport(reportType, data);
  const columns = { gridTemplateColumns: `repeat(${report.header.length}, minmax(0, 1fr))` };

  return (
    <div className="space-y-6">
    <div className="bg-white rounded-3xl p-6 border border-gray-150 shadow-sm space-y-6">
      <div className="flex flex-col sm:flex-row justify-between items-start sm:items-center border-b pb-4 gap-4">
        <h2 className="text-xl font-bold text-gray-800">Financial Reports & Exports</h2>
        <select
          value={reportType}
          onChange={(e) => setReportType(e.target.value)}
          className="px-3 py-2 border rounded-xl text-xs text-gray-500 font-bold"
        >
          <option value="SALES">Sales Summary</option>
          <option value="REVENUE">Farmer Revenue Settlement</option>
          <option value="GROWTH">Customer & Registrations Growth</option>
        </select>
      </div>

      <div className="p-5 border rounded-2xl bg-gray-50/50 space-y-4 text-xs font-semibold text-gray-600 overflow-x-auto">
        <p className="font-bold text-gray-800 text-sm">{report.title}</p>
        <div className="grid gap-4 border-b pb-2 text-[10px] text-gray-400 font-bold uppercase" style={columns}>
          {report.header.map(h => <div key={h}>{h}</div>)}
        </div>
        {report.rows.length === 0 ? (
          <p className="text-gray-400 py-6 text-center">No delivered orders yet.</p>
        ) : (
          <div className="space-y-2">
            {report.rows.map((row, i) => (
              <div key={i} className="grid gap-4" style={columns}>
                {row.map((value, j) => <div key={j} className={j ? 'font-bold text-gray-800' : ''}>{value}</div>)}
              </div>
            ))}
          </div>
        )}
      </div>

      <div className="pt-4 border-t flex space-x-3 justify-end print:hidden">
        <button onClick={() => window.print()} className="px-4 py-2.5 bg-red-600 hover:bg-red-700 text-white rounded-xl text-xs font-bold transition shadow-sm">
          Print / Save as PDF
        </button>
        <button
          onClick={() => downloadCsv(`AgriLink_${reportType}_Summary.csv`, [report.header, ...report.raw])}
          className="px-4 py-2.5 bg-green-600 hover:bg-green-700 text-white rounded-xl text-xs font-bold transition shadow-sm"
        >
          Export as CSV Sheet
        </button>
      </div>
    </div>
    <PayoutRequests />
    </div>
  );
};

export default Reports;
