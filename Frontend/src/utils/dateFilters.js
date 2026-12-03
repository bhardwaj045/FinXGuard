export function toLocalDateKey(value) {
  if (!value) return '';
  if (typeof value === 'string') {
    const trimmed = value.trim();
    if (/^\d{4}-\d{2}-\d{2}$/.test(trimmed)) {
      return trimmed;
    }
  }
  const date = value instanceof Date ? value : new Date(value);
  if (Number.isNaN(date.getTime())) return '';
  const year = date.getFullYear();
  const month = String(date.getMonth() + 1).padStart(2, '0');
  const day = String(date.getDate()).padStart(2, '0');
  return `${year}-${month}-${day}`;
}

export function getRelativeDateKey(offsetDays = 0, baseDate = new Date()) {
  const date = new Date(baseDate.getTime());
  date.setDate(date.getDate() + offsetDays);
  return toLocalDateKey(date);
}

export function formatDisplayDate(value) {
  const key = toLocalDateKey(value);
  if (!key) return 'Unavailable';
  return new Date(`${key}T12:00:00`).toLocaleDateString();
}

export function matchesDateFilter(tx, { dateFilter = 'ALL', selectedDate = '' } = {}, now = new Date()) {
  const rawTimestamp = tx?.createdAt || tx?.transactionTime;
  if (selectedDate) {
    return toLocalDateKey(rawTimestamp) === selectedDate;
  }
  if (!dateFilter || dateFilter === 'ALL') {
    return true;
  }
  if (!rawTimestamp) {
    return false;
  }
  if (dateFilter === 'TODAY') {
    return toLocalDateKey(rawTimestamp) === getRelativeDateKey(0, now);
  }
  if (dateFilter === 'YESTERDAY') {
    return toLocalDateKey(rawTimestamp) === getRelativeDateKey(-1, now);
  }
  const parsedTime = new Date(rawTimestamp).getTime();
  if (Number.isNaN(parsedTime)) {
    return false;
  }
  const age = now.getTime() - parsedTime;
  if (dateFilter === 'THIS_WEEK') return age <= 86400000 * 7;
  if (dateFilter === 'THIS_MONTH') return age <= 86400000 * 30;
  return true;
}
