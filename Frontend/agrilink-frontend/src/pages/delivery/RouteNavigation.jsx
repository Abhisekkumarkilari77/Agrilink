import React, { useState, useEffect, useRef } from 'react';
import { useParams, useNavigate } from 'react-router-dom';
import deliveryService from '../../services/deliveryService';
import { directionsTo, pin, textPopup, useLeaflet } from '../../utils/leaflet';

const RouteNavigation = () => {
  const { id } = useParams();
  const navigate = useNavigate();
  const [order, setOrder] = useState(null);
  const [loading, setLoading] = useState(true);
  const mapLoaded = useLeaflet();
  const [myPosition, setMyPosition] = useState(null);
  const mapRef = useRef(null);

  useEffect(() => {
    deliveryService.getOrder(id)
      .then(setOrder)
      .catch(err => console.error(err))
      .finally(() => setLoading(false));
  }, [id]);

  useEffect(() => {
    navigator.geolocation?.getCurrentPosition(
      ({ coords }) => setMyPosition([coords.latitude, coords.longitude]),
      () => setMyPosition(null)
    );
  }, []);

  const farm = order && Number(order.farmerLat) && Number(order.farmerLng)
    ? [Number(order.farmerLat), Number(order.farmerLng)]
    : null;
  const hasPoint = Boolean(farm || myPosition);

  useEffect(() => {
    if (!mapLoaded || !order || !window.L || !mapRef.current || !hasPoint) return;
    const L = window.L;
    const map = L.map(mapRef.current).setView(farm || myPosition, 12);
    L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png', {
      attribution: '&copy; OpenStreetMap contributors'
    }).addTo(map);

    if (farm) {
      L.marker(farm, { icon: pin(L, '🏡', 'bg-green-600') }).addTo(map).bindPopup(textPopup(order.farmerName || 'Farm'));
    }
    if (myPosition) {
      L.marker(myPosition, { icon: pin(L, '🚗', 'bg-yellow-500') }).addTo(map).bindPopup(textPopup('You are here'));
    }
    if (farm && myPosition) {
      map.fitBounds([farm, myPosition], { padding: [40, 40] });
    }
    return () => map.remove();
  }, [mapLoaded, order, myPosition]);

  if (loading) {
    return (
      <div className="flex justify-center items-center py-24">
        <span className="w-10 h-10 border-4 border-yellow-500 border-t-transparent rounded-full animate-spin"></span>
      </div>
    );
  }

  if (!order) {
    return <p className="text-center py-12 text-red-600 font-bold">Order not found.</p>;
  }

  const stops = [
    { label: 'Farm pickup', name: order.farmerName, address: order.farmerAddress, phone: order.farmerPhone },
    { label: 'Customer drop', name: order.customerName, address: order.address, phone: order.customerPhone }
  ];

  return (
    <div className="bg-white rounded-3xl border border-gray-150 p-6 max-w-xl mx-auto shadow-sm space-y-6">
      <div className="flex justify-between items-center border-b pb-4">
        <h2 className="text-xl font-bold text-gray-800">Route Map</h2>
        <button onClick={() => navigate(-1)} className="text-xs font-bold text-gray-500 hover:underline">
          ← Back
        </button>
      </div>

      {hasPoint ? (
        <div ref={mapRef} className="w-full h-80 bg-gray-50 rounded-2xl border border-gray-200 overflow-hidden relative z-0" />
      ) : (
        <p className="p-6 text-center text-xs font-bold text-gray-400 bg-gray-50 rounded-2xl border">
          No map position for this farm. Use the directions buttons below.
        </p>
      )}

      {stops.map(stop => (
        <div key={stop.label} className="p-4 bg-gray-50 rounded-2xl text-xs space-y-2 border">
          <p className="font-bold text-gray-800">{stop.label}: {stop.name}</p>
          <p className="text-gray-500">{stop.address || 'No address given'}</p>
          <div className="flex gap-3">
            {stop.address && (
              <a href={directionsTo(stop.address)} target="_blank" rel="noreferrer" className="px-4 py-2 bg-yellow-500 hover:bg-yellow-600 text-white font-bold rounded-xl">
                📍 Directions
              </a>
            )}
            {stop.phone && (
              <a href={`tel:${stop.phone}`} className="px-4 py-2 border bg-white font-bold rounded-xl text-gray-700">
                📞 {stop.phone}
              </a>
            )}
          </div>
        </div>
      ))}
    </div>
  );
};

export default RouteNavigation;
