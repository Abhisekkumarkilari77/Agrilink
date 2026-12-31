/** Save text the browser built as a file on the user's computer. */
export function downloadText(filename, text, type = 'text/plain') {
  const url = URL.createObjectURL(new Blob(['\uFEFF', text], { type }));
  const link = document.createElement('a');
  link.href = url;
  link.download = filename;
  document.body.appendChild(link);
  link.click();
  link.remove();
  URL.revokeObjectURL(url);
}

// A cell that starts with = + - or @ would be run as a formula by spreadsheets.
const cell = (value) => {
  let text = String(value ?? '');
  if (/^[=+\-@]/.test(text)) text = `'${text}`;
  return /[",\n]/.test(text) ? `"${text.replace(/"/g, '""')}"` : text;
};

export function downloadCsv(filename, rows) {
  downloadText(filename, rows.map(row => row.map(cell).join(',')).join('\n'), 'text/csv;charset=utf-8');
}
