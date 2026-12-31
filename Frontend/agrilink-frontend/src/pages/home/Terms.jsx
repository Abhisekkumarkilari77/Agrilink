import React from 'react';
import { Link } from 'react-router-dom';

const SECTIONS = [
  {
    heading: 'The service',
    text: 'AgriLink lets customers order produce from registered farmers, with delivery by delivery partners.'
  },
  {
    heading: 'Accounts',
    text: 'Give correct details and keep your password and one-time codes to yourself. An administrator may suspend or remove an account that is misused.'
  },
  {
    heading: 'Orders and payment',
    text: 'The price shown at checkout, including delivery and any discount, is what you pay in cash on delivery. A cart with several farms becomes one order per farm. An order can be cancelled until it has been picked up.'
  },
  {
    heading: 'Farmers and delivery partners',
    text: 'Farmers are responsible for the quality and description of their produce. A commission is taken from farm sales. Payout requests are reviewed by an administrator.'
  },
  {
    heading: 'Problems',
    text: 'Report a problem with an order from your account. An administrator reviews complaints and any refund.'
  },
];

const Terms = () => (
  <div className="max-w-3xl mx-auto px-4 py-10 space-y-6">
    <Link to="/" className="text-xs font-bold text-primary hover:underline">← Back to home</Link>
    <h1 className="text-3xl font-black text-stone-800">Terms of Service</h1>
    {SECTIONS.map(section => (
      <section key={section.heading} className="space-y-1">
        <h2 className="text-lg font-bold text-stone-800">{section.heading}</h2>
        <p className="text-sm text-stone-600 leading-relaxed">{section.text}</p>
      </section>
    ))}
  </div>
);

export default Terms;
