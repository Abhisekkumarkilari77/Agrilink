import React from 'react';
import { Link } from 'react-router-dom';

const SECTIONS = [
  {
    heading: 'What we keep',
    text: 'Your name, email address, mobile number and role. Customers also save delivery addresses, orders and product reviews. Farmers save farm details and products. Farmers and delivery partners may give an identity number, vehicle number and payout details.'
  },
  {
    heading: 'Why we keep it',
    text: 'To sign you in, send one-time codes, deliver your orders, pay farmers and delivery partners, and handle complaints.'
  },
  {
    heading: 'Who can see it',
    text: 'The farmer and delivery partner handling your order see your name, phone number and delivery address. Signed-in users can see a farmer\'s contact number. Administrators can see account and order records.'
  },
  {
    heading: 'In your browser',
    text: 'Your sign-in token, cart and wishlist are stored in your browser. Signing out removes the sign-in token.'
  },
  {
    heading: 'Other services',
    text: 'Codes are sent by email. Maps come from OpenStreetMap, and the directions buttons open Google Maps, which follow their own policies. Your location is used only when you allow it, to show distances and routes.'
  },
  {
    heading: 'Your choices',
    text: 'You can change your name, mobile number and addresses in your profile. To delete your account, ask an administrator.'
  },
];

const Privacy = () => (
  <div className="max-w-3xl mx-auto px-4 py-10 space-y-6">
    <Link to="/" className="text-xs font-bold text-primary hover:underline">← Back to home</Link>
    <h1 className="text-3xl font-black text-stone-800">Privacy Policy</h1>
    {SECTIONS.map(section => (
      <section key={section.heading} className="space-y-1">
        <h2 className="text-lg font-bold text-stone-800">{section.heading}</h2>
        <p className="text-sm text-stone-600 leading-relaxed">{section.text}</p>
      </section>
    ))}
  </div>
);

export default Privacy;
