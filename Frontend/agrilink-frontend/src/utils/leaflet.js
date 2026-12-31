import { useEffect, useState } from 'react';

const LEAFLET = 'https://unpkg.com/leaflet@1.9.4/dist/leaflet';

export const directionsTo = (place) => `https://www.google.com/maps/dir/?api=1&destination=${encodeURIComponent(place)}`;

// Leaflet treats popup strings as HTML; names come from users, so pass plain text
export const textPopup = (text) => {
  const node = document.createElement('span');
  node.textContent = text;
  return node;
};

export const pin = (L, emoji, color) => L.divIcon({
  className: 'custom-div-icon',
  html: `<div class='w-7 h-7 rounded-full ${color} text-white flex items-center justify-center text-[12px] border border-white shadow-md'>${emoji}</div>`,
  iconSize: [28, 28]
});

/** Loads the map library once; true when window.L can be used. */
export function useLeaflet() {
  const [loaded, setLoaded] = useState(() => Boolean(window.L));

  useEffect(() => {
    if (!document.getElementById('leaflet-css')) {
      const link = document.createElement('link');
      link.id = 'leaflet-css';
      link.rel = 'stylesheet';
      link.href = `${LEAFLET}.css`;
      document.head.appendChild(link);
    }
    if (window.L) {
      setLoaded(true);
      return;
    }
    let script = document.getElementById('leaflet-js');
    if (!script) {
      script = document.createElement('script');
      script.id = 'leaflet-js';
      script.src = `${LEAFLET}.js`;
      document.body.appendChild(script);
    }
    const ready = () => setLoaded(true);
    script.addEventListener('load', ready);
    return () => script.removeEventListener('load', ready);
  }, []);

  return loaded;
}
