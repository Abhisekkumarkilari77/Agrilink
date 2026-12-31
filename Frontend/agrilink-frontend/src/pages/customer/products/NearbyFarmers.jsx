import React, { useState, useEffect, useRef } from 'react';
import { useNavigate } from 'react-router-dom';
import customerService from '../../../services/customerService';
import { directionsTo, pin, textPopup, useLeaflet } from '../../../utils/leaflet';

const pointOf = (farmer) => (Number(farmer.lat) && Number(farmer.lng) ? [Number(farmer.lat), Number(farmer.lng)] : null);

// Straight-line distance between two [lat, lng] points, in km
const kmBetween = ([lat1, lng1], [lat2, lng2]) => {
  const rad = (deg) => (deg * Math.PI) / 180;
  const a = Math.sin(rad(lat2 - lat1) / 2) ** 2
    + Math.cos(rad(lat1)) * Math.cos(rad(lat2)) * Math.sin(rad(lng2 - lng1) / 2) ** 2;
  return 12742 * Math.asin(Math.sqrt(a));
};

const addressOf = (farmer) => [farmer.village, farmer.district, farmer.state, farmer.pincode].filter(Boolean).join(', ');

const NearbyFarmers = () => {
  const navigate = useNavigate();
  const [farmers, setFarmers] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [search, setSearch] = useState('');
  const [organicOnly, setOrganicOnly] = useState(false);
  const [myPosition, setMyPosition] = useState(null);
  const [locationNote, setLocationNote] = useState('');
  const mapLoaded = useLeaflet();
  const mapRef = useRef(null);

  useEffect(() => {
    customerService.getNearbyFarmers()
      .then(setFarmers)
      .catch(err => setError(err.message || 'Could not load farmers.'))
      .finally(() => setLoading(false));
  }, []);

  const locate = () => {
    if (!navigator.geolocation) {
      setLocationNote('This browser cannot share a location.');
      return;
    }
    setLocationNote('Finding your location...');
    navigator.geolocation.getCurrentPosition(
      ({ coords }) => {
        setMyPosition([coords.latitude, coords.longitude]);
        setLocationNote('');
      },
      () => setLocationNote('Location was not shared, so distances are not shown.')
    );
  };

  const term = search.trim().toLowerCase();
  const shown = farmers
    .filter(f => !organicOnly || f.organicStatus)
    .filter(f => !term || [f.name, f.farmName, f.farmType, addressOf(f)].join(' ').toLowerCase().includes(term))
    .map(f => ({ ...f, km: myPosition && pointOf(f) ? kmBetween(myPosition, pointOf(f)) : null }))
    .sort((a, b) => (a.km ?? Infinity) - (b.km ?? Infinity));

  const mapped = shown.filter(pointOf);
  const mapKey = mapped.map(f => f.farmerId).join() + (myPosition || '');

  useEffect(() => {
    if (!mapLoaded || !window.L || !mapRef.current || mapped.length === 0) return;
    const L = window.L;
    const map = L.map(mapRef.current);
    L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png', {
      attribution: '&copy; OpenStreetMap contributors'
    }).addTo(map);
    mapped.forEach(f => L.marker(pointOf(f), { icon: pin(L, '\ud83c\udf3e', 'bg-green-600') }).addTo(map)
      .bindPopup(textPopup(f.farmName || f.name)));
    if (myPosition) {
      L.marker(myPosition, { icon: pin(L, '\ud83d\udc64', 'bg-blue-600') }).addTo(map).bindPopup(textPopup('You are here'));
    }
    const points = mapped.map(pointOf).concat(myPosition ? [myPosition] : []);
    map.fitBounds(points, { padding: [40, 40], maxZoom: 13 });
    return () => map.remove();
  }, [mapLoaded, mapKey, loading]);

  if (loading) {
    return (
      <div className="flex justify-center items-center py-24">
        <span className="w-10 h-10 border-4 border-primary border-t-transparent rounded-full animate-spin" />
      </div>
    );
  }

  return (
    <div className="space-y-6 pb-12">
      <div className="bg-white rounded-3xl p-6 border border-stone-150 shadow-sm space-y-4">
        <h1 className="text-2xl font-black text-stone-800">Nearby Farmers</h1>
        <div className="flex flex-wrap items-center gap-3 text-xs">
          <input
            type="text"
            value={search}
            onChange={(e) => setSearch(e.target.value)}
            placeholder="Search farm, farmer or village"
            className="px-4 py-2 border border-stone-200 rounded-xl flex-1 min-w-48"
          />
          <label className="flex items-center gap-2 font-bold text-stone-600">
            <input type="checkbox" checked={organicOnly} onChange={(e) => setOrganicOnly(e.target.checked)} />
            Sells organic
          </label>
          <button onClick={locate} className="px-4 py-2 bg-stone-100 hover:bg-stone-200 rounded-xl font-bold">
            Use my location
          </button>
        </div>
        {locationNote && <p className="text-xs text-stone-500">{locationNote}</p>}
        {error && <p className="text-xs text-red-600 font-bold">{error}</p>}
      </div>

      {mapped.length > 0 && (
        <div ref={mapRef} className="w-full h-96 rounded-3xl border border-stone-200 overflow-hidden relative z-0" />
      )}

      {shown.length === 0 ? (
        <p className="bg-white rounded-3xl p-12 text-center text-sm text-stone-500 border">No farmers found.</p>
      ) : (
        <div className="grid md:grid-cols-2 xl:grid-cols-3 gap-4">
          {shown.map(farmer => (
            <div key={farmer.farmerId} className="bg-white rounded-3xl p-5 border border-stone-150 shadow-sm space-y-3 text-xs">
              <div>
                <h3 className="font-extrabold text-stone-800 text-base">{farmer.farmName || farmer.name}</h3>
                <p className="text-stone-500 font-semibold">Farmer: {farmer.name}</p>
                {farmer.farmType && <p className="text-stone-400">{farmer.farmType}</p>}
              </div>
              {farmer.description && <p className="text-stone-600">{farmer.description}</p>}
              <div className="bg-stone-50 p-3 rounded-2xl space-y-1 text-stone-600">
                <p>{addressOf(farmer) || 'Location not added yet'}</p>
                {farmer.km !== null && <p>{farmer.km.toFixed(1)} km away (straight line)</p>}
                <p>{farmer.reviews > 0 ? `\u2605 ${farmer.rating} (${farmer.reviews} reviews)` : 'No reviews yet'}</p>
                <p className="font-bold text-emerald-700">{farmer.availableProducts} products available</p>
              </div>
              <div className="flex flex-wrap gap-2">
                <button
                  onClick={() => navigate(`/customer/products?farmerId=${farmer.farmerId}`)}
                  className="px-4 py-2 bg-primary text-white rounded-xl font-bold"
                >
                  View Products
                </button>
                {farmer.contact && (
                  <a href={`tel:${farmer.contact}`} className="px-4 py-2 bg-stone-100 rounded-xl font-bold">
                    Call {farmer.contact}
                  </a>
                )}
                {(pointOf(farmer) || addressOf(farmer)) && (
                  <a
                    href={directionsTo(pointOf(farmer) ? pointOf(farmer).join(',') : addressOf(farmer))}
                    target="_blank"
                    rel="noreferrer"
                    className="px-4 py-2 bg-stone-100 rounded-xl font-bold"
                  >
                    Directions
                  </a>
                )}
              </div>
            </div>
          ))}
        </div>
      )}
    </div>
  );
};

export default NearbyFarmers;
