import { downloadText } from './exportFile';

const escape = (value) => String(value ?? '').replace(/[&<>"']/g,
  c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));

/** Save one order's invoice as a web page the customer can open and print. */
export function downloadInvoice(order) {
  const rows = order.items.map(item => `<tr><td>${escape(item.name)}</td><td>${escape(item.farmerName)}</td>`
    + `<td>${item.quantity}</td><td>\u20b9${item.price}</td><td>\u20b9${item.price * item.quantity}</td></tr>`).join('');
  const html = `<!doctype html><meta charset="utf-8"><title>Invoice ${escape(order.id)}</title>
<style>body{font-family:sans-serif;margin:40px}table{border-collapse:collapse;width:100%}td,th{border:1px solid #ccc;padding:6px;text-align:left}</style>
<h1>AgriLink invoice</h1>
<p>Order ${escape(order.id)}<br>Date: ${escape(String(order.date || '').slice(0, 10))}<br>
Customer: ${escape(order.customerName)}<br>Address: ${escape(order.address)}<br>
Payment: ${escape(order.paymentMethod)} (${escape(order.paymentStatus || 'PENDING')})<br>Status: ${escape(order.status)}</p>
<table><tr><th>Item</th><th>Farmer</th><th>Qty</th><th>Price</th><th>Amount</th></tr>${rows}</table>
<h3>Total, including delivery and discount: \u20b9${order.total}</h3>`;
  downloadText(`invoice-${order.id}.html`, html, 'text/html;charset=utf-8');
}
