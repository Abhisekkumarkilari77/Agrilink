import { useEffect, useState } from 'react';
import axiosInstance from '../api/axiosConfig';

/** The price breakdown the server will charge, using the server's own rules. */
export function usePricing(subtotal) {
  const [rules, setRules] = useState(null);

  useEffect(() => {
    axiosInstance.get('/settings/public')
      .then(response => setRules(response.data.data))
      .catch(err => console.error(err));
  }, []);

  const delivery = !rules || subtotal === 0 || subtotal > rules.freeDeliveryAbove ? 0 : rules.deliveryCharge;
  const discount = !rules || subtotal <= rules.discountAbove ? 0 : rules.discount;
  return { ready: !!rules, delivery, discount, total: subtotal + delivery - discount };
}
